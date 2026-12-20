from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel
from datetime import datetime
import os

app = FastAPI(title="Kuper QRIS Webhook Server")
EXPECTED_TOKEN = os.getenv("QRIS_WEBHOOK_TOKEN", "")


class QrisPayload(BaseModel):
    source: str
    package_name: str
    title: str
    message: str
    post_time_ms: int
    device_time_ms: int


@app.get("/health")
def health():
    now = datetime.now().strftime("%H:%M:%S")
    print(f"[HEALTH] {now} -> ok")
    return {"status": "ok", "time": now}


@app.post("/webhook/qris")
def receive_qris(payload: QrisPayload, authorization: str | None = Header(default=None)):
    if EXPECTED_TOKEN and authorization != f"Bearer {EXPECTED_TOKEN}":
        raise HTTPException(status_code=401, detail="Unauthorized")
    now = datetime.now().strftime("%H:%M:%S")
    print(f"[QRIS {now}] {payload.package_name} | {payload.title} -> {payload.message}")
    return {"ok": True, "source": payload.source}
