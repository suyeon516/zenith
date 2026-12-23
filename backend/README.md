# CampusLoop 백엔드

학교 공식 물품과 학생 개인 물품을 함께 검색하고 대여하는 API 서버입니다.
Spring Boot 3.5 · Java 17 이상 · H2(기본) 또는 PostgreSQL

## 1. 실행

JDK 17 또는 21만 있으면 됩니다. DB는 설치하지 않아도 됩니다.

```bash
./gradlew test       # 먼저 한 번: 전체 기능 테스트
./gradlew bootRun    # 서버 실행 (Windows는 gradlew.bat bootRun)
```

| 주소 | 용도 |
| --- | --- |
| http://localhost:8080/swagger-ui.html | API 문서 겸 호출 화면 |
| http://localhost:8080/api/items | 동작 확인용 물품 목록 |
| http://localhost:8080/h2-console | DB 확인 (JDBC URL `jdbc:h2:mem:campusloop`, 사용자 `sa`, 비밀번호 없음) |

기본 설정은 메모리 DB라서 **서버를 재시작하면 데이터가 시연용 초기 상태로 돌아갑니다.**

### 데모 계정

`POST /api/auth/demo-login`에 `{"userId": 1}`을 보내면 로그인됩니다.

| userId | 이름 | 역할 |
| --- | --- | --- |
| 1 | 민준 | 학생 |
| 2 | 서연 | 학생 |
| 3 | 지호 | 학생 |
| 4 | 총학생회 | 기관 담당자 |
| 5 | 컴퓨터공학과 | 기관 담당자 |

> 비밀번호가 없는 시연용 로그인입니다. 누구나 기관 담당자로도 들어갈 수 있으므로, 실제 서비스로 공개할 때는 `application.yml`의 `app.seed`를 `false`로 바꿔 데모 계정을 만들지 않아야 합니다.

### 학교 포털 로그인

`POST /api/auth/portal-login`에 세종대학교 포털의 학번과 비밀번호를 보내면 로그인됩니다. 응답은 데모 로그인과 같습니다.

```json
{ "studentNo": "학번", "password": "포털 비밀번호" }
```

| 상태 | code | 의미 |
| --- | --- | --- |
| 200 | | 로그인 성공. 처음이면 학생 계정이 만들어지고 닉네임은 `학생1234`처럼 정해집니다 |
| 400 | `INVALID_REQUEST` | 학번이나 비밀번호를 입력하지 않음 |
| 401 | `LOGIN_FAILED` | 학번 또는 비밀번호가 틀림 |
| 502 | `PORTAL_ERROR` | 학교 서버가 응답하지 않거나 응답 형식이 바뀜 |

