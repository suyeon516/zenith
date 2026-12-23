import { useCallback, useState } from "react";
import { errorText, post, type Item, type User } from "./backend";
import { periodText, toDateText } from "./format";
import { Icon } from "./icons";
import { go, goBack, Sheet } from "./ui";

/** 날짜는 모두 2026-12-28 형식이라 글자 그대로 비교해도 앞뒤 순서가 맞습니다. */
export function RentalSheet({ item, me }: { item: Item; me: User }) {
  const today = toDateText(new Date());
  const first = item.availableFrom && item.availableFrom > today ? item.availableFrom : today;
  const last = item.availableTo;

  const [start, setStart] = useState("");
  const [end, setEnd] = useState("");
  const [month, setMonth] = useState(first.slice(0, 7));
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const close = useCallback(() => goBack(`/items/${item.id}`), [item.id]);

  /** 첫 번째는 시작일, 두 번째는 반납일입니다. 둘 다 고른 뒤 누르면 처음부터 다시 고릅니다. */
  function pick(date: string) {
    if (start && !end && date >= start) {
      setEnd(date);
    } else {
      setStart(date);
      setEnd("");
    }
  }

  async function submit() {
    setSaving(true);
    setError("");
    try {
      await post("/api/rentals", { itemId: item.id, startDate: start, endDate: end });
      go("/activity/sent");
    } catch (e) {
      setError(errorText(e));
      setSaving(false);
    }
  }

  const [year, monthNo] = month.split("-").map(Number);
  const blanks = new Date(year, monthNo - 1, 1).getDay();
  const dayCount = new Date(year, monthNo, 0).getDate();
  const moveMonth = (by: number) => setMonth(toDateText(new Date(year, monthNo - 1 + by, 1)).slice(0, 7));

  return (
    <Sheet title="대여 신청" onClose={close}>
      <p className="note">
        {item.name} · 대여 가능 기간 {periodText(item)}
      </p>
      <div className="row">
        <div className="field">
          <span>시작일</span>
          <output>{start.replaceAll("-", ".") || "날짜 선택"}</output>
        </div>
        <div className="field">
          <span>반납일</span>
          <output>{end.replaceAll("-", ".") || "날짜 선택"}</output>
        </div>
      </div>
      <div className="calendar">
        <div className="calendar__month">
          <button
            type="button"
            className="icon-button"
            aria-label="이전 달"
            disabled={month <= first.slice(0, 7)}
            onClick={() => moveMonth(-1)}
          >
            <Icon name="back" />
          </button>
          <strong>
            {year}년 {monthNo}월
          </strong>
          <button
            type="button"
            className="icon-button"
            aria-label="다음 달"
            disabled={last !== null && month >= last.slice(0, 7)}
            onClick={() => moveMonth(1)}
          >
            <Icon name="next" />
          </button>
        </div>
        <div className="calendar__grid calendar__week">
          {[..."일월화수목금토"].map((day) => (
            <span key={day}>{day}</span>
          ))}
        </div>
        <div className="calendar__grid">
          {Array.from({ length: dayCount }, (_, i) => {
            const date = `${month}-${String(i + 1).padStart(2, "0")}`;
            const marks = [
              date === today && "is-today",
              date === start && "is-start",
              date === end && "is-end",
              end && date > start && date < end && "is-between",
              end && end !== start && (date === start || date === end) && "is-joined",
            ];
            return (
              <button
                key={date}
                type="button"
                className={marks.filter(Boolean).join(" ")}
                style={i === 0 ? { gridColumnStart: blanks + 1 } : undefined}
                aria-label={`${monthNo}월 ${i + 1}일`}
                aria-pressed={date === start || date === end}
                disabled={date < first || (last !== null && date > last)}
                onClick={() => pick(date)}
              >
                <span>{i + 1}</span>
              </button>
            );
          })}
        </div>
      </div>
      <div className="total">
        <span>총 대여 기간</span>
        <strong>{end ? `${countDays(start, end)}일` : "-"}</strong>
      </div>
      <p className="note">
        도난을 막기 위해 물품 주인에게 내 실명{me.realName && `(${me.realName})`}이 보입니다.
      </p>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <button type="button" className="button" disabled={!end || saving} onClick={submit}>
        {saving ? "신청 중…" : "신청하기"}
      </button>
    </Sheet>
  );
}

/** 시작일과 반납일을 모두 셉니다. */
function countDays(start: string, end: string): number {
  return (Date.parse(end) - Date.parse(start)) / 86_400_000 + 1;
}
