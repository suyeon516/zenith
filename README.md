# CampusLoop

구매하기 전에, CampusLoop에서 먼저 찾아보세요.

| 폴더 | 내용 | 누가 쓰나 |
| --- | --- | --- |
| `docs/ai-api.md` | AI 서버 API 규격 (물품·대여 API 는 백엔드를 켜고 http://localhost:8080/swagger-ui.html 에서 확인) | 모두 |
| `ai-server/` | 사진 → 물품명·카테고리·설명·검색어 추출, 자연어 검색 조건 추출 | 담당자 3 |
| `backend/` | 물품·대여 API 서버 (Spring Boot). 자세한 내용은 `backend/README.md` | 담당자 2 |
| `frontend/` | React 화면. 지금은 물품 등록(`ItemForm.tsx`)과 검색(`ItemSearch.tsx`)이 있음 | 담당자 1 |
| `frontend/src/ai/` | 위 화면에 붙어 있는 AI 자동 입력, 문장·사진 검색창 컴포넌트 | 담당자 1, 3 |
| `integration/seed.json` | 연습용 백엔드에 들어 있는 계정 4개와 물품 10개 | 담당자 3 |
| `integration/mock_backend.py` | 실제 백엔드를 켤 수 없을 때 쓰는 연습용 백엔드 | 담당자 1, 3 |
| `integration/e2e_test.py` | 시연 시나리오 8단계와 반납까지 자동 점검 | 담당자 3 |

## 처음 한 번만

저장소를 내려받은 폴더(이 README 가 있는 곳)에서 PowerShell 로 실행합니다. Python 3.12, Node.js, JDK 17 이상이 필요합니다.

```powershell
python -m venv .venv
.venv\Scripts\python -m pip install -r requirements.txt
Copy-Item ai-server\.env.example ai-server\.env
npm --prefix frontend install
```

## 실행

터미널을 세 개 열고 같은 폴더에서 하나씩 실행합니다.

```powershell
.venv\Scripts\python -m uvicorn app.main:app --app-dir ai-server --port 8001
```

```powershell
backend\gradlew.bat -p backend bootRun
```

```powershell
npm --prefix frontend run dev
```

두 번째가 백엔드입니다. 처음 켤 때는 필요한 파일을 내려받느라 몇 분 걸리고, `Started CampusLoopApplication` 이 나오면 준비된 것입니다. 끄면 데이터가 시연용 초기 상태로 돌아갑니다.

브라우저에서 http://localhost:5173 을 엽니다. AI 서버는 http://localhost:8001/docs 에서 직접 시험할 수 있습니다.

백엔드를 켤 수 없을 때는 두 번째 명령 대신 연습용 백엔드를 켭니다. 같은 8080 포트를 쓰므로 둘 중 하나만 켜세요.

```powershell
.venv\Scripts\python -m uvicorn mock_backend:app --app-dir integration --port 8080
```

## 실제 AI 켜기

처음에는 `mock` 모드라 **사진을 보지 않고 항상 "공학용 계산기"라고 답합니다.**

1. https://aistudio.google.com/apikey 에 구글 계정으로 로그인해 API 키를 만듭니다. **결제 수단은 연결하지 마세요.** 연결하면 무료 등급이 아니라 유료 등급이 됩니다.
2. `ai-server/.env` 를 열어 `AI_MODE=live` 로 바꾸고 `GEMINI_API_KEY=` 뒤에 키를 붙여 넣습니다.
3. AI 서버를 껐다 켭니다. http://localhost:8001/ai/health 에 `"mode":"live"` 가 보이면 됩니다. 새 키는 켜지는 데 1분쯤 걸릴 수 있습니다.

키는 `.env` 에만 두세요. 프론트엔드 코드, 단톡방, git 에 올리면 다른 사람이 무료 횟수를 다 써 버릴 수 있습니다.

### 무료 등급에서 알아둘 것

- **사용 한도가 있습니다.** 구글은 숫자를 문서에 적지 않으므로 https://aistudio.google.com/rate-limit 에서 내 한도를 확인하세요. 2026년 10월의 한 블로그 기록으로는 기본 모델 `gemini-3.5-flash-lite` 가 하루 500회, `gemini-3.8-flash` 는 하루 20회였습니다.
- 하루 한도는 태평양 시간 자정(한국 시간 오후 5시, 서머타임에는 오후 4시)에 초기화됩니다.
- **보낸 사진이 구글 제품 개선에 쓰일 수 있습니다.** 얼굴, 학생증, 연락처가 보이는 사진은 올리지 마세요. 실제 서비스로 운영한다면 이용자에게 알려야 합니다.

## 팀원에게 전달할 것

**담당자 1 (프론트엔드)** — AI 컴포넌트는 `frontend/src/ai/` 에 있고 등록·검색 화면에 이미 붙어 있습니다. 화면을 새로 만들 때는 이렇게 씁니다.

```tsx
<AiImageAutofill onFile={setFile} onResult={(ai) => { /* ai.name, ai.category, ai.description 으로 양식 채우기 */ }} />
```

검색 화면에는 문장과 사진으로 찾는 검색창을 씁니다.

```tsx
<AiSearchBox onStart={clearResults} onSearch={(request) => { /* request.queries 를 앞에서부터 GET /api/items 뒤에 붙여 검색 */ }} />
```

결과가 없을 때 다음 검색으로 넘어가는 방법은 `ItemSearch.tsx` 의 `search` 를 참고하세요.
사용자가 고친 칸을 AI 가 덮어쓰지 않게 하는 방법은 `ItemForm.tsx` 의 `applyAi` 를 참고하세요.
서버 주소는 환경 변수 `VITE_AI_URL`, `VITE_API_URL` 로 바꿀 수 있습니다.

아직 로그인 화면이 없어서 첫 번째 학생 데모 계정으로 자동 로그인합니다. (`backend.ts` 의 `demoLogin`) 로그인 화면을 만들면 그 부분을 지우고 로그인 토큰을 쓰세요.

**담당자 2 (백엔드)** — AI 서버 주소는 `http://localhost:8001`, 응답 형식은 `docs/ai-api.md` 에 있습니다.
백엔드를 고친 뒤에는 아래 `e2e_test.py` 를 돌려 화면과 AI 가 쓰는 기능이 그대로인지 확인하세요.

## 테스트

AI 서버만 (API 키가 필요 없고 무료 횟수도 쓰지 않음):

```powershell
.venv\Scripts\python -m pytest ai-server -q
```

백엔드만:

```powershell
backend\gradlew.bat -p backend test
```

윈도우 사용자 폴더 이름이 한글이면 `GradleWorkerMain` 을 찾지 못한다는 오류로 테스트가 시작되지 않습니다. 서버 실행에는 문제가 없습니다.
테스트를 돌리려면 같은 창에서 아래를 먼저 실행해 영문 폴더를 쓰게 합니다.

```powershell
New-Item -ItemType Directory -Force C:\gradle-home\tmp | Out-Null
$env:GRADLE_USER_HOME = "C:\gradle-home"; $env:TEMP = "C:\gradle-home\tmp"; $env:TMP = "C:\gradle-home\tmp"
```

시연 시나리오 전체 (서버 세 개가 켜져 있어야 함):

```powershell
.venv\Scripts\python integration\e2e_test.py --image 내사진.jpg
```

AI 가 `mock` 모드면 일부러 실패합니다. 연결만 먼저 확인하려면 `--allow-mock` 을 붙입니다.
테스트가 만든 물품은 검색에서 숨겨지지만 대여 기록은 남습니다. 시연 전에는 백엔드를 껐다 켜서 초기화하세요.

## 6시간 중 담당자 3 일정

| 시간 | 할 일 |
| --- | --- |
| 0:00~0:30 | 백엔드 명세의 확인 항목 합의, 담당자 1 에게 `src/ai/` 전달 |
| 0:30~1:30 | API 키 연결, 시연할 실제 물품 5개를 찍어 결과 확인, 필요하면 `ai_service.py` 의 프롬프트 수정 |
| 1:30~4:00 | 백엔드 기능이 나올 때마다 `e2e_test.py` 로 점검, 등록 화면 연결 지원 |
| 4:00~5:00 | 문장·사진 검색창을 실제 검색 화면에 연결 (앞 단계가 끝났을 때만) |
| 5:00~6:00 | 새 기능 중단, 데이터 초기화, 시연 순서대로 3회 반복 |

시연에는 배경이 단순하고 물품이 하나만 나온 사진을 쓰고, 인터넷이 끊길 때를 대비해 성공한 화면을 녹화해 두세요.
