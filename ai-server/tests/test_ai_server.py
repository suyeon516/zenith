"""AI 서버 테스트. 실제 API 를 부르지 않으므로 키도 요금도 필요 없습니다.

SDK 는 진짜를 쓰고 네트워크만 가짜로 바꿔, 보내는 요청과 오류 처리를 확인합니다.
"""

import base64
import io
import json

import httpx
import pytest
from fastapi.testclient import TestClient
from google import genai
from PIL import Image

from app import ai_service, main

DRAFT = {
    "recognized": True, "name": "카시오 공학용 계산기", "category": "ELECTRONICS",
    "description": "공학용 계산기입니다.", "keyword": "계산기", "brand": "CASIO", "modelName": "fx-570",
}
client = TestClient(main.app)


def photo(size=(3000, 1500), fmt="JPEG", **save) -> bytes:
    out = io.BytesIO()
    Image.new("RGB", size, "gray").save(out, format=fmt, **save)
    return out.getvalue()


def upload(data: bytes, name="item.jpg"):
    return client.post("/ai/analyze-image", files={"file": (name, data)})


def reply_with(payload, status="completed"):
    text = payload if isinstance(payload, str) else json.dumps(payload, ensure_ascii=False)
    return httpx.Response(200, json={
        "id": "i1", "object": "interaction", "status": status, "model": "gemini-3.5-flash-lite",
        "created": "2026-12-23T00:00:00Z", "updated": "2026-12-23T00:00:00Z",
        "steps": [{"type": "model_output", "content": [{"type": "text", "text": text}]}] if text else [],
    })


@pytest.fixture(scope="module")
def network():
    """실제 SDK 에 가짜 네트워크를 연결합니다. 재시도와 시간 제한 설정은 실제 서버와 같습니다."""
    state = {"reply": None, "sent": []}

    def handler(request):
        state["sent"].append(request)
        if isinstance(state["reply"], Exception):
            raise state["reply"]
        return state["reply"]

    transport = httpx.Client(transport=httpx.MockTransport(handler))
    options = ai_service.HTTP_OPTIONS.model_copy(update={"httpx_client": transport})
    state["client"] = genai.Client(api_key="test", http_options=options)
    return state


@pytest.fixture
def live(monkeypatch, network):
    """live 모드로 바꾸고, 네트워크 응답을 지정할 수 있게 합니다."""
    monkeypatch.setattr(main, "AI_MODE", "live")
    monkeypatch.setattr(ai_service, "get_client", lambda: network["client"])

    def use(reply):
        network["reply"] = reply
        network["sent"].clear()
        return network["sent"]

    return use


def test_mock_mode_is_labelled(monkeypatch):
    monkeypatch.setattr(main, "AI_MODE", "mock")
    body = upload(photo()).json()
    assert body["mode"] == "mock" and body["recognized"] is True
    assert upload(photo(), "unknown.jpg").json()["recognized"] is False


def test_live_returns_draft_and_sends_small_photo(live):
    sent = live(reply_with(DRAFT))
    res = upload(photo())
    assert res.status_code == 200
    assert res.json() == {**DRAFT, "mode": "live"}

    body = json.loads(sent[0].content)
    assert body["model"] == main.AI_MODEL
    assert body["response_format"]["mime_type"] == "application/json"
    assert set(body["response_format"]["schema"]["properties"]) == set(DRAFT)
    assert body["generation_config"]["thinking_level"] == "low"
    assert body["store"] is False
    source = body["input"][0]["content"][0]
    assert source["type"] == "image" and source["mime_type"] == "image/jpeg"
    sent_image = Image.open(io.BytesIO(base64.b64decode(source["data"])))
    assert sent_image.format == "JPEG" and sent_image.size == (1024, 512)


def test_gps_metadata_is_removed_and_photo_is_rotated(live):
    sent = live(reply_with(DRAFT))
    exif = Image.Exif()
    exif[0x0112] = 6  # 세로로 찍은 사진
    exif.get_ifd(0x8825)[1] = "N"  # GPS
    assert upload(photo((800, 400), exif=exif)).status_code == 200
    source = json.loads(sent[0].content)["input"][0]["content"][0]
    sent_image = Image.open(io.BytesIO(base64.b64decode(source["data"])))
    assert sent_image.size == (400, 800)
    assert len(sent_image.getexif()) == 0


@pytest.mark.parametrize("missing", ["name", "keyword"])
def test_partial_answer_becomes_not_recognized(live, missing):
    live(reply_with({**DRAFT, missing: " "}))
    body = upload(photo()).json()
    # 백엔드 명세에 따라 인식하지 못해도 category 는 항상 정해진 코드 중 하나입니다.
    assert (body["recognized"], body["name"], body["keyword"], body["category"]) == (False, "", "", "ETC")


