import json
import pathlib
import sys
import unittest
from datetime import datetime, timedelta, timezone
from unittest import mock
from urllib.parse import parse_qs, urlparse

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "src"))
import app  # noqa: E402
import fallback  # noqa: E402
import risk  # noqa: E402


def call(fn, body):
    res = fn({"body": json.dumps(body)})
    return res["statusCode"], json.loads(res["body"])


def event(name):
    return json.loads((ROOT / "events" / name).read_text())


@mock.patch.object(app, "_save", return_value=True)
class Tests(unittest.TestCase):
    def test_demo_reading_scores_78(self, _):
        self.assertEqual(risk.assess(11.3, 4, ["P0562"]), {"riskScore": 78, "riskLevel": "HIGH", "cause": "BATTERY_DISCHARGED"})

    def test_healthy_warm(self, _):
        self.assertEqual(risk.assess(12.7, 25, [])["riskScore"], 0)

    def test_running_engine_uses_charging_voltage(self, _):
        self.assertEqual(risk.assess(12.2, 30, [], True)["cause"], "CHARGING_FAULT")
        self.assertEqual(risk.assess(14.1, 30, [], True)["cause"], "OK")

    def test_analyze_falls_back_when_bedrock_fails(self, _):
        with mock.patch.object(app.nova, "ask_json", side_effect=TimeoutError):
            status, body = call(app.analyze, event("analyze.json"))
        self.assertEqual((status, body["source"], len(body["steps"])), (200, "fallback", 3))

    def test_analyze_uses_valid_model_output(self, _):
        good = fallback.diagnosis("COLD_DRAG")
        with mock.patch.object(app.nova, "ask_json", return_value=good):
            self.assertEqual(call(app.analyze, event("analyze.json"))[1]["source"], "nova")

    def test_sos_adds_location_and_reports_sns_failure(self, _):
        with mock.patch.object(app.nova, "ask_json", side_effect=TimeoutError), \
             mock.patch.object(app, "_publish", return_value=False):
            status, body = call(app.sos, event("sos.json"))
        self.assertEqual(status, 200)
        self.assertFalse(body["notified"])
        self.assertIn("maps.google.com/?q=18.5204,73.8567", body["mechanicMessage"])

    def test_bad_input(self, _):
        for bad in ({}, {**event("analyze.json"), "voltage": "11"}, {**event("analyze.json"), "faultCodes": ["x"]}, []):
            self.assertEqual(call(app.analyze, bad)[0], 400)

    def test_every_cause_has_fallback(self, _):
        for cause in ("BATTERY_DISCHARGED", "WEAK_BATTERY_COLD", "CHARGING_FAULT", "IGNITION_MISFIRE", "COLD_DRAG", "OK"):
            self.assertEqual(len(fallback.diagnosis(cause)["steps"]), 3)

    def test_analyze_returns_breakdown_summing_to_score(self, _):
        with mock.patch.object(app.nova, "ask_json", side_effect=TimeoutError):
            status, body = call(app.analyze, event("analyze.json"))
        self.assertEqual(status, 200)
        self.assertEqual(sum(item["points"] for item in body["breakdown"]), body["riskScore"])
        self.assertEqual(len(body["breakdown"]), 3)

    def test_analyze_rejects_invented_number_in_summary_but_allows_steps(self, _):
        with_step_num = {
            "summary": {"en": "Battery at 11.3 V and 4 C (score 78, P0562).", "hi": "बैटरी 11.3 V और 4 C पर है।"},
            "steps": [
                {"en": "Wait 30 seconds before trying.", "hi": "30 सेकंड रुकें।"},
                {"en": "Turn off lights.", "hi": "लाइट बंद करें।"},
                {"en": "Call a mechanic.", "hi": "मैकेनिक बुलाएँ।"},
            ],
        }
        with mock.patch.object(app.nova, "ask_json", return_value=with_step_num):
            status, body = call(app.analyze, event("analyze.json"))
        self.assertEqual((status, body["source"]), (200, "nova"))

        bad_summary = {
            **with_step_num,
            "summary": {"en": "Wait 15 minutes before starting.", "hi": "15 मिनट रुकें।"},
        }
        with mock.patch.object(app.nova, "ask_json", return_value=bad_summary):
            status, body = call(app.analyze, event("analyze.json"))
        self.assertEqual((status, body["source"]), (200, "fallback"))

    def test_sos_rejects_invented_number_in_messages(self, _):
        bad_msg = {"mechanic": "I am 2 km away with P0562.", "delayNote": "I will be 25 minutes late."}
        with mock.patch.object(app.nova, "ask_json", return_value=bad_msg), \
             mock.patch.object(app, "_publish", return_value=True):
            status, body = call(app.sos, event("sos.json"))
        self.assertEqual((status, body["source"]), (200, "fallback"))

    def test_sos_ack_flow_get_is_readonly_and_post_confirms(self, mock_save):
        store = {}

        def fake_save(item):
            store[(item["vehicleId"], item["timestamp"])] = dict(item)
            return True

        def fake_get(vid, ts="STATE"):
            return store.get((vid, ts))

        def fake_confirm(sos_id, eta, confirmed_at):
            item = store.get((f"SOS#{sos_id}", "STATE"))
            if not item:
                return False
            item["status"] = "confirmed"
            item["eta"] = eta
            item["confirmedAt"] = confirmed_at
            return True

        published = []
        mock_save.side_effect = fake_save
        sos_evt = {
            "body": json.dumps(event("sos.json")),
            "requestContext": {"domainName": "api.example.com", "stage": "prod"},
        }
        with mock.patch.object(app.nova, "ask_json", side_effect=TimeoutError), \
             mock.patch.object(app, "_publish", side_effect=lambda m: published.append(m) or True), \
             mock.patch.object(app, "_get_item", side_effect=fake_get), \
             mock.patch.object(app, "_confirm_sos", side_effect=fake_confirm):
            res = app.sos(sos_evt)
            body = json.loads(res["body"])
            sos_id = body["sosId"]
            self.assertTrue(sos_id)
            self.assertIn("https://api.example.com/prod/ack?token=", published[0])

            token = parse_qs(urlparse(published[0].split("Confirm ETA (valid 2 hours): ")[1]).query)["token"][0]

            # Status before confirm is waiting
            st_res = app.sos_status({"queryStringParameters": {"sosId": sos_id}})
            self.assertEqual(json.loads(st_res["body"])["status"], "waiting")

            # GET /ack renders form and never changes state
            get_res = app.ack({"httpMethod": "GET", "queryStringParameters": {"token": token}})
            self.assertEqual(get_res["statusCode"], 200)
            self.assertIn("Confirm", get_res["body"])
            self.assertEqual(store[(f"SOS#{sos_id}", "STATE")]["status"], "waiting")

            # POST /ack confirms with selected ETA
            post_res = app.ack({"httpMethod": "POST", "body": f"token={token}&eta=20+min"})
            self.assertEqual(post_res["statusCode"], 200)
            self.assertIn("20 min", post_res["body"])

            # Status after confirm is confirmed with ETA
            st_res2 = app.sos_status({"queryStringParameters": {"sosId": sos_id}})
            st_body2 = json.loads(st_res2["body"])
            self.assertEqual((st_body2["status"], st_body2["eta"]), ("confirmed", "20 min"))

            # Expired token returns 410 on GET and POST
            ack_key = next(k for k in store if k[0].startswith("ACK#"))
            store[ack_key]["expiresAt"] = (datetime.now(timezone.utc) - timedelta(minutes=1)).isoformat()
            self.assertEqual(app.ack({"httpMethod": "GET", "queryStringParameters": {"token": token}})["statusCode"], 410)
            self.assertEqual(app.ack({"httpMethod": "POST", "body": f"token={token}&eta=20+min"})["statusCode"], 410)

        self.assertEqual(app.sos_status({"queryStringParameters": {}})["statusCode"], 400)


if __name__ == "__main__":
    unittest.main()