- 서버가 학생 대신 포털에 로그인해 보고 학번만 확인합니다. ([참고한 저장소](https://github.com/chemistryx/sjpt-rest-client-poc), 코드는 `PortalClient`)
- **비밀번호는 저장하지 않고 로그에도 남기지 않습니다.** 프론트엔드도 `localStorage` 등에 저장하지 말고 요청에만 쓰세요.
- 다른 사람이 쓰는 주소로 배포한다면 반드시 HTTPS를 쓰세요. HTTP에서는 비밀번호가 그대로 노출됩니다.
- 학교가 공식으로 제공하는 API가 아니라서 포털이 바뀌면 동작하지 않을 수 있습니다. 실제 서비스로 공개하기 전에 학교의 허가를 받아야 합니다.
- 기관 담당자는 포털로 구분할 수 없어 데모 계정을 씁니다. 교직원이 포털로 로그인해도 학생 계정이 됩니다.

### PostgreSQL로 바꾸기

데이터를 유지하고 싶을 때만 사용합니다.

```bash
docker compose up -d
./gradlew bootRun --args='--spring.profiles.active=postgres'
```

다른 DB를 쓰려면 환경변수 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`를 지정합니다.

## 2. 폴더 구조

```
src/main/java/com/campusloop
├── auth     포털 로그인, 데모 로그인, 토큰 확인 (@Login)
├── user     사용자와 역할
├── item     물품 등록·수정·삭제, 통합 검색
├── rental   대여 신청·승인·거절·반납, 수량 계산
├── image    사진 업로드
└── common   오류 응답, CORS, 코드 목록, 시연 데이터
```

요청은 `Controller → Service → Repository → DB` 순서로 흐릅니다.
Controller는 주소와 입력 형식, Service는 업무 규칙, Repository는 DB 조회를 맡습니다.

처음 읽는다면 `ItemController` → `ItemService` → `RentalService` 순서를 추천합니다.

## 3. DB 구조

테이블은 서버가 켜질 때 엔티티 클래스를 보고 자동으로 만들어집니다.

```mermaid
erDiagram
    users ||--o{ items : "등록한다"
    users ||--o{ rentals : "신청한다"
    items ||--o{ rentals : "신청받는다"
    users {
        bigint id PK
        varchar email UK "데모 계정만"
        varchar student_no UK "포털 로그인 학생만"
        varchar nickname "기관이면 기관 이름"
        varchar role "STUDENT, INSTITUTION"
    }
    items {
        bigint id PK
        bigint owner_id FK
        varchar source_type "SCHOOL, STUDENT"
        varchar name
        varchar description
        varchar category
        varchar trade_type "SALE, FREE, FREE_RENT, PAID_RENT"
        int price "판매가 또는 1일 대여료"
        int total_quantity
        date available_from
        date available_to
        varchar image_url
        varchar location
        varchar status "AVAILABLE, PAUSED, CLOSED"
        boolean deleted
        timestamp created_at
    }
    rentals {
        bigint id PK
        bigint item_id FK
        bigint borrower_id FK
        int quantity
        date start_date
        date end_date
        bigint total_price
        varchar message
        varchar status
        timestamp created_at
    }
```

## 4. 핵심 규칙

- **대여 가능 수량 = 전체 − 대여 중 − 예약 확정.** 따로 저장하지 않고 대여 기록에서 매번 계산합니다. (`StockReader`)
- 신청만으로는 수량이 줄지 않고, 승인할 때 줄어듭니다.
- 승인할 때 물품 행을 잠가서, 동시에 승인해도 재고보다 많이 나가지 않습니다. (`ItemRepository.findByIdForUpdate`)
- 대여료 = 1일 대여료 × 일수(시작일·종료일 포함) × 수량
- 상태 흐름은 `RentalStatus`에 그림으로 정리해 두었습니다.

## 5. 문서와 다르게 정한 것

기획안(PDF)의 6시간 MVP 범위를 기준으로, 요구사항 명세서(Word)의 일부를 줄였습니다.

| 항목 | 이번 버전 | 이유 |
| --- | --- | --- |
| 테이블 | 3개 (명세서는 13개) | 기획안 8장 기준 |
| 로그인 | 학생은 포털 로그인 또는 데모 계정, 기관 담당자는 데모 계정 | 포털로는 기관 담당자인지 알 수 없음 |
| 판매·나눔 물품 | 등록·검색·거래 완료 처리만 가능, 구매 신청은 없음 | 기획안의 필수 기능은 대여 신청뿐 |
| 예약 기간 | 날짜와 상관없이 수량만 확인. 예약된 물품은 반납 전까지 다른 날짜로도 빌릴 수 없음 | 기획안이 복잡한 동시 대여 관리를 제외 |
| 대여료 단위 | 1일로 고정 | 계산과 화면을 단순하게 유지 |
| 반납 요청, 알림, 후기, 신고, 채팅, 결제 | 없음 | MVP 범위 밖 |

## 6. 문제 해결

| 증상 | 해결 |
| --- | --- |
| `Port 8080 was already in use` | 다른 서버를 끄거나 `application.yml`의 `server.port`를 바꾼다 |
| 브라우저에 CORS 오류 | `application.yml`의 `app.cors-origins`에 프론트 주소를 추가한다 |
| 갑자기 401 오류 | 서버를 재시작하면 토큰이 사라진다. 다시 로그인한다 |
| 포털 로그인이 계속 502 오류 | 브라우저에서 https://portal.sejong.ac.kr 이 열리는지 확인한다. 열리는데도 안 되면 포털이 바뀐 것이므로 데모 로그인을 쓴다 |
| PostgreSQL에서 포털 로그인만 500 오류 | 예전에 만든 DB라서 `email`이 필수로 남아 있다. `docker compose down -v`로 지우고 다시 만든다 (데이터도 지워진다) |
| `Unsupported class file major version` | JDK 버전이 너무 높다. JDK 17 또는 21을 사용한다 |
| PostgreSQL에서 코드 값을 추가한 뒤 `check constraint` 오류 | `docker compose down -v`로 DB를 지우고 다시 만든다 (데이터도 지워진다) |

Spring Boot 3.5는 무료 지원이 2026년 6월에 끝났습니다. 해커톤 뒤에도 계속 운영한다면 4.x로 올리세요.
