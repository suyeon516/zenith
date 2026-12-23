import { useEffect, type ReactNode } from "react";
import { TRADE_TYPES, type Category } from "./ai/aiClient";
import { API_URL, type Item } from "./backend";
import { isRental, periodText, priceText } from "./format";
import { Icon, type IconName } from "./icons";

/** 화면 이동은 주소의 # 뒤로 합니다. 새로고침과 브라우저 뒤로 가기가 그대로 동작합니다. */
export function go(path: string) {
  window.location.hash = path;
}

/** 지금 화면을 방문 기록에 남기지 않고 다른 화면으로 바꿉니다. */
export function replace(path: string) {
  window.history.replaceState(window.history.state ?? { inApp: false }, "", `#${path}`);
  window.dispatchEvent(new HashChangeEvent("hashchange"));
}

// 앱 안에서 옮겨 온 화면을 표시해 둡니다. 표시가 없으면 주소로 바로 들어온 첫 화면입니다.
window.addEventListener("hashchange", () => {
  if (!window.history.state) window.history.replaceState({ inApp: true }, "");
});

/** 바로 이전 화면으로 갑니다. 이전 화면이 없으면 fallback 으로 갑니다. */
export function goBack(fallback: string) {
  if (window.history.state?.inApp) window.history.back();
  else replace(fallback);
}

/** back 은 이전 화면이 없을 때 갈 곳입니다. */
export function TopBar({ title, back }: { title: string; back?: string }) {
  return (
    <header className="top-bar">
      {back && (
        <a
          href={`#${back}`}
          aria-label="뒤로"
          onClick={(e) => {
            e.preventDefault();
            goBack(back);
          }}
        >
          <Icon name="back" />
        </a>
      )}
      <h1>{title}</h1>
    </header>
  );
}

const TABS: { path: string; label: string; icon: IconName }[] = [
  { path: "/", label: "홈", icon: "house" },
  { path: "/chats", label: "채팅", icon: "chat" },
  { path: "/activity", label: "내 활동", icon: "activity" },
  { path: "/me", label: "마이페이지", icon: "user" },
];

export function BottomTabs({ current, unread }: { current: string; unread: number }) {
  return (
    <nav className="bottom-tabs">
      {TABS.map((tab) => (
        <a key={tab.path} href={`#${tab.path}`} aria-current={tab.path === current ? "page" : undefined}>
          <Icon name={tab.icon} />
          {tab.label}
          {tab.path === "/chats" && unread > 0 && (
            <span className="unread" aria-label={`읽지 않은 메시지 ${unread}개`}>
              {unread}
            </span>
          )}
        </a>
      ))}
    </nav>
  );
}

/** 전체 / 학교 / 학생 같은 구분 탭 */
export function Segments<T extends string>(props: {
  options: readonly (readonly [T, string])[];
  value: T;
  onChange: (value: T) => void;
}) {
  return (
    <div className="segments">
      {props.options.map(([value, label]) => (
        <button key={value} type="button" aria-pressed={value === props.value} onClick={() => props.onChange(value)}>
          {label}
        </button>
      ))}
    </div>
  );
}

export function Chip({ on, onClick, children }: { on: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <button type="button" className="chip" aria-pressed={on} onClick={onClick}>
      {children}
    </button>
  );
}

/** 피그마에 그림이 있는 종류만 정했습니다. 나머지는 카메라 아이콘을 씁니다. */
const CATEGORY_ICONS: Partial<Record<Category, IconName>> = {
  ELECTRONICS: "laptop",
  STATIONERY: "calculator",
  BOOK: "book",
  LIVING: "umbrella",
};

/** 물품 사진. 없으면 종류에 맞는 아이콘을 보여 줍니다. */
export function Photo({ item, iconSize }: { item: Pick<Item, "imageUrl" | "category">; iconSize: number }) {
  return (
    <div className="photo">
      {item.imageUrl ? (
        <img src={API_URL + item.imageUrl} alt="" />
      ) : (
        <Icon name={CATEGORY_ICONS[item.category] ?? "camera"} size={iconSize} />
      )}
    </div>
  );
}

export function ItemBadges({ item }: { item: Item }) {
  return (
    <div className="badges">
      <span className="badge">{item.sourceType === "SCHOOL" ? "학교 공식" : "학생"}</span>
      {!isRental(item) && <span className="badge">{TRADE_TYPES[item.tradeType]}</span>}
    </div>
  );
}

export function ItemCard({ item }: { item: Item }) {
  return (
    <a className="item-card" href={`#/items/${item.id}`}>
      <Photo item={item} iconSize={36} />
      <div>
        <ItemBadges item={item} />
        <strong>{item.name}</strong>
        <small>{cardNote(item)}</small>
        <b>{priceText(item)}</b>
      </div>
    </a>
  );
}

function cardNote(item: Item): string {
  if (!isRental(item)) return item.description || item.owner.nickname;
  if (!item.rentable) return `${item.owner.nickname} · 지금은 대여 불가`;
  if (item.sourceType === "SCHOOL") {
    return `${item.owner.nickname} · ${item.totalQuantity}개 중 ${item.availableQuantity}개 가능`;
  }
  return `${item.owner.nickname} · 대여 기간 ${periodText(item)}`;
}

/** 아래에서 올라오는 창 */
export function Sheet({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && onClose();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  return (
    <div className="sheet-layer">
      <div className="sheet-backdrop" onClick={onClose} />
      <section className="sheet" role="dialog" aria-modal="true" aria-label={title}>
        <header>
          <h2>{title}</h2>
          <button type="button" className="icon-button" aria-label="닫기" autoFocus onClick={onClose}>
            <Icon name="close" />
          </button>
        </header>
        {children}
      </section>
    </div>
  );
}
