"""AI 서버가 주고받는 데이터 모양.

필드 이름과 코드값은 백엔드의 POST /api/items, GET /api/items 와 같아야 합니다. (docs/ai-api.md)
Field 의 description 은 AI 에게도 그대로 전달되어 지시문 역할을 합니다.
"""

from typing import Literal

from pydantic import BaseModel, Field

Category = Literal[
    "ELECTRONICS",  # 전자기기
    "BOOK",  # 도서·교재
    "STATIONERY",  # 문구·학용품
    "LIVING",  # 생활용품
    "CLOTHING",  # 의류·잡화
    "SPORTS",  # 스포츠·레저
    "EVENT",  # 행사용품
    "ETC",  # 기타
]
TradeType = Literal["SALE", "FREE", "FREE_RENT", "PAID_RENT"]
SourceType = Literal["SCHOOL", "STUDENT"]


class ItemDraft(BaseModel):
    """사진에서 뽑아낸 물품 정보. 등록 양식을 채우거나(name 등) 사진으로 검색할 때(keyword) 씁니다."""

    recognized: bool = Field(description="사진에서 등록할 물품을 하나로 특정할 수 있으면 true")
    name: str = Field(
        description="게시글 제목으로 쓸 한국어 물품명. 30자 이내. recognized 가 false 면 빈 문자열"
    )
    category: Category = Field(description="판단하기 어렵거나 recognized 가 false 면 ETC")
    description: str = Field(
        description="물품 설명 초안. 한국어 1~2문장. recognized 가 false 면 빈 문자열"
    )
    keyword: str = Field(
        description="같은 물품을 검색할 때 쓸 가장 짧은 일반 명사 하나. 색상, 브랜드, 용도, 규격은 뺍니다. "
        "예: 텀블러, 계산기, 노트북. 책이면 과목이나 제목의 핵심 단어. 예: 자료구조. "
        "recognized 가 false 면 빈 문자열"
    )
    brand: str | None = Field(description="로고나 글자로 확인되는 브랜드. 확인되지 않으면 null")
    modelName: str | None = Field(description="글자로 확인되는 모델명. 확인되지 않으면 null")


NOT_RECOGNIZED = ItemDraft(
    recognized=False, name="", category="ETC", description="", keyword="", brand=None, modelName=None
)


class SearchConditions(BaseModel):
    """검색 문장에서 뽑아낸 조건. rentalDays 를 뺀 나머지는 GET /api/items 의 조건 이름과 같습니다."""

    keyword: str | None = Field(
        description="찾는 물품을 가리키는 가장 짧은 핵심 명사 하나. 예: 노트북. 없으면 null"
    )
    category: Category | None = Field(
        description="특정 물품 없이 종류로만 찾을 때 채움. keyword 가 있으면 null"
    )
    tradeType: TradeType | None = Field(
        description="거래 유형이 하나로 정해질 때만 채움. 여러 유형이 가능하거나 언급이 없으면 null"
    )
    sourceType: SourceType | None = Field(
        description="학교 물품만 원하면 SCHOOL, 학생 물품만 원하면 STUDENT, 언급 없으면 null"
    )
    maxPrice: int | None = Field(description="가격 상한(원). 무료만 원하면 0. 언급 없으면 null")
    rentableOnly: bool = Field(description="빌리려는 문장이면 true, 아니면 false")
    sort: Literal["PRICE_ASC", "PRICE_DESC"] | None = Field(
        description="싼 것부터 원하면 PRICE_ASC, 비싼 것부터 원하면 PRICE_DESC, 언급 없으면 null"
    )
    rentalDays: int | None = Field(description="빌리려는 일수. 언급 없으면 null")


class ImageAnalysisResponse(ItemDraft):
    mode: Literal["live", "mock"]


class ParseSearchRequest(BaseModel):
    query: str = Field(min_length=1, max_length=200)


class ParseSearchResponse(SearchConditions):
    mode: Literal["live", "mock"]
