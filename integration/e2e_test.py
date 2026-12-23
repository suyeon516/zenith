"""시연 시나리오 8단계와 반납까지를 실제 서버에 순서대로 실행해 보는 통합 테스트.

    python integration/e2e_test.py --image 내사진.jpg

백엔드 담당자의 'CampusLoop API 명세'(2026-12-23)를 기준으로 확인합니다.
테스트용 물품 2개를 등록하고, 끝나면 '거래 완료'로 바꿔 검색에 나오지 않게 합니다.
"""

import argparse
import sys
import uuid
from datetime import date, timedelta
from pathlib import Path

import httpx

sys.stdout.reconfigure(encoding="utf-8")
args = argparse.ArgumentParser()
args.add_argument("--backend", default="http://localhost:8080")
args.add_argument("--ai", default="http://localhost:8001")
args.add_argument("--image", type=Path, required=True, help="물품이 찍힌 JPG, PNG, WEBP 사진")
args.add_argument("--allow-mock", action="store_true", help="연습용 AI 응답도 통과로 인정")
opt = args.parse_args()

http = httpx.Client(timeout=70)
TODAY = date.today()
created: list[tuple[int, str]] = []  # (물품 번호, 등록자 토큰)


def call(method, path, token=None, error=None, **kw):
    """요청을 보냅니다. error=(상태, 코드) 를 주면 그 오류가 나야 통과입니다."""
    headers = {"Authorization": f"Bearer {token}"} if token else {}
    base = opt.ai if path.startswith("/ai/") else opt.backend
    res = http.request(method, base + path, headers=headers, **kw)
    where = f"{method} {path} → {res.status_code}: {res.text[:300]}"
    if error is None:
        assert res.is_success, where
        return res.json()
    assert res.status_code == error[0], f"{where} (기대값 {error[0]})"
    assert res.json().get("code") == error[1], f"{where} (기대값 {error[1]})"


def step(text):
    print(f"  통과  {text}")


def register(token, body):
    item = call("POST", "/api/items", token, json=body)
    created.append((item["id"], token))
    return item


def rent(token, item_id, days=1, quantity=1, error=None):
    body = {"itemId": item_id, "startDate": str(TODAY), "endDate": str(TODAY + timedelta(days=days - 1)), "quantity": quantity}
    return call("POST", "/api/rentals", token, error, json=body)


def act(token, rental, action, error=None):
    return call("PATCH", f"/api/rentals/{rental['id']}/{action}", token, error)


def left(item):
    return call("GET", f"/api/items/{item['id']}")["availableQuantity"]


