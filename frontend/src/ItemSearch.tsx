import { useEffect, useState } from "react";
import { AiSearchBox, type SearchRequest } from "./ai/AiSearchBox";
import { CATEGORIES, type Category } from "./ai/aiClient";
import { call, errorText, type Item, type User } from "./backend";
import { Icon } from "./icons";
import { Chip, go, ItemCard, Segments, TopBar } from "./ui";

const SOURCES = [
  ["ALL", "전체"],
  ["SCHOOL", "학교"],
  ["STUDENT", "학생"],
] as const;
type Source = (typeof SOURCES)[number][0];

const EVERYTHING: SearchRequest = { queries: [""] };

/**
 * 홈과 대여하기. 홈에서 검색하면 같은 검색창을 그대로 둔 채 대여하기로 바뀌어 결과를 보여 줍니다.
 * view 가 null 이면 다른 화면을 보는 중이라 숨깁니다.
 */
export function ItemSearch({ me, view }: { me: User; view: "home" | "list" | null }) {
  const home = view === "home";
  const active = view === "list";
  /** 홈에 돌아올 때마다 바꿔서 검색창을 비웁니다. */
  const [visit, setVisit] = useState(0);
  /** null 이면 AI 가 검색 조건을 찾는 중입니다. */
  const [request, setRequest] = useState<SearchRequest | null>(EVERYTHING);
  const [source, setSource] = useState<Source>("ALL");
  const [category, setCategory] = useState<Category | null>(null);
  const [items, setItems] = useState<Item[] | null>(null);
  const [notice, setNotice] = useState("");

  // 홈에서는 항상 새로 시작합니다. 이전 검색어와 조건이 '대여하기'에 남지 않게 합니다.
  useEffect(() => {
    if (!home) return;
    setVisit((n) => n + 1);
    setRequest(EVERYTHING);
    setItems(null);
    setNotice("");
    setSource("ALL");
    setCategory(null);
  }, [home]);

  // 다른 화면에서 돌아왔을 때도 다시 불러와 수량을 최신으로 맞춥니다.
  useEffect(() => {
    if (!active || !request) return;
    let stale = false; // 늦게 도착한 이전 검색 결과가 화면을 덮지 않게 합니다.
    search(request, source, category).then(
      (result) => {
        if (stale) return;
        setItems(result.items);
        setNotice(result.notice);
      },
      (e) => {
        if (stale) return;
        setItems([]);
        setNotice(errorText(e));
      },
    );
    return () => {
      stale = true;
    };
  }, [active, request, source, category]);

  /** 새 검색은 전체에서 시작하고, 결과가 나온 뒤 탭과 카테고리로 좁힙니다. */
  function start() {
    setRequest(null);
    setItems(null);
    setNotice("");
    setSource("ALL");
    setCategory(null);
    go("/rent");
  }

  return (
    <div className="screen" hidden={!view}>
      <TopBar title={home ? "Loop" : "대여하기"} back={home ? undefined : "/"} />
      {home && (
        <h2 className="greeting">
          {me.nickname}님,
          <br />
          어떤 물품을 찾으세요?
        </h2>
      )}
      <div className={home ? "filters is-home" : "filters"}>
        <div
          className="search-box"
          onChange={(e) => {
            // 검색어를 모두 지우면 전체 목록으로 돌아갑니다.
            const input = e.target as unknown as HTMLInputElement;
            if (input.type === "search" && input.value === "") setRequest(EVERYTHING);
          }}
        >
          <AiSearchBox key={visit} onStart={start} onSearch={setRequest} />
        </div>
        {!home && (
          <>
            <Segments options={SOURCES} value={source} onChange={setSource} />
            <div className="chips chips--scroll">
              <Chip on={category === null} onClick={() => setCategory(null)}>
                전체
              </Chip>
              {(Object.keys(CATEGORIES) as Category[]).map((code) => (
                <Chip key={code} on={category === code} onClick={() => setCategory(code)}>
                  {CATEGORIES[code]}
                </Chip>
              ))}
            </div>
          </>
        )}
      </div>
      {home ? (
        <Choices />
      ) : (
        <div className="scroll">
          {notice && <p className="empty">{notice}</p>}
          {items?.length === 0 && !notice && <p className="empty">찾는 물품이 아직 없습니다. 다른 말로 찾아보세요.</p>}
          {items?.map((item) => <ItemCard key={item.id} item={item} />)}
        </div>
      )}
    </div>
  );
}

function Choices() {
  return (
    <nav className="scroll choices">
      <a className="choice is-main" href="#/rent">
        <Icon name="search" size={32} />
        <div>
          <h2>대여하기</h2>
          <p>학교와 학생 물품을 한 곳에서 둘러보기</p>
        </div>
      </a>
      <a className="choice" href="#/register">
        <Icon name="plus" size={32} />
        <div>
          <h2>등록 하기</h2>
          <p>안쓰는 물품을 빌려주거나 나누기</p>
        </div>
      </a>
    </nav>
  );
}

async function search({ queries, widenedMessage }: SearchRequest, source: Source, category: Category | null) {
  // 카테고리를 직접 골랐으면 '같은 종류로 넓혀 찾기'는 하지 않습니다.
  const tries = category ? queries.slice(0, 1) : queries;
  for (const [i, query] of tries.entries()) {
    const params = new URLSearchParams(query);
    if (source !== "ALL") params.set("sourceType", source);
    if (category) params.set("category", category);
    const items = await call<Item[]>(`/api/items?${params}`);
    if (items.length > 0) return { items, notice: i > 0 ? (widenedMessage ?? "") : "" };
  }
  return { items: [], notice: "" };
}
