import { useEffect, useRef, useState } from "react";
import { AiSearchBox, type SearchRequest } from "./ai/AiSearchBox";
import { TRADE_TYPES, type TradeType } from "./ai/aiClient";
import { API_URL, call } from "./backend";

interface Item {
  id: number;
  name: string;
  sourceType: "SCHOOL" | "STUDENT";
  owner: { nickname: string };
  tradeType: TradeType;
  price: number;
  imageUrl: string | null;
  availableQuantity: number;
  rentable: boolean;
}

/** 물품 검색 화면 예시. 문장이나 사진으로 학교와 학생 물품을 함께 찾습니다. */
export function ItemSearch() {
  const [items, setItems] = useState<Item[] | null>(null);
  const [notice, setNotice] = useState("");
  const latest = useRef(0);

  function clear() {
    latest.current++;
    setItems(null);
    setNotice("");
  }

  async function search({ queries, widenedMessage }: SearchRequest) {
    const id = ++latest.current; // 늦게 도착한 이전 검색 결과가 화면을 덮지 않게 합니다.
    try {
      let found: Item[] = [];
      let used = 0;
      for (const [i, query] of queries.entries()) {
        found = await call<Item[]>(`/api/items?${query}`);
        used = i;
        if (found.length > 0) break;
      }
      if (id !== latest.current) return;
      setItems(found);
      setNotice(used > 0 && found.length > 0 ? (widenedMessage ?? "") : "");
    } catch (e) {
      if (id !== latest.current) return;
      setItems([]);
      setNotice(e instanceof Error ? e.message : "검색하지 못했습니다.");
    }
  }

  useEffect(() => {
    void search({ queries: [""] }); // 처음에는 전체 물품을 보여 줍니다.
  }, []);

  return (
    <section className="item-search">
      <h1>물품 찾기</h1>
      <AiSearchBox onStart={clear} onSearch={search} />
      {notice && <p>{notice}</p>}
      {items?.length === 0 && !notice && <p>찾는 물품이 아직 없습니다. 다른 말로 찾아보세요.</p>}
      <ul>
        {items?.map((item) => (
          <li key={item.id}>
            {item.imageUrl ? <img src={API_URL + item.imageUrl} alt="" /> : <span className="item-search__blank" />}
            <div>
              <strong>{item.name}</strong>
              <span>
                {item.sourceType === "SCHOOL" ? "학교 물품" : "학생 물품"} · {item.owner.nickname}
              </span>
              <span>{priceText(item)}</span>
            </div>
          </li>
        ))}
      </ul>
    </section>
  );
}

function priceText(item: Item): string {
  const price = item.price > 0 ? ` ${item.price.toLocaleString()}원${item.tradeType === "PAID_RENT" ? "/일" : ""}` : "";
  const isRent = item.tradeType === "FREE_RENT" || item.tradeType === "PAID_RENT";
  const stock = !isRent ? "" : item.rentable ? ` · ${item.availableQuantity}개 대여 가능` : " · 지금은 대여 불가";
  return TRADE_TYPES[item.tradeType] + price + stock;
}
