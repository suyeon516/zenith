import { useState, type FormEvent } from "react";
import { AiImageAutofill } from "./ai/AiImageAutofill";
import { CATEGORIES, TRADE_TYPES, type Category, type ImageAnalysis, type TradeType } from "./ai/aiClient";
import { post } from "./backend";

const EMPTY = {
  name: "",
  category: "" as Category | "",
  description: "",
  tradeType: "FREE_RENT" as TradeType,
  price: "",
  availableFrom: "",
  availableTo: "",
  location: "",
};
type Form = typeof EMPTY;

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
    applyAi({ name: "", category: "", description: "" }); // 이전 사진의 AI 값을 지웁니다.
  }

  /** 사용자가 직접 고친 칸은 그대로 두고, 나머지만 AI 결과로 채웁니다. */
  function applyAi(ai: Pick<ImageAnalysis, "name" | "description"> & { category: Category | "" }) {
    setForm((f) => ({
      ...f,
      name: edited.has("name") ? f.name : ai.name,
      category: edited.has("category") ? f.category : ai.category,
      description: edited.has("description") ? f.description : ai.description,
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
        body.append("file", file);
        imageUrl = (await post<{ imageUrl: string }>("/api/images", body)).imageUrl;
      }
      const item = await post<{ name: string }>("/api/items", {
        name: form.name.trim(),
        description: form.description.trim(),
        category: form.category,
        tradeType: form.tradeType,
        price: isPaid ? Number(form.price) : 0,
        availableFrom: (isRent && form.availableFrom) || null,
        availableTo: (isRent && form.availableTo) || null,
        location: form.location.trim() || null,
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
        <textarea rows={3} maxLength={2000} value={form.description} onChange={(e) => change("description", e.target.value)} />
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
        <fieldset>
          <legend>대여 가능 기간 (비우면 제한 없음)</legend>
          <input
            type="date"
            aria-label="대여 시작 가능일"
            value={form.availableFrom}
            onChange={(e) => change("availableFrom", e.target.value)}
          />
          <input
            type="date"
            aria-label="대여 종료 가능일"
            min={form.availableFrom}
            value={form.availableTo}
            onChange={(e) => change("availableTo", e.target.value)}
          />
        </fieldset>
      )}
      <label>
        거래 장소 (선택)
        <input maxLength={100} value={form.location} onChange={(e) => change("location", e.target.value)} />
      </label>
      <button disabled={saving}>{saving ? "등록 중…" : "등록하기"}</button>
      <p role="status">{notice}</p>
    </form>
  );
}
