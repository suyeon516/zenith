"""업로드된 사진을 AI 에 보내기 좋은 형태로 바꿉니다."""

import io

from PIL import Image, ImageOps, UnidentifiedImageError

from .errors import AppError

MAX_UPLOAD_BYTES = 10 * 1024 * 1024
MAX_EDGE = 1024  # 물품 인식에는 충분하고, 작을수록 빠르고 저렴합니다.


def to_small_jpeg(raw: bytes) -> bytes:
    """회전을 바로잡고 크기를 줄여 JPEG 로 다시 저장합니다.

    새로 저장하면서 촬영 위치(GPS) 같은 사진 속 부가 정보도 함께 지워집니다.
    """
    if not raw:
        raise AppError(400, "EMPTY_IMAGE", "사진 파일이 비어 있습니다.")
    if len(raw) > MAX_UPLOAD_BYTES:
        raise AppError(413, "IMAGE_TOO_LARGE", "사진은 10MB 이하만 올릴 수 있습니다.")

    try:
        with Image.open(io.BytesIO(raw), formats=["JPEG", "PNG", "WEBP", "GIF"]) as opened:
            image = ImageOps.exif_transpose(opened).convert("RGB")
    except (UnidentifiedImageError, OSError, ValueError, Image.DecompressionBombError):
        raise AppError(
            400, "UNSUPPORTED_IMAGE", "읽을 수 없는 사진입니다. JPG, PNG, WEBP 파일을 올려 주세요."
        ) from None

    image.thumbnail((MAX_EDGE, MAX_EDGE))
    out = io.BytesIO()
    image.save(out, format="JPEG", quality=85)
    return out.getvalue()
