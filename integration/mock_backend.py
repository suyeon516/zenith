"""연습용 백엔드. 실제 백엔드를 켤 수 없을 때 화면 개발과 통합 테스트에 씁니다.

백엔드 담당자의 'CampusLoop API 명세'(2026-12-23)를 메모리에서만 흉내 냅니다.
시연에 필요한 것만 있고, 물품 수정·삭제, 프로필 수정, 채팅, 로그아웃, GET /api/codes 는 없습니다.
실제 백엔드가 기준이며, 서버를 끄면 데이터가 초기화됩니다.
"""

import json
import secrets
from datetime import date, datetime
from pathlib import Path
from typing import Annotated, Literal

from fastapi import Depends, FastAPI, Header, Request, Response, UploadFile
from fastapi.exceptions import RequestValidationError
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

Category = Literal["ELECTRONICS", "BOOK", "STATIONERY", "CLOTHING", "SPORTS", "LIVING", "EVENT", "ETC"]
TradeType = Literal["SALE", "FREE", "FREE_RENT", "PAID_RENT"]
ItemStatus = Literal["AVAILABLE", "PAUSED", "CLOSED"]
RENTAL_TYPES = ("FREE_RENT", "PAID_RENT")
PAID_TYPES = ("SALE", "PAID_RENT")
IMAGE_TYPES = {"image/jpeg": "jpg", "image/png": "png", "image/webp": "webp"}


class ApiError(Exception):
    def __init__(self, status: int, code: str, message: str):
        self.status, self.code, self.message = status, code, message


class LoginIn(BaseModel):
    userId: int


class ItemIn(BaseModel):
    name: str = Field(min_length=1, max_length=100)
    description: str | None = Field(default=None, max_length=2000)
    category: Category
    tradeType: TradeType
    price: int | None = Field(default=None, ge=0)
    totalQuantity: int | None = Field(default=None, ge=1)
    availableFrom: date | None = None
    availableTo: date | None = None
    imageUrl: str | None = Field(default=None, max_length=500)
    location: str | None = Field(default=None, max_length=100)
    showRealName: bool = False


class StatusIn(BaseModel):
    status: ItemStatus


class RentalIn(BaseModel):
    itemId: int
    startDate: date
    endDate: date
    quantity: int | None = Field(default=None, ge=1)
    message: str | None = None


SEED = json.loads((Path(__file__).parent / "seed.json").read_text(encoding="utf-8"))
users = {u["id"]: u for u in SEED["users"]}
tokens: dict[str, int] = {}
items: dict[int, dict] = {}
rentals: dict[int, dict] = {}
images: dict[str, tuple[bytes, str]] = {}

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


async def current_user(authorization: Annotated[str, Header()] = "") -> dict:
    user_id = tokens.get(authorization.removeprefix("Bearer "))
    if user_id is None:
        raise ApiError(401, "UNAUTHORIZED", "로그인이 필요합니다.")
    return users[user_id]


User = Annotated[dict, Depends(current_user)]


def owner_view(item: dict) -> dict:
    owner = users[item["ownerId"]]
    return {"id": owner["id"], "nickname": owner["realName"] if item["showRealName"] else owner["nickname"]}


def now() -> str:
    return datetime.now().isoformat(timespec="seconds")


def used(item: dict, status: str) -> int:
    return sum(r["quantity"] for r in rentals.values() if r["itemId"] == item["id"] and r["status"] == status)


def item_view(item: dict) -> dict:
    reserved, rented = used(item, "RESERVED"), used(item, "RENTED")
    available = item["totalQuantity"] - reserved - rented
    in_period = item["availableTo"] is None or item["availableTo"] >= str(date.today())
    rentable = (
        item["tradeType"] in RENTAL_TYPES and item["status"] == "AVAILABLE" and available > 0 and in_period
    )
    return {
        **{k: v for k, v in item.items() if k not in ("ownerId", "showRealName")},
        "owner": owner_view(item), "reservedQuantity": reserved, "rentedQuantity": rented,
        "availableQuantity": available, "rentable": rentable,
    }


def rental_view(r: dict) -> dict:
    item = items[r["itemId"]]
    days = (date.fromisoformat(r["endDate"]) - date.fromisoformat(r["startDate"])).days + 1
    return {
        **{k: v for k, v in r.items() if k not in ("itemId", "borrowerId")},
        "overdue": r["status"] == "RENTED" and r["endDate"] < str(date.today()),
        "item": {k: item[k] for k in ("id", "name", "imageUrl", "sourceType", "tradeType")},
        "owner": owner_view(item), "borrower": {"id": r["borrowerId"], "realName": users[r["borrowerId"]]["realName"]},
        "totalPrice": item["price"] * days * r["quantity"],
    }