def main():
    mark = uuid.uuid4().hex[:6]  # 이번 실행에서 만든 물품만 찾기 위한 표시

    accounts = call("GET", "/api/auth/demo-users")
    students = [u["id"] for u in accounts if u["role"] == "STUDENT"]
    schools = [u["id"] for u in accounts if u["role"] == "INSTITUTION"]
    assert len(students) >= 2 and schools, f"학생 2명과 기관 1곳이 필요합니다: {accounts}"
    owner, borrower, school = (
        call("POST", "/api/auth/demo-login", json={"userId": i})["token"] for i in (*students[:2], schools[0])
    )
    assert call("GET", "/api/auth/me", owner)["id"] == students[0]
    step("1. 학생 두 명과 기관 담당자로 데모 로그인했다")

    kind = {".png": "image/png", ".webp": "image/webp"}.get(opt.image.suffix.lower(), "image/jpeg")
    photo = {"file": (opt.image.name, opt.image.read_bytes(), kind)}
    image_url = call("POST", "/api/images", owner, files=photo)["imageUrl"]
    assert http.get(opt.backend + image_url).is_success, f"올린 사진을 볼 수 없습니다: {image_url}"
    step("2. 사진을 업로드했고 다시 볼 수 있다")

    draft = call("POST", "/ai/analyze-image", files=photo)
    assert opt.allow_mock or draft["mode"] == "live", "AI 서버가 연습용(mock) 모드입니다. .env 의 AI_MODE 를 확인하세요."
    assert draft["recognized"], "AI 가 사진 속 물품을 알아보지 못했습니다. 다른 사진으로 시도하세요."
    step(f"3. AI 결과: {draft['name']} / {draft['category']} (mode={draft['mode']})")

    item = register(owner, {
        "name": f"{draft['name']} {mark}", "category": draft["category"], "description": draft["description"],
        "tradeType": "PAID_RENT", "price": 1000, "imageUrl": image_url,
    })
    assert (item["sourceType"], item["availableQuantity"], item["rentable"]) == ("STUDENT", 1, True), item
    step("4. AI 초안으로 학생 물품을 등록했다")

    official = register(school, {
        "name": f"테스트 천막 {mark}", "category": "EVENT", "tradeType": "FREE_RENT", "totalQuantity": 5,
    })
    found = call("GET", "/api/items", params={"keyword": mark})
    assert {i["sourceType"] for i in found} == {"SCHOOL", "STUDENT"}, found
    only_event = call("GET", "/api/items", params={"keyword": mark, "category": "EVENT"})
    assert official["id"] in [i["id"] for i in only_event], only_event
    assert all(i["category"] == "EVENT" for i in only_event), only_event
    step("5. 통합 검색에 학교와 학생 물품이 함께 나오고 카테고리 필터가 동작한다")

    # 사진 검색: 짧은 검색어로 먼저 찾고, 없으면 같은 카테고리로 넓힙니다. (AiSearchBox 와 같은 순서)
    for query in ({"keyword": draft["keyword"]}, {"category": draft["category"]}):
        photo_found = call("GET", "/api/items", params=query)
        if photo_found:
            break
    assert item["id"] in [i["id"] for i in photo_found], f"사진 검색어 '{draft['keyword']}' 로 방금 등록한 물품을 찾지 못했습니다."
    step(f"   사진 검색: '{draft['keyword']}' 로 같은 물품을 찾았다")

    assert call("GET", f"/api/items/{item['id']}")["name"] == item["name"]
    step("6. 로그인 없이 상세 정보를 조회했다")

    rental = rent(borrower, item["id"], days=2)
    assert (rental["status"], rental["totalPrice"]) == ("PENDING", 2000), rental
    assert left(item) == 1, "신청만으로 수량이 줄면 안 됩니다."
    step("7. 이틀 대여를 신청했다. 대여료는 2,000원이고 수량은 아직 줄지 않는다 (TC-008)")

    act(borrower, rental, "approve", error=(403, "FORBIDDEN"))
    assert rental["id"] in [r["id"] for r in call("GET", "/api/rentals/received", owner)]
    act(owner, rental, "approve")
    mine = {r["id"]: r["status"] for r in call("GET", "/api/rentals/me", borrower)}
    assert mine.get(rental["id"]) == "RESERVED", mine
    after = call("GET", f"/api/items/{item['id']}")
    assert (after["availableQuantity"], after["rentable"]) == (0, False), after
    step("8. 등록자만 승인할 수 있고, 승인하면 수량이 줄어든다")

    print("추가 규칙")
    act(owner, rental, "approve", error=(409, "INVALID_STATUS"))
    rent(borrower, item["id"], error=(409, "OUT_OF_STOCK"))
    step("이미 처리된 신청과 남은 수량이 없는 물품은 막는다")

    assert act(owner, rental, "start")["status"] == "RENTED" and left(item) == 0
    assert act(owner, rental, "return")["status"] == "RETURNED" and left(item) == 1
    step("물품을 전달하고 반납을 확인하면 수량이 복구된다 (TC-011)")

    two = rent(borrower, official["id"], quantity=2)
    rent(borrower, official["id"], error=(409, "DUPLICATE_REQUEST"))
    act(school, two, "approve")
    assert left(official) == 3
    act(borrower, two, "cancel")
    assert left(official) == 5
    step("학교 물품 5개 중 2개를 승인하면 3개가 남고, 취소하면 5개로 돌아온다 (TC-003)")

    refused = rent(borrower, official["id"])
    assert act(school, refused, "reject")["status"] == "REJECTED" and left(official) == 5
    step("거절은 수량에 영향이 없다")

    call("GET", "/api/rentals/me", error=(401, "UNAUTHORIZED"))
    rent(school, item["id"], error=(403, "FORBIDDEN"))
    step("로그인하지 않은 사람과 기관 담당자의 대여 신청을 막는다")


def hide_test_items():
    for item_id, token in created:
        call("PATCH", f"/api/items/{item_id}/status", token, json={"status": "CLOSED"})


print("시연 시나리오")
failed = False
for job in (main, hide_test_items):
    try:
        job()
    except (AssertionError, httpx.HTTPError, OSError, KeyError, ValueError) as e:
        print(f"  실패  {type(e).__name__}: {e}")
        failed = True
if failed:
    sys.exit(1)
print("모두 통과했습니다.")