@pytest.mark.parametrize("data", [b"not an image", photo()[:200]])
def test_broken_image(data):
    res = upload(data)
    assert res.status_code == 400 and res.json()["code"] == "UNSUPPORTED_IMAGE"


def test_empty_and_too_large_image():
    assert upload(b"").json()["code"] == "EMPTY_IMAGE"
    res = upload(b"0" * (10 * 1024 * 1024 + 1))
    assert res.status_code == 413 and res.json()["code"] == "IMAGE_TOO_LARGE"


def test_missing_file_uses_same_error_shape():
    res = client.post("/ai/analyze-image")
    assert res.status_code == 400 and set(res.json()) == {"code", "message"}


def api_error(status, kind, reason="OTHER"):
    # 실제 Gemini 가 돌려준 오류와 같은 모양입니다. (바깥이 목록입니다)
    return httpx.Response(status, json=[{"error": {
        "code": status, "message": "x", "status": kind,
        "details": [{"@type": "type.googleapis.com/google.rpc.ErrorInfo", "reason": reason}],
    }}])


@pytest.mark.parametrize("reply, status, code", [
    (api_error(400, "INVALID_ARGUMENT", "API_KEY_INVALID"), 503, "AI_NOT_CONFIGURED"),
    (api_error(401, "UNAUTHENTICATED"), 503, "AI_NOT_CONFIGURED"),
    (api_error(403, "PERMISSION_DENIED"), 503, "AI_NOT_CONFIGURED"),
    (api_error(429, "RESOURCE_EXHAUSTED"), 503, "AI_BUSY"),
    (api_error(500, "INTERNAL"), 502, "AI_FAILED"),
    (api_error(400, "INVALID_ARGUMENT"), 502, "AI_FAILED"),
    (httpx.ReadTimeout("slow"), 504, "AI_TIMEOUT"),
    (httpx.ConnectError("offline"), 502, "AI_FAILED"),
    (reply_with(""), 502, "AI_FAILED"),
    (reply_with('{"recognized": tr', "incomplete"), 502, "AI_FAILED"),
    (reply_with('{"recognized": tr'), 502, "AI_FAILED"),
    (reply_with({**DRAFT, "category": "SPACESHIP"}), 502, "AI_FAILED"),
])
def test_ai_failures_become_friendly_errors(live, reply, status, code):
    live(reply)
    res = upload(photo())
    assert (res.status_code, res.json()["code"]) == (status, code)


@pytest.mark.parametrize("key", [None, "", "  "])
def test_missing_api_key(monkeypatch, key):
    monkeypatch.delenv("GEMINI_API_KEY", raising=False)
    if key is not None:
        monkeypatch.setenv("GEMINI_API_KEY", key)
    monkeypatch.setattr(main, "AI_MODE", "live")
    ai_service.get_client.cache_clear()
    res = upload(photo())
    assert (res.status_code, res.json()["code"]) == (503, "AI_NOT_CONFIGURED")


@pytest.mark.parametrize("status, kind, calls", [
    (503, "UNAVAILABLE", 2),
    (429, "RESOURCE_EXHAUSTED", 1),  # 무료 횟수를 아끼기 위해 다시 부르지 않습니다.
])
def test_retry_only_on_server_errors(live, status, kind, calls):
    sent = live(api_error(status, kind))
    upload(photo())
    assert len(sent) == calls


def test_timeout_is_not_retried(live):
    sent = live(httpx.ReadTimeout("slow"))
    upload(photo())
    assert len(sent) == 1  # 다시 시도하면 사용자가 최대 1분을 기다리게 됩니다.


def test_parse_search(live):
    conditions = {
        "keyword": "노트북", "category": None, "tradeType": None, "sourceType": None,
        "maxPrice": None, "rentableOnly": True, "sort": None, "rentalDays": 1,
    }
    live(reply_with(conditions))
    res = client.post("/ai/parse-search", json={"query": "하루 정도 빌릴 수 있는 노트북 찾아줘"})
    assert res.json() == {**conditions, "mode": "live"}
    assert client.post("/ai/parse-search", json={"query": ""}).status_code == 400

    live(reply_with({**conditions, "category": "ELECTRONICS"}))
    res = client.post("/ai/parse-search", json={"query": "노트북"})
    assert res.json()["category"] is None  # 물품 이름이 있으면 카테고리로 좁히지 않습니다.
