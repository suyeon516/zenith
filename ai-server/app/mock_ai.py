"""연습용 가짜 AI. 사진을 실제로 보지 않습니다.

API 키 없이 화면을 연결해 보기 위한 용도이며, 응답의 mode 가 "mock" 으로 표시됩니다.
"""

from .schemas import NOT_RECOGNIZED, ItemDraft, SearchConditions


def analyze_image(filename: str) -> ItemDraft:
    if "unknown" in filename.lower():  # 인식 실패 화면을 확인하고 싶을 때 쓰는 파일 이름
        return NOT_RECOGNIZED
    return ItemDraft(
        recognized=True,
        name="공학용 계산기",
        category="ELECTRONICS",
        keyword="계산기",
        brand=None,
        modelName=None,
        description="[연습용 응답] 숫자판과 함수 버튼이 있는 공학용 계산기입니다.",
    )


def parse_search(query: str) -> SearchConditions:
    return SearchConditions(
        keyword=next((w for w in ("노트북", "계산기", "우산", "천막") if w in query), None),
        category=None,
        tradeType=None,
        sourceType=None,
        maxPrice=None,
        rentableOnly=any(word in query for word in ("빌", "대여")),
        sort=None,
        rentalDays=1 if "하루" in query else None,
    )
