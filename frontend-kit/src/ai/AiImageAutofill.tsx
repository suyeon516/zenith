import { useEffect, useRef, useState } from "react";
import { analyzeImage, type ImageAnalysis } from "./aiClient";
import "./AiImageAutofill.css";

interface Props {
  /** 사진을 고르는 즉시 호출됩니다. 등록할 때 백엔드로 올릴 파일입니다. */
  onFile: (file: File) => void;
  /** AI 가 물품을 알아봤을 때만 호출됩니다. 이 값으로 양식을 채우세요. */
  onResult: (result: ImageAnalysis) => void;
}

type Status =
  | { kind: "idle" }
  | { kind: "loading" }
  | { kind: "done"; result: ImageAnalysis }
  | { kind: "error"; message: string };

/** 사진을 고르면 AI 가 분석해 등록 양식을 채워 주는 입력 칸. 실패해도 직접 입력할 수 있습니다. */
export function AiImageAutofill({ onFile, onResult }: Props) {
  const [preview, setPreview] = useState<string | null>(null);
  const [status, setStatus] = useState<Status>({ kind: "idle" });
  const running = useRef<AbortController | null>(null);

  // 분석을 기다리는 동안 사용자가 입력한 내용까지 반영된 최신 함수를 부르기 위해 보관합니다.
  const latestOnResult = useRef(onResult);
  useEffect(() => {
    latestOnResult.current = onResult;
  });

  useEffect(() => () => running.current?.abort(), []);
  useEffect(() => () => void (preview && URL.revokeObjectURL(preview)), [preview]);

  async function handleFile(file: File) {
    running.current?.abort(); // 사진을 바꾸면 이전 분석 결과는 버립니다.
    const controller = new AbortController();
    running.current = controller;

    setPreview(URL.createObjectURL(file));
    setStatus({ kind: "loading" });
    onFile(file);
    try {
      const result = await analyzeImage(file, controller.signal);
      if (controller.signal.aborted) return;
      setStatus({ kind: "done", result });
      if (result.recognized) latestOnResult.current(result);
    } catch (e) {
      if (controller.signal.aborted) return;
      setStatus({ kind: "error", message: e instanceof Error ? e.message : "AI 분석에 실패했습니다." });
    }
  }

  return (
    <div className="ai-autofill">
      <label className="ai-autofill__drop">
        {preview ? <img src={preview} alt="선택한 물품 사진" /> : <span>물품 사진 선택</span>}
        <input
          type="file"
          accept="image/jpeg,image/png,image/webp"
          aria-label="물품 사진"
          onChange={(e) => {
            const file = e.target.files?.[0];
            e.target.value = ""; // 같은 사진을 다시 골라도 동작하도록 비웁니다.
            if (file) void handleFile(file);
          }}
        />
      </label>
      <p className={`ai-autofill__status is-${status.kind}`} role="status">
        {statusText(status)}
      </p>
    </div>
  );
}

function statusText(status: Status): string {
  switch (status.kind) {
    case "idle":
      return "사진을 고르면 물품명과 카테고리를 자동으로 채워 드립니다.";
    case "loading":
      return "사진을 분석하고 있습니다…";
    case "error":
      return status.message;
    case "done":
      if (!status.result.recognized) return "물품을 알아보지 못했습니다. 직접 입력해 주세요.";
      if (status.result.mode === "mock") return "연습용 응답입니다. 실제 사진을 분석한 결과가 아닙니다.";
      return "AI가 초안을 채웠습니다. 내용이 맞는지 확인하고 고쳐 주세요.";
  }
}
