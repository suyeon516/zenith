import type { Item } from "./backend";

export const isRental = (item: Pick<Item, "tradeType">) =>
  item.tradeType === "FREE_RENT" || item.tradeType === "PAID_RENT";

export function priceText(item: Pick<Item, "tradeType" | "price">): string {
  if (item.tradeType === "FREE" || item.tradeType === "FREE_RENT") return "무료";
  return `${item.price.toLocaleString()}원${item.tradeType === "PAID_RENT" ? " / 일" : ""}`;
}

/** 2026-12-28 → 12.28 */
export const shortDate = (date: string) => date.slice(5).replace("-", ".");

export function periodText({ availableFrom: from, availableTo: to }: Item): string {
  if (from && to) return `${shortDate(from)} ~ ${shortDate(to)}`;
  if (from) return `${shortDate(from)}부터`;
  if (to) return `${shortDate(to)}까지`;
  return "제한 없음";
}

/** 2026-12-23T16:10:00 → 2026년 12월 23일 */
export const dayText = (time: string | undefined) =>
  time && new Date(time).toLocaleDateString("ko-KR", { year: "numeric", month: "long", day: "numeric" });

/** 2026-12-23T16:10:00 → 오후 4:10 */
export const timeText = (time: string) =>
  new Date(time).toLocaleTimeString("ko-KR", { hour: "numeric", minute: "2-digit" });

/** 사용자가 있는 곳의 날짜를 2026-12-28 형식으로 만듭니다. (toISOString 은 UTC 라 하루 어긋날 수 있습니다) */
export function toDateText(date: Date): string {
  const two = (n: number) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${two(date.getMonth() + 1)}-${two(date.getDate())}`;
}
