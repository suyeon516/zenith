import { useCallback, useEffect, useState } from "react";
import { TRADE_TYPES } from "./ai/aiClient";
import {
  call,
  changeRental,
  errorText,
  type Item,
  type Rental,
  type RentalAction,
  type RentalStatus,
  type User,
} from "./backend";
import { priceText, shortDate } from "./format";
import { Icon } from "./icons";
import { go, Segments, TopBar } from "./ui";

const TABS = [
  ["received", "받은 신청"],
  ["sent", "보낸 신청"],
  ["items", "내 물품"],
] as const;
type Tab = (typeof TABS)[number][0];

const RENTAL_STATUS: Record<RentalStatus, string> = {
  PENDING: "승인 대기",
  RESERVED: "승인됨",
  RENTED: "대여 중",
  RETURNED: "대여 완료",
  REJECTED: "거절됨",
  CANCELLED: "취소됨",
};
const ITEM_STATUS: Record<Item["status"], string> = {
  AVAILABLE: "거래 가능",
  PAUSED: "일시 중지",
  CLOSED: "거래 완료",
};

interface Action {
  action: RentalAction;
  label: string;
  look: "main" | "danger";
}
const CANCEL: Action = { action: "cancel", label: "취소", look: "danger" };
const ACTIONS: Record<"received" | "sent", Partial<Record<RentalStatus, Action[]>>> = {
  received: {
    PENDING: [
      { action: "reject", label: "거절", look: "danger" },
      { action: "approve", label: "승인", look: "main" },
    ],
    RESERVED: [CANCEL, { action: "start", label: "물품 전달", look: "main" }],
    RENTED: [{ action: "return", label: "반납 확인", look: "main" }],
  },
  sent: { PENDING: [CANCEL], RESERVED: [CANCEL] },
};

/** 약속을 잡아야 하는 상태에서만 채팅으로 바로 가는 링크를 보여 줍니다. */
const CHATTING: RentalStatus[] = ["PENDING", "RESERVED", "RENTED"];

export function Activity({ path, me }: { path: string | undefined; me: User }) {
  // 대여 신청은 학생만 할 수 있어서 기관 담당자에게는 '보낸 신청'이 없습니다.
  const tabs = TABS.filter(([value]) => me.role === "STUDENT" || value !== "sent");
  const tab: Tab = tabs.find(([value]) => value === path)?.[0] ?? "received";
  return (
    <div className="screen">
      <TopBar title="내 활동" />
      <div className="scroll activity">
        <Segments options={tabs} value={tab} onChange={(next) => go(`/activity/${next}`)} />
        {tab === "items" ? <MyItems /> : <Rentals key={tab} side={tab} />}
      </div>
    </div>
  );
}

function Rentals({ side }: { side: "received" | "sent" }) {
  const [rentals, setRentals] = useState<Rental[] | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const load = useCallback(
    () => call<Rental[]>(side === "sent" ? "/api/rentals/me" : "/api/rentals/received").then(setRentals),
    [side],
  );
  useEffect(() => {
    load().catch((e) => setError(errorText(e)));
  }, [load]);

  async function change(id: number, action: RentalAction) {
    setBusy(true);
    setError("");
    try {
      await changeRental(id, action);
    } catch (e) {
      setError(errorText(e));
    }
    // 실패했을 때도 상대방이 이미 바꾼 상태가 보이도록 다시 불러옵니다.
    await load().catch((e) => setError(errorText(e)));
    setBusy(false);
  }

  return (
    <>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {rentals?.length === 0 && (
        <p className="empty">{side === "sent" ? "보낸 신청이 없습니다." : "받은 신청이 없습니다."}</p>
      )}
      {rentals?.map((rental) => (
        <article key={rental.id} className="card">
          <header>
            <strong>{rental.item.name}</strong>
            <span className={`status is-${rental.status}`}>{RENTAL_STATUS[rental.status]}</span>
          </header>
          <p className="note">
            {side === "sent" ? rental.owner.nickname : `${rental.borrower.realName ?? "실명 미확인"} 님`} · {shortDate(rental.startDate)} ~{" "}
            {shortDate(rental.endDate)}
          </p>
          {CHATTING.includes(rental.status) && (
            <a className="card__chat" href={`#/chats/${rental.item.id}/${rental.borrower.id}`}>
              <Icon name="chat" size={16} />
              채팅하기
            </a>
          )}
          {ACTIONS[side][rental.status] && (
            <div className="card__buttons">
              {ACTIONS[side][rental.status]?.map(({ action, label, look }) => (
                <button
                  key={action}
                  type="button"
                  className={look === "danger" ? "button button--danger" : "button"}
                  disabled={busy}
                  onClick={() => change(rental.id, action)}
                >
                  {label}
                </button>
              ))}
            </div>
          )}
        </article>
      ))}
    </>
  );
}

function MyItems() {
  const [items, setItems] = useState<Item[] | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    call<Item[]>("/api/items/me").then(setItems, (e) => setError(errorText(e)));
  }, []);

  return (
    <>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {items?.length === 0 && <p className="empty">등록한 물품이 없습니다.</p>}
      {items?.map((item) => (
        <a key={item.id} className="card" href={`#/items/${item.id}`}>
          <header>
            <strong>{item.name}</strong>
            <span className="status">{ITEM_STATUS[item.status]}</span>
          </header>
          <p className="note">
            {TRADE_TYPES[item.tradeType]}
            {item.price > 0 && ` · ${priceText(item)}`}
            {item.sourceType === "SCHOOL" && ` · ${item.totalQuantity}개 중 ${item.availableQuantity}개 대여 가능`}
          </p>
        </a>
      ))}
    </>
  );
}