def find(table: dict, key: int, label: str) -> dict:
    if key not in table:
        raise ApiError(404, "NOT_FOUND", f"{label}을 찾을 수 없습니다.")
    return table[key]


def require_owner(item: dict, user: dict):
    if item["ownerId"] != user["id"]:
        raise ApiError(403, "FORBIDDEN", "물품을 등록한 사람만 할 수 있습니다.")


def require_stock(item: dict, quantity: int):
    left = item_view(item)["availableQuantity"]
    if left < quantity:
        raise ApiError(409, "OUT_OF_STOCK", f"대여 가능 수량이 부족합니다. (현재 {left}개)")


def add_item(body: ItemIn, owner: dict) -> dict:
    is_school = owner["role"] == "INSTITUTION"
    is_rent = body.tradeType in RENTAL_TYPES
    quantity = body.totalQuantity or 1
    if is_school and not is_rent:
        raise ApiError(400, "INVALID_REQUEST", "기관 물품은 대여만 등록할 수 있습니다.")
    if not is_school and quantity != 1:
        raise ApiError(400, "INVALID_REQUEST", "학생 물품은 1개씩 등록할 수 있습니다.")
    if body.tradeType in PAID_TYPES and body.price is None:
        raise ApiError(400, "INVALID_REQUEST", "가격을 입력해 주세요.")
    if is_rent and body.availableFrom and body.availableTo and body.availableTo < body.availableFrom:
        raise ApiError(400, "INVALID_REQUEST", "대여 가능 기간을 확인해 주세요.")
    if body.showRealName and owner["realName"] is None:
        raise ApiError(400, "INVALID_REQUEST", "확인된 실명이 없어 닉네임으로만 등록할 수 있습니다.")
    item = {
        **body.model_dump(mode="json"), "id": len(items) + 1, "ownerId": owner["id"],
        "sourceType": "SCHOOL" if is_school else "STUDENT", "status": "AVAILABLE",
        "totalQuantity": quantity, "price": body.price if body.tradeType in PAID_TYPES else 0,
        "createdAt": now(),
    }
    if not is_rent:
        item["availableFrom"] = item["availableTo"] = None
    items[item["id"]] = item
    return item


for row in SEED["items"]:
    add_item(ItemIn(**row), users[row["ownerId"]])


# 핸들러를 모두 async 로 두면 요청이 한 번에 하나씩 처리되어 수량 계산이 꼬이지 않습니다.
@app.get("/api/auth/demo-users")
async def demo_users():
    return [{k: u[k] for k in ("id", "email", "nickname", "role")} for u in users.values()]


@app.post("/api/auth/demo-login")
async def demo_login(body: LoginIn):
    user = find(users, body.userId, "데모 계정")
    token = secrets.token_hex(16)
    tokens[token] = user["id"]
    return {"token": token, "user": user}


@app.get("/api/auth/me")
async def me(user: User):
    return user


@app.post("/api/images")
async def upload_image(file: UploadFile, _: User):
    data = await file.read()
    if file.content_type not in IMAGE_TYPES or len(data) > 10 * 1024 * 1024:
        raise ApiError(400, "INVALID_REQUEST", "JPG, PNG, WEBP 사진을 10MB까지 올릴 수 있습니다.")
    name = f"{secrets.token_hex(8)}.{IMAGE_TYPES[file.content_type]}"
    images[name] = (data, file.content_type)
    return {"imageUrl": f"/uploads/{name}"}


@app.get("/uploads/{name}")
async def get_image(name: str):
    if name not in images:
        raise ApiError(404, "NOT_FOUND", "사진을 찾을 수 없습니다.")
    data, content_type = images[name]
    return Response(data, media_type=content_type)


