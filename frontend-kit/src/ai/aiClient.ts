/** AI 서버 호출 모음. 규격은 docs/ai-api.md 와 같습니다. */

export const AI_URL: string = import.meta.env.VITE_AI_URL ?? "http://localhost:8001";

export const CATEGORIES = {
  ELECTRONICS: "전자기기",
  BOOK: "도서·교재",
  STATIONERY: "문구·학용품",
  LIVING: "생활용품",
  CLOTHING: "의류·잡화",
  SPORTS: "스포츠·레저",
  EVENT: "행사용품",
  ETC: "기타",
} as const;
export type Category = keyof typeof CATEGORIES;

export const TRADE_TYPES = {
  SALE: "중고 판매",
  FREE: "무료 나눔",
  FREE_RENT: "무료 대여",
  PAID_RENT: "유료 대여",
} as const;
export type TradeType = keyof typeof TRADE_TYPES;

/** name, category, description 은 POST /api/items 의 필드 이름과 같습니다. */
export interface ImageAnalysis {
  /** false 면 name, description, keyword 는 빈 문자열, category 는 ETC 입니다. */
  recognized: boolean;
  name: string;
  category: Category;
  description: string;
  /** 사진으로 검색할 때 쓰는 짧은 검색어. 예: 텀블러 */
  keyword: string;
  brand: string | null;
  modelName: string | null;
  mode: "live" | "mock";
}

export interface SearchConditions {
  keyword: string | null;
  category: Category | null;
  tradeType: TradeType | null;
  sourceType: "SCHOOL" | "STUDENT" | null;
  maxPrice: number | null;
  rentableOnly: boolean;
  sort: "PRICE_ASC" | "PRICE_DESC" | null;
  /** 백엔드 검색 조건에는 없습니다. 대여 신청 화면의 기간을 미리 채울 때 쓰세요. */
  rentalDays: number | null;
  mode: "live" | "mock";
}

async function request<T>(path: string, init: RequestInit): Promise<T> {
  let res: Response;
  try {
    res = await fetch(AI_URL + path, init);
  } catch (e) {
    if (e instanceof DOMException && e.name === "AbortError") throw e;
    throw new Error("AI 서버에 연결할 수 없습니다. 직접 입력해 주세요.");
  }
  const body = await res.json().catch(() => null);
  if (!res.ok) throw new Error(body?.message ?? "AI 분석에 실패했습니다. 직접 입력해 주세요.");
  return body as T;
}

export function analyzeImage(file: File, signal?: AbortSignal): Promise<ImageAnalysis> {
  const form = new FormData();
  form.append("file", file);
  return request("/ai/analyze-image", { method: "POST", body: form, signal });
}

export function parseSearch(query: string, signal?: AbortSignal): Promise<SearchConditions> {
  return request("/ai/parse-search", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ query }),
    signal,
  });
}

/** 자연어 검색 결과를 GET /api/items 뒤에 붙일 쿼리 문자열로 바꿉니다. */
export function toItemQuery(c: SearchConditions): string {
  const q = new URLSearchParams();
  if (c.keyword) q.set("keyword", c.keyword);
  if (c.category) q.set("category", c.category);
  if (c.tradeType) q.set("tradeType", c.tradeType);
  if (c.sourceType) q.set("sourceType", c.sourceType);
  if (c.maxPrice !== null) q.set("maxPrice", String(c.maxPrice));
  if (c.rentableOnly) q.set("rentableOnly", "true");
  if (c.sort) q.set("sort", c.sort);
  return q.toString();
}

/** 사진 분석 결과를 검색 쿼리로 바꿉니다. 이름으로 먼저 찾고, 없으면 같은 카테고리로 찾습니다. */
export function toPhotoQueries(a: ImageAnalysis): string[] {
  const queries = [new URLSearchParams({ keyword: a.keyword }).toString()];
  if (a.category !== "ETC") queries.push(new URLSearchParams({ category: a.category }).toString());
  return queries;
}
