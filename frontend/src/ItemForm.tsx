import { useState, type FormEvent, type ReactNode } from "react";
import { AiImageAutofill } from "./ai/AiImageAutofill";
import { CATEGORIES, TRADE_TYPES, type Category, type ImageAnalysis, type TradeType } from "./ai/aiClient";
import { errorText, post, type Item, type User } from "./backend";
import { Icon } from "./icons";
import { Chip, replace, Segments, TopBar } from "./ui";

const EMPTY = {
  name: "",
  category: "" as Category | "",
  description: "",
  tradeType: "FREE_RENT" as TradeType,
  price: "",
  totalQuantity: "1",
  availableFrom: "",
  availableTo: "",
  location: "",
  ownerName: "NICKNAME" as "NICKNAME" | "REAL",
};
type Form = typeof EMPTY;

const OWNER_NAMES = [
  ["NICKNAME", "닉네임"],
  ["REAL", "실명"],
] as const;

/** 물품 등록. 사진을 고르면 AI 가 물품명, 카테고리, 설명을 채웁니다. */
export function ItemForm({ me }: { me: User }) {
  const [form, setForm] = useState<Form>(EMPTY);
  const [edited, setEdited] = useState<Set<keyof Form>>(new Set());
  const [file, setFile] = useState<File | null>(null);
  const [saving, setSaving] = useState(false);
  const [notice, setNotice] = useState("");

  const isSchool = me.role === "INSTITUTION";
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

  /** 직접 고치지 않았는데 값이 있으면 AI 가 채운 칸입니다. */
  const byAi = (key: "name" | "category" | "description") => form[key] !== "" && !edited.has(key);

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
      const item = await post<Item>("/api/items", {
        name: form.name.trim(),
        description: form.description.trim(),
        category: form.category,
        tradeType: form.tradeType,
        price: isPaid ? Number(form.price) : 0,
        totalQuantity: isSchool ? Number(form.totalQuantity) : 1,
        availableFrom: (isRent && form.availableFrom) || null,
        availableTo: (isRent && form.availableTo) || null,
        location: form.location.trim() || null,
        showRealName: form.ownerName === "REAL",
        imageUrl,
      });
      replace(`/items/${item.id}`); // 뒤로 가기로 빈 등록 화면에 돌아오지 않게 합니다.
    } catch (err) {
      setNotice(errorText(err));
      setSaving(false);
    }
  }

  return (
    <form className="screen" onSubmit={submit}>
      <TopBar title="물품 등록" back="/" />
      <div className="scroll register">
        <AiImageAutofill onFile={pickFile} onResult={applyAi} />

        <Field label="물품명" ai={byAi("name")}>
          <input required maxLength={100} value={form.name} onChange={(e) => change("name", e.target.value)} />
        </Field>
        <Field label="카테고리" ai={byAi("category")}>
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
        </Field>
        <div className="field">
          <span>거래 유형</span>
          <div className="chips">
            {(Object.keys(TRADE_TYPES) as TradeType[])
              .filter((code) => !isSchool || code === "FREE_RENT" || code === "PAID_RENT") // 기관은 대여만 등록할 수 있습니다.
              .map((code) => (
                <Chip key={code} on={form.tradeType === code} onClick={() => change("tradeType", code)}>
                  {TRADE_TYPES[code]}
                </Chip>
              ))}
          </div>
        </div>
        {(isPaid || isSchool) && (
          <div className="row">
            {isPaid && (
              <Field label={form.tradeType === "SALE" ? "가격" : "가격 (1일)"}>
                <div className="price-input">
                  <input
                    required
                    inputMode="numeric"
                    placeholder="0"
                    value={form.price && Number(form.price).toLocaleString()}
                    onChange={(e) => change("price", e.target.value.replace(/\D/g, "").replace(/^0+/, "").slice(0, 9))}
                  />
                  원
                </div>
              </Field>
            )}
            {isSchool && (
              <Field label="수량">
                <input
                  required
                  type="number"
                  min={1}
                  max={10000}
                  value={form.totalQuantity}
                  onChange={(e) => change("totalQuantity", e.target.value)}
                />
              </Field>
            )}
          </div>
        )}
        {isRent && (
          <div className="row">
            <Field label="대여 시작 가능일 (선택)">
              <input type="date" value={form.availableFrom} onChange={(e) => change("availableFrom", e.target.value)} />
            </Field>
            <Field label="대여 종료 가능일 (선택)">
              <input
                type="date"
                min={form.availableFrom}
                value={form.availableTo}
                onChange={(e) => change("availableTo", e.target.value)}
              />
            </Field>
          </div>
        )}
        <Field label="거래 장소 (선택)">
          <input maxLength={100} value={form.location} onChange={(e) => change("location", e.target.value)} />
        </Field>
        <Field label="설명" ai={byAi("description")}>
          <textarea
            rows={1}
            maxLength={2000}
            value={form.description}
            onChange={(e) => change("description", e.target.value)}
          />
        </Field>
        {me.realName && (
          <div className="field">
            <span>등록자 이름</span>
            <Segments options={OWNER_NAMES} value={form.ownerName} onChange={(name) => change("ownerName", name)} />
            <p className="note">
              이 물품에는 "{form.ownerName === "REAL" ? me.realName : me.nickname}"(으)로 보입니다.
            </p>
          </div>
        )}
        {notice && (
          <p className="error" role="alert">
            {notice}
          </p>
        )}
        <button className="button" disabled={saving}>
          {saving ? "등록 중…" : "등록하기"}
        </button>
      </div>
    </form>
  );
}

function Field({ label, ai = false, children }: { label: string; ai?: boolean; children: ReactNode }) {
  return (
    <label className={ai ? "field is-ai" : "field"}>
      <span>
        {label}
        {ai && (
          <em>
            <Icon name="sparkles" size={14} stroke={1.3} />
            AI 자동 입력
          </em>
        )}
      </span>
      {children}
    </label>
  );
}
