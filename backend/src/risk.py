"""Deterministic cold-start risk rules. The model explains; it never decides the score."""


def breakdown(voltage, temp_c, fault_codes, engine_running=False):
    """Return ordered {reason, points} factors whose sum equals the capped riskScore."""
    raw = []
    if engine_running:
        # A running engine should show charging voltage (about 13.5-14.5 V).
        if voltage < 13.0:
            raw.append(("Low charging voltage (< 13.0 V)", 45))
    else:
        for limit, points in (
            (11.8, 55),
            (12.0, 45),
            (12.2, 35),
            (12.4, 25),
            (12.6, 10),
        ):
            if voltage < limit:
                raw.append((f"Low resting battery voltage (< {limit} V)", points))
                break

    if temp_c <= 5:
        raw.append(("Very cold coolant (<= 5 C)", 15))
    elif temp_c <= 10:
        raw.append(("Cold coolant (<= 10 C)", 8))
    elif temp_c <= 15:
        raw.append(("Cool coolant (<= 15 C)", 3))

    if any(c.startswith("P030") for c in fault_codes):
        raw.append(("Ignition misfire fault code (P030x)", 12))
    if "P0562" in fault_codes:
        raw.append(("Low system voltage fault code (P0562)", 8))

    items, total = [], 0
    for reason, points in raw:
        capped = min(points, 100 - total)
        if capped > 0:
            items.append({"reason": reason, "points": capped})
            total += capped
    return items


def assess(voltage, temp_c, fault_codes, engine_running=False):
    items = breakdown(voltage, temp_c, fault_codes, engine_running)
    score = sum(item["points"] for item in items)

    misfire = any(c.startswith("P030") for c in fault_codes)
    if engine_running and voltage < 13.0:
        cause = "CHARGING_FAULT"
    elif not engine_running and voltage < 11.8:
        cause = "BATTERY_DISCHARGED"
    elif not engine_running and voltage < 12.4:
        cause = "WEAK_BATTERY_COLD"
    elif misfire:
        cause = "IGNITION_MISFIRE"
    elif temp_c <= 10:
        cause = "COLD_DRAG"
    else:
        cause = "OK"

    level = "HIGH" if score >= 60 else "MEDIUM" if score >= 30 else "LOW"
    return {"riskScore": score, "riskLevel": level, "cause": cause}
