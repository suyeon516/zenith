import { useEffect, useState } from "react";
import { AiSearchBox, type SearchRequest } from "./ai/AiSearchBox";
import { CATEGORIES, type Category } from "./ai/aiClient";
import { call, errorText, type Item } from "./backend";
import { Chip, ItemCard, Segments, TopBar } from "./ui";

const SOURCES = [
  ["ALL", "전체"],
  ["SCHOOL", "학교"],
  ["STUDENT", "학생"],
] as const;
type Source = (typeof SOURCES)[number][0];

const EVERYTHING: SearchRequest = { queries: [""] };

/** 홈. 문장이나 사진으로 학교와 학생 물품을 함께 찾습니다. */
export function ItemSearch({ active }: { active: boolean }) {
  /** null 이면 AI 가 검색 조건을 찾는 중입니다. */
  const [request, setRequest] = useState<SearchRequest | null>(EVERYTHING);
  const [source, setSource] = useState<Source>("ALL");
  const [category, setCategory] = useState<Category | null>(null);
  const [items, setItems] = useState<Item[] | null>(null);
  const [notice, setNotice] = useState("");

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
  }

  return (
    <div className="screen" hidden={!active}>
      <TopBar title="Loop" />
      <div className="filters">
        <div
          className="search-box"
          onChange={(e) => {
            // 검색어를 모두 지우면 전체 목록으로 돌아갑니다.
            const input = e.target as unknown as HTMLInputElement;
            if (input.type === "search" && input.value === "") setRequest(EVERYTHING);
          }}
        >
          <AiSearchBox onStart={start} onSearch={setRequest} />
        </div>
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
      </div>
      <div className="scroll">
        {notice && <p className="empty">{notice}</p>}
        {items?.length === 0 && !notice && <p className="empty">찾는 물품이 아직 없습니다. 다른 말로 찾아보세요.</p>}
        {items?.map((item) => <ItemCard key={item.id} item={item} />)}
      </div>
    </div>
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
