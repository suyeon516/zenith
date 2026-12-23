"""시연 시나리오 8단계를 실제 서버에 순서대로 실행해 보는 통합 테스트.

    python integration/e2e_test.py --image 내사진.jpg

백엔드는 docs/api-contract.md 규격을 따르고 seed.json 의 사용자 4명이 있어야 합니다.
실행할 때마다 테스트용 물품 2개가 새로 등록되므로 시연 직전에는 데이터를 초기화하세요.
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
args.add_argument("--image", type=Path, required=True, help="물품이 찍힌 사진")
args.add_argument("--allow-mock", action="store_true", help="연습용 AI 응답도 통과로 인정")
opt = args.parse_args()

http = httpx.Client(timeout=70)
STUDENT, OTHER, SCHOOL = 1, 2, 3
TODAY = date.today()


def call(method, path, user=None, expect=200, **kw):
    headers = {"X-User-Id": str(user)} if user else {}
    base = opt.ai if path.startswith("/ai/") else opt.backend
    res = http.request(method, base + path, headers=headers, **kw)
    assert res.status_code == expect, f"{method} {path} → {res.status_code} (기대값 {expect}): {res.text[:300]}"
    return res.json()


def step(text):
    print(f"  통과  {text}")


def rent(user, item_id, days=1, expect=201):
    period = {"startDate": str(TODAY), "endDate": str(TODAY + timedelta(days=days - 1))}
    return call("POST", "/api/rentals", user, expect, json={"itemId": item_id, **period})


def main():
    mark = uuid.uuid4().hex[:6]  # 이번 실행에서 만든 물품만 찾기 위한 표시

    roles = {u["id"]: u["role"] for u in call("GET", "/api/users")}
    assert roles.get(STUDENT) == roles.get(OTHER) == "STUDENT" and roles.get(SCHOOL) == "INSTITUTION", roles
    step("1. 데모 계정에 학생과 기관 담당자가 있다")

    photo = {"image": (opt.image.name, opt.image.read_bytes(), "image/jpeg")}
    image_url = call("POST", "/api/images", STUDENT, 201, files=photo)["imageUrl"]
    step("2. 사진을 업로드했다")

    draft = call("POST", "/ai/analyze-image", files=photo)
    assert opt.allow_mock or draft["mode"] == "live", "AI 서버가 연습용(mock) 모드입니다. .env 의 AI_MODE 를 확인하세요."
    assert draft["recognized"], "AI 가 사진 속 물품을 알아보지 못했습니다. 다른 사진으로 시도하세요."
    step(f"3. AI 결과: {draft['itemName']} / {draft['category']} (mode={draft['mode']})")

    item = call("POST", "/api/items", STUDENT, 201, json={
        "name": f"{draft['itemName']} {mark}", "description": draft["description"],
        "category": draft["category"], "tradeType": "FREE_RENT", "price": 0,
        "maxRentalDays": 7, "totalQuantity": 1, "imageUrl": image_url,
    })
    assert item["sourceType"] == "STUDENT" and item["availableQuantity"] == 1, item
    step("4. AI 초안으로 학생 물품을 등록했다")

    official = call("POST", "/api/items", SCHOOL, 201, json={
        "name": f"테스트 천막 {mark}", "description": "통합 테스트용", "category": "EVENT",
        "tradeType": "FREE_RENT", "price": 0, "maxRentalDays": 3, "totalQuantity": 5, "imageUrl": None,
    })
    found = call("GET", "/api/items", OTHER, params={"keyword": mark})
    assert {i["sourceType"] for i in found} == {"SCHOOL", "STUDENT"}, found
    only_event = call("GET", "/api/items", OTHER, params={"keyword": mark, "category": "EVENT"})
    assert official["id"] in [i["id"] for i in only_event], only_event
    assert all(i["category"] == "EVENT" for i in only_event), only_event
    step("5. 통합 검색에 학교와 학생 물품이 함께 나오고 카테고리 필터가 동작한다")

    assert call("GET", f"/api/items/{item['id']}", OTHER)["name"] == item["name"]
    step("6. 상세 정보를 조회했다")

    rental = rent(OTHER, item["id"])
    assert rental["status"] == "REQUESTED"
    assert call("GET", f"/api/items/{item['id']}", OTHER)["availableQuantity"] == 1, "신청만으로 수량이 줄면 안 됩니다."
    step("7. 대여를 신청했고, 신청만으로는 수량이 줄지 않는다")

    call("POST", f"/api/rentals/{rental['id']}/approve", OTHER, 403)
    received = call("GET", "/api/rentals", STUDENT, params={"box": "received"})
    assert rental["id"] in [r["id"] for r in received], received
    call("POST", f"/api/rentals/{rental['id']}/approve", STUDENT)
    sent = call("GET", "/api/rentals", OTHER, params={"box": "sent"})
    assert next(r for r in sent if r["id"] == rental["id"])["status"] == "APPROVED", sent
    assert call("GET", f"/api/items/{item['id']}", OTHER)["availableQuantity"] == 0
    step("8. 소유자만 승인할 수 있고, 승인하면 수량이 줄어든다")

    print("추가 규칙")
    call("POST", f"/api/rentals/{rental['id']}/approve", STUDENT, 409)
    rent(OTHER, item["id"], expect=409)
    step("이미 처리된 신청과 남은 수량이 없는 물품은 막는다")

    approved = [rent(OTHER, official["id"]) for _ in range(2)]
    for r in approved:
        call("POST", f"/api/rentals/{r['id']}/approve", SCHOOL)
    assert call("GET", f"/api/items/{official['id']}")["availableQuantity"] == 3
    refused = rent(STUDENT, official["id"])
    call("POST", f"/api/rentals/{refused['id']}/reject", SCHOOL)
    assert call("GET", f"/api/items/{official['id']}")["availableQuantity"] == 3
    step("학교 물품 5개 중 2개를 승인하면 3개가 남고, 거절은 수량에 영향이 없다 (TC-003)")

    rent(OTHER, official["id"], days=4, expect=400)
    step("최대 대여 일수를 넘는 신청은 막는다")


print("시연 시나리오")
try:
    main()
except (AssertionError, httpx.HTTPError, OSError, KeyError) as e:
    print(f"  실패  {type(e).__name__}: {e}")
    sys.exit(1)
print("모두 통과했습니다.")
