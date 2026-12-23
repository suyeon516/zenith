import { useEffect, useRef, useState, type FormEvent } from "react";
import { analyzeImage, CATEGORIES, parseSearch, toItemQuery, toPhotoQueries } from "./aiClient";
import "./AiSearchBox.css";

export interface SearchRequest {
  /** GET /api/items 뒤에 붙일 쿼리. 앞에서부터 찾고, 결과가 없을 때만 다음 것으로 찾습니다. */
  queries: string[];
  /** 두 번째 쿼리로 넘어갔을 때 보여줄 안내 */
  widenedMessage?: string;
}

interface Props {
  /** 새 검색을 시작할 때 호출됩니다. 이전 결과를 지우세요. 사진 인식에 실패하면 onSearch 는 불리지 않습니다. */
  onStart: () => void;
  onSearch: (request: SearchRequest) => void;
}

/** 문장이나 사진으로 물품을 찾는 검색창. 사진은 AI 분석에만 쓰고 저장하지 않습니다. */
export function AiSearchBox({ onStart, onSearch }: Props) {
  const [text, setText] = useState("");
  const [preview, setPreview] = useState<string | null>(null);
  const [status, setStatus] = useState("");
  const [busy, setBusy] = useState(false);
  const running = useRef<AbortController | null>(null);

  useEffect(() => () => running.current?.abort(), []);
  useEffect(() => () => void (preview && URL.revokeObjectURL(preview)), [preview]);

  /** 새 검색을 시작하면 진행 중이던 AI 분석은 버립니다. */
  function begin(message: string): AbortSignal {
    running.current?.abort();
    running.current = new AbortController();
    setBusy(true);
    setStatus(message);
    onStart();
    return running.current.signal;
  }

  function finish(message: string, request?: SearchRequest) {
    setBusy(false);
    setStatus(message);
    if (request) onSearch(request);
  }

  async function searchByText(e: FormEvent) {
    e.preventDefault();
    const query = text.trim();
    if (!query) return;
    setPreview(null);
    const signal = begin("문장에서 조건을 찾고 있습니다…");
    try {
      const conditions = await parseSearch(query, signal);
      if (signal.aborted) return;
      finish(conditions.mode === "mock" ? "연습용 응답입니다." : "", { queries: [toItemQuery(conditions)] });
    } catch {
      if (signal.aborted) return;
      // AI 를 쓸 수 없어도 입력한 글자 그대로 검색합니다.
      finish("AI를 쓸 수 없어 입력한 글자 그대로 찾았습니다.", {
        queries: [new URLSearchParams({ keyword: query }).toString()],
      });
    }
  }

  async function searchByPhoto(file: File) {
    setText("");
    setPreview(URL.createObjectURL(file));
    const signal = begin("사진 속 물품을 알아보고 있습니다…");
    try {
      const result = await analyzeImage(file, signal);
      if (signal.aborted) return;
      if (!result.recognized) {
        finish("물품을 알아보지 못했습니다. 다른 사진이나 글자로 찾아 주세요.");
        return;
      }
      setText(result.keyword); // 다르게 알아봤을 때 바로 고쳐서 다시 찾을 수 있게 합니다.
      const mock = result.mode === "mock" ? " (연습용 응답이며 실제 사진을 분석하지 않았습니다)" : "";
      finish(`사진 속 물품: ${result.keyword}${mock}`, {
        queries: toPhotoQueries(result),
        widenedMessage: `'${result.keyword}' 물품이 없어 같은 종류(${CATEGORIES[result.category]})를 보여 드립니다.`,
      });
    } catch (e) {
      if (signal.aborted) return;
      const reason = e instanceof Error ? e.message.replace("직접 입력해", "글자로 찾아") : "";
      finish(reason || "사진을 분석하지 못했습니다. 글자로 찾아 주세요.");
    }
  }

  return (
    <form className="ai-search" role="search" onSubmit={searchByText}>
      <div className="ai-search__row">
        <input
          type="search"
          maxLength={200}
          aria-label="찾는 물품"
          placeholder="예: 하루 빌릴 수 있는 노트북"
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
        <button type="submit">찾기</button>
      </div>
      <label className="ai-search__photo">
        {preview && <img src={preview} alt="검색에 쓴 사진" />}
        <span>{preview ? "다른 사진으로 찾기" : "사진으로 찾기"}</span>
        <input
          type="file"
          accept="image/jpeg,image/png,image/webp"
          aria-label="사진으로 찾기"
          onChange={(e) => {
            const file = e.target.files?.[0];
            e.target.value = "";
            if (file) void searchByPhoto(file);
          }}
        />
      </label>
      <p className="ai-search__status" role="status" aria-busy={busy}>
        {status}
      </p>
    </form>
  );
}
