import json
import os

_client = None


def _bedrock():
    global _client
    if _client is None:
        import boto3
        from botocore.config import Config

        _client = boto3.client(
            "bedrock-runtime",
            config=Config(connect_timeout=3, read_timeout=10, retries={"total_max_attempts": 1}),
        )
    return _client


def ask_json(system, payload):
    res = _bedrock().converse(
        modelId=os.environ["MODEL_ID"],
        system=[{"text": system}],
        messages=[{"role": "user", "content": [{"text": json.dumps(payload)}]}],
        inferenceConfig={"maxTokens": 700, "temperature": 0.2},
    )
    text = "".join(b.get("text", "") for b in res["output"]["message"]["content"])
    start, end = text.find("{"), text.rfind("}")
    return json.loads(text[start : end + 1])
