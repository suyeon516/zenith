"""CampusLoop AI 서버. 실행 방법은 저장소의 README.md 를 보세요."""

import os
from pathlib import Path

from dotenv import load_dotenv
from fastapi import FastAPI, Request, UploadFile
from fastapi.exceptions import RequestValidationError
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse

from . import ai_service, mock_ai
from .errors import AppError
from .image_utils import MAX_UPLOAD_BYTES, to_small_jpeg
from .schemas import ImageAnalysisResponse, ParseSearchRequest, ParseSearchResponse

load_dotenv(Path(__file__).resolve().parent.parent / ".env")

AI_MODE = os.getenv("AI_MODE", "mock").strip().lower()
AI_MODEL = os.getenv("AI_MODEL", "").strip() or "gemini-3.5-flash-lite"
ALLOWED_ORIGINS = os.getenv("ALLOWED_ORIGINS", "http://localhost:5173,http://localhost:3000")

if AI_MODE not in ("live", "mock"):
    raise RuntimeError(f"AI_MODE 는 live 또는 mock 이어야 합니다. 현재 값: {AI_MODE}")

app = FastAPI(title="CampusLoop AI Server")
app.add_middleware(
    CORSMiddleware,
    allow_origins=[o.strip() for o in ALLOWED_ORIGINS.split(",") if o.strip()],
    allow_methods=["GET", "POST"],
    allow_headers=["*"],
)


@app.exception_handler(AppError)
def handle_app_error(_: Request, e: AppError):
    return JSONResponse({"code": e.code, "message": e.message}, status_code=e.status)


@app.exception_handler(RequestValidationError)
def handle_validation_error(_: Request, e: RequestValidationError):
    return JSONResponse(
        {"code": "INVALID_REQUEST", "message": "요청 형식이 올바르지 않습니다."}, status_code=400
    )


@app.get("/ai/health")
def health():
    return {"status": "ok", "mode": AI_MODE, "model": AI_MODEL}


@app.post("/ai/analyze-image", response_model=ImageAnalysisResponse)
def analyze_image(image: UploadFile):
    jpeg = to_small_jpeg(image.file.read(MAX_UPLOAD_BYTES + 1))
    if AI_MODE == "mock":
        draft = mock_ai.analyze_image(image.filename or "")
    else:
        draft = ai_service.analyze_image(jpeg, AI_MODEL)
    return ImageAnalysisResponse(**draft.model_dump(), mode=AI_MODE)


@app.post("/ai/parse-search", response_model=ParseSearchResponse)
def parse_search(body: ParseSearchRequest):
    if AI_MODE == "mock":
        conditions = mock_ai.parse_search(body.query)
    else:
        conditions = ai_service.parse_search(body.query, AI_MODEL)
    return ParseSearchResponse(**conditions.model_dump(), mode=AI_MODE)
