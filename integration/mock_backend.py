"""연습용 백엔드. 실제 백엔드가 완성될 때까지 화면 개발과 통합 테스트에 씁니다.

docs/api-contract.md 의 규칙을 메모리에서만 흉내 냅니다. 서버를 끄면 데이터가 초기화됩니다.
"""

import json
from datetime import date
from pathlib import Path
from typing import Annotated, Literal

from fastapi import Depends, FastAPI, Header, Query, Request, Response, UploadFile
from fastapi.exceptions import RequestValidationError
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

Category = Literal["ELECTRONICS", "BOOK", "STATIONERY", "LIVING", "CLOTHING", "SPORTS", "EVENT", "ETC"]
TradeType = Literal["SALE", "FREE", "FREE_RENT", "PAID_RENT"]
RENTAL_TYPES = ("FREE_RENT", "PAID_RENT")


class ApiError(Exception):
    def __init__(self, status: int, code: str, message: str):
        self.status, self.code, self.message = status, code, message


class ItemIn(BaseModel):
    name: str = Field(min_length=1, max_length=100)
    description: str = ""
    category: Category
    tradeType: TradeType
    price: int = Field(ge=0)
    maxRentalDays: int | None = Field(default=None, ge=1)
    totalQuantity: int = Field(default=1, ge=1)
    imageUrl: str | None = None


class RentalIn(BaseModel):
    itemId: int
    startDate: date
    endDate: date


SEED = json.loads((Path(__file__).parent / "seed.json").read_text(encoding="utf-8"))
users = {u["id"]: u for u in SEED["users"]}
items: dict[int, dict] = {}
rentals: dict[int, dict] = {}
images: dict[int, tuple[bytes, str]] = {}

app = FastAPI(title="CampusLoop 연습용 백엔드")
app.add_middleware(
    CORSMiddleware, allow_origins=["http://localhost:5173", "http://localhost:3000"],
    allow_methods=["*"], allow_headers=["*"],
)


@app.exception_handler(ApiError)
async def on_api_error(_: Request, e: ApiError):
    return JSONResponse({"code": e.code, "message": e.message}, e.status)


@app.exception_handler(RequestValidationError)
async def on_invalid(_: Request, e: RequestValidationError):
    return JSONResponse({"code": "INVALID_REQUEST", "message": "입력값을 확인해 주세요."}, 400)


async def current_user(x_user_id: Annotated[int | None, Header()] = None) -> dict:
    if x_user_id not in users:
        raise ApiError(401, "LOGIN_REQUIRED", "로그인이 필요합니다.")
    return users[x_user_id]


User = Annotated[dict, Depends(current_user)]


def available(item: dict) -> int:
    approved = sum(r["itemId"] == item["id"] and r["status"] == "APPROVED" for r in rentals.values())
    return item["totalQuantity"] - approved


def item_view(item: dict) -> dict:
    return {**item, "availableQuantity": available(item)}


def find_item(item_id: int) -> dict:
    if item_id not in items:
        raise ApiError(404, "NOT_FOUND", "물품을 찾을 수 없습니다.")
    return items[item_id]


def add_item(body: ItemIn, owner: dict) -> dict:
    if body.tradeType in ("FREE", "FREE_RENT") and body.price != 0:
        raise ApiError(400, "INVALID_REQUEST", "무료 물품의 가격은 0원이어야 합니다.")
    if (body.tradeType in RENTAL_TYPES) != (body.maxRentalDays is not None):
        raise ApiError(400, "INVALID_REQUEST", "대여 물품에만 최대 대여 일수를 입력해 주세요.")
    is_school = owner["role"] == "INSTITUTION"
    if not is_school and body.totalQuantity != 1:
        raise ApiError(400, "INVALID_REQUEST", "학생 물품은 1개씩 등록할 수 있습니다.")
    item = {
        "id": len(items) + 1, **body.model_dump(), "ownerId": owner["id"],
        "ownerName": owner["nickname"], "sourceType": "SCHOOL" if is_school else "STUDENT",
    }
    items[item["id"]] = item
    return item


for row in SEED["items"]:
    add_item(ItemIn(**row), users[row["ownerId"]])


# 핸들러를 모두 async 로 두면 요청이 한 번에 하나씩 처리되어 수량 계산이 꼬이지 않습니다.
@app.get("/api/users")
async def list_users():
    return list(users.values())


