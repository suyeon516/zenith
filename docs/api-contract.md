# CampusLoop API 규격 (초안)

개발 시작 후 30분 안에 세 명이 함께 확정할 문서입니다. 바꾸면 세 명 모두에게 알리고,
`integration/mock_backend.py` 와 `integration/e2e_test.py` 도 같이 고칩니다.

| 서버 | 주소 | 담당 |
| --- | --- | --- |
| 프론트엔드 (React) | http://localhost:5173 | 담당자 1 |
| 백엔드 (Spring Boot) | http://localhost:8080 | 담당자 2 |
| AI 서버 (FastAPI) | http://localhost:8001 | 담당자 3 |

프론트엔드가 백엔드와 AI 서버를 각각 직접 호출합니다. 백엔드와 AI 서버는 서로 호출하지 않습니다.
두 서버 모두 `http://localhost:5173` 의 요청을 허용(CORS)해야 합니다.

## 공통 약속

- 로그인한 사용자는 요청 헤더 `X-User-Id: 1` 로 구분합니다. **데모 전용이며 실제 보안 기능이 아닙니다.**
- 날짜는 `2026-12-24`, 금액은 원 단위 정수입니다.
- 오류는 항상 `{ "code": "FORBIDDEN", "message": "화면에 보여줄 한국어 문장" }` 모양입니다.

### 코드값

| 이름 | 값 |
| --- | --- |
| role | `STUDENT` 학생, `INSTITUTION` 기관 담당자 |
| sourceType | `SCHOOL` 학교 물품, `STUDENT` 학생 물품 |
| tradeType | `SALE` 판매, `FREE` 나눔, `FREE_RENT` 무료 대여, `PAID_RENT` 유료 대여 |
| category | `ELECTRONICS` 전자기기, `BOOK` 도서·교재, `STATIONERY` 문구·학용품, `LIVING` 생활용품, `CLOTHING` 의류·잡화, `SPORTS` 스포츠·레저, `EVENT` 행사용품, `ETC` 기타 |
| rental status | `REQUESTED` 승인 대기, `APPROVED` 예약 확정, `REJECTED` 거절 |

## AI 서버 (구현 완료)

### POST /ai/analyze-image

`multipart/form-data`, 필드 이름 `image`. JPG·PNG·WEBP, 10MB 이하.

```json
{
  "recognized": true,
  "itemName": "카시오 공학용 계산기",
  "category": "ELECTRONICS",
  "brand": "CASIO",
  "modelName": null,
  "description": "숫자판과 함수 버튼이 있는 공학용 계산기입니다.",
  "mode": "live"
}
```

- `recognized` 가 `false` 면 나머지 값은 모두 `null` 입니다. 사용자가 직접 입력하게 합니다.
- `mode` 가 `mock` 이면 사진을 보지 않은 연습용 응답입니다. 화면에 표시해야 합니다.

| 상태 | code | 의미 |
| --- | --- | --- |
| 400 | `UNSUPPORTED_IMAGE`, `EMPTY_IMAGE`, `INVALID_REQUEST` | 파일 문제 |
| 413 | `IMAGE_TOO_LARGE` | 10MB 초과 |
| 502 / 504 | `AI_FAILED`, `AI_TIMEOUT` | 분석 실패. 직접 입력으로 진행 |
| 503 | `AI_NOT_CONFIGURED`, `AI_BUSY` | API 키 문제, 요청 과다 |

### POST /ai/parse-search (시간이 남으면 화면 연결)

요청 `{ "query": "하루 정도 빌릴 수 있는 노트북 찾아줘" }`

```json
{
  "keyword": "노트북", "category": null, "tradeType": ["FREE_RENT", "PAID_RENT"],
  "sourceType": null, "maxPrice": null, "rentalDays": 1, "mode": "live"
}
```

필드 이름이 `GET /api/items` 의 쿼리 이름과 같습니다. `null` 이 아닌 값만 그대로 붙여 호출하면 됩니다.

## 백엔드 (담당자 2 와 합의 필요)

| 메서드와 주소 | 설명 |
| --- | --- |
| `GET /api/users` | 데모 로그인 화면에 보여줄 계정 목록 |
| `POST /api/images` | `multipart` 필드 `image` → `{ "imageUrl": "..." }` |
| `POST /api/items` | 물품 등록 (201) |
| `GET /api/items` | 통합 목록·검색 |
| `GET /api/items/{id}` | 상세 |
| `POST /api/rentals` | 대여 신청 (201) `{ itemId, startDate, endDate }` |
| `GET /api/rentals?box=sent` | 내가 신청한 대여. `box=received` 는 내가 승인할 대여 |
| `POST /api/rentals/{id}/approve` | 승인 |
| `POST /api/rentals/{id}/reject` | 거절 |

### User

```json
{ "id": 1, "nickname": "김루프", "role": "STUDENT" }
```

### Item

등록할 때 보내는 값:

```json
{
  "name": "공학용 계산기", "description": "...", "category": "ELECTRONICS",
  "tradeType": "FREE_RENT", "price": 0, "maxRentalDays": 7,
  "totalQuantity": 1, "imageUrl": null
}
```

응답에는 `id`, `ownerId`, `ownerName`, `sourceType`, `availableQuantity` 가 추가됩니다.

- `sourceType` 은 클라이언트가 보내지 않습니다. 등록자의 role 로 서버가 정합니다.
- `price` 는 `SALE` 이면 판매가, `PAID_RENT` 면 **하루 대여료**입니다. `FREE`, `FREE_RENT` 는 0 이어야 합니다.
- `maxRentalDays` 는 대여 유형에서만 필수이고, 나머지는 `null` 입니다.
- 학생 물품의 `totalQuantity` 는 항상 1 입니다.

### GET /api/items 쿼리 (모두 선택)

`keyword`(이름·설명 포함), `category`, `tradeType`(여러 번 가능), `sourceType`,
`maxPrice`(이하), `rentalDays`(`maxRentalDays` 가 이 값 이상), `availableOnly=true`

### Rental

```json
{
  "id": 1, "itemId": 3, "itemName": "빔프로젝터", "borrowerId": 2, "borrowerName": "이나눔",
  "startDate": "2026-12-24", "endDate": "2026-12-25", "status": "REQUESTED"
}
```

### 반드시 지킬 규칙

| 상황 | 응답 |
| --- | --- |
| `SALE`, `FREE` 물품이나 본인 물품에 대여 신청 | 400 `NOT_RENTABLE` |
| 종료일이 시작일보다 빠르거나 `maxRentalDays` 초과 (시작일과 종료일 모두 포함해 계산) | 400 `INVALID_PERIOD` |
| 물품 소유자가 아닌 사람이 승인·거절 | 403 `FORBIDDEN` |
| 이미 처리된 신청을 다시 승인·거절 | 409 `ALREADY_PROCESSED` |
| 남은 수량이 없는데 신청 또는 승인 | 409 `OUT_OF_STOCK` |

- 대여 가능 수량 = 전체 수량 − 예약 확정(`APPROVED`) 수량. **신청만으로는 줄지 않습니다.**
- 6시간 범위에서는 날짜가 달라도 예약 확정 1건이 수량 1개를 차지합니다. 날짜별 재고와 반납 처리는 확장 기능입니다.