@app.get("/api/items")
async def search_items(
    keyword: str = "",
    category: Category | None = None,
    tradeType: TradeType | None = None,
    sourceType: Literal["SCHOOL", "STUDENT"] | None = None,
    minPrice: int | None = None,
    maxPrice: int | None = None,
    rentableOnly: bool = False,
    sort: Literal["LATEST", "PRICE_ASC", "PRICE_DESC"] = "LATEST",
):
    word = keyword.strip().lower()
    found = [
        v for v in map(item_view, reversed(items.values()))
        if v["status"] == "AVAILABLE"
        and word in f"{v['name']} {v['description'] or ''}".lower()
        and category in (None, v["category"])
        and tradeType in (None, v["tradeType"])
        and sourceType in (None, v["sourceType"])
        and (minPrice is None or v["price"] >= minPrice)
        and (maxPrice is None or v["price"] <= maxPrice)
        and (not rentableOnly or v["rentable"])
    ]
    if sort != "LATEST":
        found.sort(key=lambda v: v["price"], reverse=sort == "PRICE_DESC")
    return found


@app.post("/api/items")
async def create_item(body: ItemIn, user: User):
    return item_view(add_item(body, user))


@app.get("/api/items/me")
async def my_items(user: User):
    return [item_view(i) for i in reversed(items.values()) if i["ownerId"] == user["id"]]


@app.get("/api/items/{item_id}")
async def get_item(item_id: int):
    return item_view(find(items, item_id, "물품"))


@app.patch("/api/items/{item_id}/status")
async def change_status(item_id: int, body: StatusIn, user: User):
    item = find(items, item_id, "물품")
    require_owner(item, user)
    item["status"] = body.status
    return item_view(item)


@app.post("/api/rentals")
async def request_rental(body: RentalIn, user: User):
    item = find(items, body.itemId, "물품")
    quantity = body.quantity or 1
    start, end = str(body.startDate), str(body.endDate)
    if user["role"] != "STUDENT":
        raise ApiError(403, "FORBIDDEN", "학생만 대여를 신청할 수 있습니다.")
    if item["tradeType"] not in RENTAL_TYPES or item["ownerId"] == user["id"]:
        raise ApiError(400, "INVALID_REQUEST", "대여를 신청할 수 없는 물품입니다.")
    if item["status"] != "AVAILABLE":
        raise ApiError(409, "INVALID_STATUS", "지금은 대여할 수 없는 물품입니다.")
    if end < start or start < (item["availableFrom"] or start) or end > (item["availableTo"] or end):
        raise ApiError(400, "INVALID_REQUEST", "대여 기간을 확인해 주세요.")
    if any(
        r["itemId"] == item["id"] and r["borrowerId"] == user["id"] and r["status"] == "PENDING"
        for r in rentals.values()
    ):
        raise ApiError(409, "DUPLICATE_REQUEST", "이미 승인을 기다리는 신청이 있습니다.")
    require_stock(item, quantity)
    rental = {
        "id": len(rentals) + 1, "status": "PENDING", "itemId": item["id"], "borrowerId": user["id"],
        "quantity": quantity, "startDate": start, "endDate": end, "message": body.message, "createdAt": now(),
    }
    rentals[rental["id"]] = rental
    return rental_view(rental)


@app.get("/api/rentals/me")
async def my_rentals(user: User):
    return [rental_view(r) for r in reversed(rentals.values()) if r["borrowerId"] == user["id"]]


@app.get("/api/rentals/received")
async def received_rentals(user: User):
    return [rental_view(r) for r in reversed(rentals.values()) if items[r["itemId"]]["ownerId"] == user["id"]]


# 등록자가 누르는 버튼: 지금 상태 → 바뀌는 상태
OWNER_ACTIONS = {
    "approve": ("PENDING", "RESERVED"),
    "reject": ("PENDING", "REJECTED"),
    "start": ("RESERVED", "RENTED"),
    "return": ("RENTED", "RETURNED"),
}


@app.patch("/api/rentals/{rental_id}/{action}")
async def change_rental(rental_id: int, action: Literal["approve", "reject", "start", "return", "cancel"], user: User):
    rental = find(rentals, rental_id, "대여 신청")
    item = items[rental["itemId"]]
    if action == "cancel":
        by_owner = item["ownerId"] == user["id"] and rental["status"] != "PENDING"
        if rental["borrowerId"] != user["id"] and not by_owner:
            raise ApiError(403, "FORBIDDEN", "취소할 권한이 없습니다.")
        allowed, target = ("PENDING", "RESERVED"), "CANCELLED"
    else:
        require_owner(item, user)
        before, target = OWNER_ACTIONS[action]
        allowed = (before,)
    if rental["status"] not in allowed:
        raise ApiError(409, "INVALID_STATUS", "지금 상태에서는 할 수 없는 작업입니다.")
    if action == "approve":
        require_stock(item, rental["quantity"])
    rental["status"] = target
    return rental_view(rental)