@app.post("/api/images", status_code=201)
async def upload_image(image: UploadFile, request: Request, _: User):
    if not (image.content_type or "").startswith("image/"):
        raise ApiError(400, "INVALID_REQUEST", "사진 파일만 올릴 수 있습니다.")
    images[len(images) + 1] = (await image.read(), image.content_type)
    return {"imageUrl": f"{request.base_url}api/images/{len(images)}"}


@app.get("/api/images/{image_id}")
async def get_image(image_id: int):
    if image_id not in images:
        raise ApiError(404, "NOT_FOUND", "사진을 찾을 수 없습니다.")
    data, content_type = images[image_id]
    return Response(data, media_type=content_type)


@app.post("/api/items", status_code=201)
async def create_item(body: ItemIn, user: User):
    return item_view(add_item(body, user))


@app.get("/api/items")
async def search_items(
    keyword: str = "",
    category: Category | None = None,
    tradeType: Annotated[list[TradeType] | None, Query()] = None,
    sourceType: Literal["SCHOOL", "STUDENT"] | None = None,
    maxPrice: int | None = None,
    rentalDays: int | None = None,
    availableOnly: bool = False,
):
    word = keyword.strip().lower()
    return [
        item_view(i) for i in reversed(items.values())
        if word in f"{i['name']} {i['description']}".lower()
        and (category is None or i["category"] == category)
        and (not tradeType or i["tradeType"] in tradeType)
        and (sourceType is None or i["sourceType"] == sourceType)
        and (maxPrice is None or i["price"] <= maxPrice)
        and (rentalDays is None or (i["maxRentalDays"] or 0) >= rentalDays)
        and (not availableOnly or available(i) > 0)
    ]


@app.get("/api/items/{item_id}")
async def get_item(item_id: int):
    return item_view(find_item(item_id))


@app.post("/api/rentals", status_code=201)
async def request_rental(body: RentalIn, user: User):
    item = find_item(body.itemId)
    if item["tradeType"] not in RENTAL_TYPES or item["ownerId"] == user["id"]:
        raise ApiError(400, "NOT_RENTABLE", "대여를 신청할 수 없는 물품입니다.")
    days = (body.endDate - body.startDate).days + 1
    if not 1 <= days <= item["maxRentalDays"]:
        raise ApiError(400, "INVALID_PERIOD", f"최대 {item['maxRentalDays']}일까지 빌릴 수 있습니다.")
    if available(item) < 1:
        raise ApiError(409, "OUT_OF_STOCK", "지금은 남은 수량이 없습니다.")
    rental = {
        "id": len(rentals) + 1, **body.model_dump(mode="json"), "itemName": item["name"],
        "borrowerId": user["id"], "borrowerName": user["nickname"], "status": "REQUESTED",
    }
    rentals[rental["id"]] = rental
    return rental


@app.get("/api/rentals")
async def list_rentals(user: User, box: Literal["sent", "received"] = "sent"):
    if box == "sent":
        return [r for r in rentals.values() if r["borrowerId"] == user["id"]]
    return [r for r in rentals.values() if items[r["itemId"]]["ownerId"] == user["id"]]


def decide(rental_id: int, user: dict, status: str) -> dict:
    if rental_id not in rentals:
        raise ApiError(404, "NOT_FOUND", "대여 신청을 찾을 수 없습니다.")
    rental = rentals[rental_id]
    item = items[rental["itemId"]]
    if item["ownerId"] != user["id"]:
        raise ApiError(403, "FORBIDDEN", "물품을 등록한 사람만 처리할 수 있습니다.")
    if rental["status"] != "REQUESTED":
        raise ApiError(409, "ALREADY_PROCESSED", "이미 처리된 신청입니다.")
    if status == "APPROVED" and available(item) < 1:
        raise ApiError(409, "OUT_OF_STOCK", "남은 수량이 없어 승인할 수 없습니다.")
    rental["status"] = status
    return rental


@app.post("/api/rentals/{rental_id}/approve")
async def approve(rental_id: int, user: User):
    return decide(rental_id, user, "APPROVED")


@app.post("/api/rentals/{rental_id}/reject")
async def reject(rental_id: int, user: User):
    return decide(rental_id, user, "REJECTED")
