# AI 서버 API

물품과 대여 API 는 백엔드 담당자의 「CampusLoop API 명세」와 http://localhost:8080/swagger-ui.html 이 기준입니다.
이 문서는 AI 서버만 다룹니다. 백엔드 명세의 "AI 이미지 인식 연결 (제안)"을 그대로 따랐습니다.

- 주소는 `http://localhost:8001` 이고 로그인은 필요 없습니다.
- 프론트엔드가 직접 호출합니다. 백엔드와 AI 서버는 서로 호출하지 않습니다.
- `http://localhost:5173`, `http://localhost:3000` 의 요청만 허용합니다. 다른 주소는 `ai-server/.env` 의 `ALLOWED_ORIGINS` 에 추가합니다.
- 오류는 백엔드와 같은 `{ "code": "...", "message": "화면에 보여줄 문장" }` 모양입니다.

## POST /ai/analyze-image

`multipart/form-data`, 필드 이름 `file`. JPG, PNG, WEBP 를 10MB 까지 받습니다.
백엔드의 `POST /api/images` 와 형식이 같아서 같은 파일을 양쪽에 보내면 됩니다.

```json
{
  "recognized": true,
  "name": "카시오 공학용 계산기",
  "category": "ELECTRONICS",
  "description": "숫자판과 함수 버튼이 있는 공학용 계산기입니다.",
  "keyword": "계산기",
  "brand": "CASIO",
  "modelName": null,
  "mode": "live"
}
```

- `name`, `category`, `description` 은 `POST /api/items` 의 필드 이름과 같아 변환 없이 양식에 채울 수 있습니다.
- `category` 는 항상 백엔드의 카테고리 코드 8개 중 하나이고, 판단하기 어려우면 `ETC` 입니다.
- `recognized` 가 `false` 면 `name`, `description`, `keyword` 는 빈 문자열, `category` 는 `ETC` 입니다. 사용자가 직접 입력하게 합니다.
- `mode` 가 `mock` 이면 사진을 보지 않은 연습용 응답입니다. 화면에 표시해야 합니다.

| 상태 | code | 의미 |
| --- | --- | --- |
| 400 | `UNSUPPORTED_IMAGE`, `EMPTY_IMAGE`, `INVALID_REQUEST` | 파일 문제 |
| 413 | `IMAGE_TOO_LARGE` | 10MB 초과 |
| 502, 504 | `AI_FAILED`, `AI_TIMEOUT` | 분석 실패. 직접 입력으로 진행 |
| 503 | `AI_NOT_CONFIGURED`, `AI_BUSY` | API 키 문제, 무료 사용 한도 초과 |

### 사진으로 검색하기

같은 API 를 검색에도 씁니다. 응답의 `keyword` 는 색상과 브랜드를 뺀 짧은 검색어입니다.

1. `GET /api/items?keyword=계산기` 로 찾습니다.
2. 결과가 없으면 `GET /api/items?category=ELECTRONICS` 로 같은 종류를 보여 줍니다. (`ETC` 면 생략)

`name` 은 "초록색 텀블러"처럼 길어서 검색어로 쓰면 다른 이름으로 등록된 물품을 놓칩니다.
생김새를 비교하는 것이 아니라 사진 속 물품이 무엇인지 알아내 이름으로 찾는 방식입니다.
React 에서는 `AiSearchBox` 컴포넌트가 이 과정을 처리합니다. 검색에 쓴 사진은 백엔드에 저장하지 않습니다.

## POST /ai/parse-search

요청 `{ "query": "하루 정도 빌릴 수 있는 노트북 찾아줘" }`

```json
{
  "keyword": "노트북", "category": null, "tradeType": null, "sourceType": null,
  "maxPrice": null, "rentableOnly": true, "sort": null, "rentalDays": 1, "mode": "live"
}
```

- `rentalDays` 와 `mode` 를 뺀 나머지는 `GET /api/items` 의 검색 조건과 이름이 같습니다. `null` 과 `false` 는 빼고 붙입니다.
  React 에서는 `aiClient.ts` 의 `toItemQuery` 가 이 변환을 해 줍니다.
- 백엔드에는 대여 일수로 찾는 조건이 없습니다. `rentalDays` 는 대여 신청 화면의 기간을 미리 채울 때 씁니다.
