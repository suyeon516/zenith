"""AI 서버가 주고받는 데이터 모양.

여기 있는 코드값(카테고리, 거래 유형)은 docs/api-contract.md 와 같아야 합니다.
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
    """사진에서 뽑아낸 물품 등록 초안. 사용자가 확인·수정한 뒤 저장합니다."""

    recognized: bool = Field(description="사진에서 등록할 물품을 하나로 특정할 수 있으면 true")
    itemName: str | None = Field(
        description="게시글 제목으로 쓸 한국어 물품명. 30자 이내. recognized 가 false 면 null"
    )
    category: Category | None = Field(description="recognized 가 false 면 null")
    brand: str | None = Field(description="로고나 글자로 확인되는 브랜드. 확인되지 않으면 null")
    modelName: str | None = Field(description="글자로 확인되는 모델명. 확인되지 않으면 null")
    description: str | None = Field(
        description="물품 설명 초안. 한국어 1~2문장. recognized 가 false 면 null"
    )


class SearchConditions(BaseModel):
    """검색 문장에서 뽑아낸 조건. 필드 이름이 GET /api/items 의 쿼리 이름과 같습니다."""

    keyword: str | None = Field(
        description="찾는 물품을 가리키는 가장 짧은 핵심 명사 하나. 예: 노트북. 없으면 null"
    )
    category: Category | None = Field(
        description="특정 물품 없이 종류로만 찾을 때 채움. keyword 가 있으면 null"
    )
    tradeType: list[TradeType] = Field(
        description="해당하는 거래 유형 모두. 언급이 없으면 빈 배열"
    )
    sourceType: SourceType | None = Field(
        description="학교 물품만 원하면 SCHOOL, 학생 물품만 원하면 STUDENT, 언급 없으면 null"
    )
    maxPrice: int | None = Field(description="가격 상한(원). 언급 없으면 null")
    rentalDays: int | None = Field(description="빌리려는 일수. 언급 없으면 null")


class ImageAnalysisResponse(ItemDraft):
    mode: Literal["live", "mock"]


class ParseSearchRequest(BaseModel):
    query: str = Field(min_length=1, max_length=200)


class ParseSearchResponse(SearchConditions):
    mode: Literal["live", "mock"]
