from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel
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
    return {"status": "ok"}


@app.post("/webhook/qris")
def receive_qris(payload: QrisPayload, authorization: str | None = Header(default=None)):
    if EXPECTED_TOKEN and authorization != f"Bearer {EXPECTED_TOKEN}":
        raise HTTPException(status_code=401, detail="Unauthorized")
    print(f"[QRIS] {payload.package_name} | {payload.title} -> {payload.message}")
    return {"ok": True, "source": payload.source}
