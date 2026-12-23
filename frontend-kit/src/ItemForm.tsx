import { useState, type FormEvent } from "react";
import { AiImageAutofill } from "./ai/AiImageAutofill";
import { CATEGORIES, TRADE_TYPES, type Category, type ImageAnalysis, type TradeType } from "./ai/aiClient";

const API_URL: string = import.meta.env.VITE_API_URL ?? "http://localhost:8080";
const DEMO_USER_ID = "1"; // 로그인 화면이 생기면 로그인한 사용자의 id 로 바꾸세요.

const EMPTY = {
  name: "",
  category: "" as Category | "",
  description: "",
  tradeType: "FREE_RENT" as TradeType,
  price: "",
  maxRentalDays: "7",
};
type Form = typeof EMPTY;

async function post<T>(path: string, body: FormData | object): Promise<T> {
  const isFile = body instanceof FormData;
  const res = await fetch(API_URL + path, {
    method: "POST",
    headers: { "X-User-Id": DEMO_USER_ID, ...(isFile ? {} : { "Content-Type": "application/json" }) },
    body: isFile ? body : JSON.stringify(body),
  }).catch(() => {
    throw new Error("백엔드 서버에 연결할 수 없습니다.");
  });
  const data = await res.json().catch(() => null);
  if (!res.ok) throw new Error(data?.message ?? "등록하지 못했습니다.");
  return data as T;
}

/** 물품 등록 화면 예시. AI 연결 방법을 보여주며, 실제 화면에 맞게 고쳐 쓰면 됩니다. */
export function ItemForm() {
  const [form, setForm] = useState<Form>(EMPTY);
  const [edited, setEdited] = useState<Set<keyof Form>>(new Set());
  const [file, setFile] = useState<File | null>(null);
  const [saving, setSaving] = useState(false);
  const [notice, setNotice] = useState("");
  const [formKey, setFormKey] = useState(0);

  const isRent = form.tradeType === "FREE_RENT" || form.tradeType === "PAID_RENT";
  const isPaid = form.tradeType === "SALE" || form.tradeType === "PAID_RENT";

  function change<K extends keyof Form>(key: K, value: Form[K]) {
    setForm((f) => ({ ...f, [key]: value }));
    setEdited((s) => new Set(s).add(key));
  }

  function pickFile(picked: File) {
    setFile(picked);
    applyAi({ itemName: null, category: null, description: null }); // 이전 사진의 AI 값을 지웁니다.
  }

  /** 사용자가 직접 고친 칸은 그대로 두고, 나머지만 AI 결과로 채웁니다. */
  function applyAi(ai: Pick<ImageAnalysis, "itemName" | "category" | "description">) {
    setForm((f) => ({
      ...f,
      name: edited.has("name") ? f.name : (ai.itemName ?? ""),
      category: edited.has("category") ? f.category : (ai.category ?? ""),
      description: edited.has("description") ? f.description : (ai.description ?? ""),
    }));
  }

  async function submit(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setNotice("");
    try {
      let imageUrl: string | null = null;
      if (file) {
        const body = new FormData();
        body.append("image", file);
        imageUrl = (await post<{ imageUrl: string }>("/api/images", body)).imageUrl;
      }
      const item = await post<{ name: string }>("/api/items", {
        name: form.name.trim(),
        description: form.description.trim(),
        category: form.category,
        tradeType: form.tradeType,
        price: isPaid ? Number(form.price) : 0,
        maxRentalDays: isRent ? Number(form.maxRentalDays) : null,
        totalQuantity: 1,
        imageUrl,
      });
      setNotice(`'${item.name}' 등록을 마쳤습니다.`);
      setForm(EMPTY);
      setEdited(new Set());
      setFile(null);
      setFormKey((k) => k + 1); // 사진 칸도 처음 상태로 되돌립니다.
    } catch (err) {
      setNotice(err instanceof Error ? err.message : "등록하지 못했습니다.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <form className="item-form" onSubmit={submit}>
      <h1>물품 등록</h1>
      <AiImageAutofill key={formKey} onFile={pickFile} onResult={applyAi} />

      <label>
        물품명
        <input required maxLength={100} value={form.name} onChange={(e) => change("name", e.target.value)} />
      </label>
      <label>
        카테고리
        <select required value={form.category} onChange={(e) => change("category", e.target.value as Category)}>
          <option value="" disabled>
            선택하세요
          </option>
          {Object.entries(CATEGORIES).map(([code, label]) => (
            <option key={code} value={code}>
              {label}
            </option>
          ))}
        </select>
      </label>
      <label>
        설명
        <textarea rows={3} value={form.description} onChange={(e) => change("description", e.target.value)} />
      </label>
      <label>
        거래 유형
        <select value={form.tradeType} onChange={(e) => change("tradeType", e.target.value as TradeType)}>
          {Object.entries(TRADE_TYPES).map(([code, label]) => (
            <option key={code} value={code}>
              {label}
            </option>
          ))}
        </select>
      </label>
      {isPaid && (
        <label>
          {form.tradeType === "SALE" ? "판매 가격 (원)" : "하루 대여료 (원)"}
          <input
            required
            type="number"
            min={1}
            value={form.price}
            onChange={(e) => change("price", e.target.value)}
          />
        </label>
      )}
      {isRent && (
        <label>
          최대 대여 일수
          <input
            required
            type="number"
            min={1}
            value={form.maxRentalDays}
            onChange={(e) => change("maxRentalDays", e.target.value)}
          />
        </label>
      )}
      <button disabled={saving}>{saving ? "등록 중…" : "등록하기"}</button>
      <p role="status">{notice}</p>
    </form>
  );
}
