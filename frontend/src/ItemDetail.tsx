import { useState } from "react";
import { TRADE_TYPES, type TradeType } from "./ai/aiClient";
import { deleteItem, errorText, type Item, type User } from "./backend";
import { isRental, periodText, priceText } from "./format";
import { Icon } from "./icons";
import { RentalSheet } from "./RentalSheet";
import { go, ItemBadges, TopBar } from "./ui";
import { ZoomPhoto } from "./ZoomPhoto";

/** 판매와 나눔은 신청 없이 채팅으로 거래하므로, 무엇을 문의하는지 버튼에 적습니다. */
const ASK: Record<TradeType, string> = {
  SALE: "구매 문의하기",
  FREE: "나눔 문의하기",
  FREE_RENT: "문의 하기",
  PAID_RENT: "문의 하기",
};

export function ItemDetail({ item, me, renting }: { item: Item; me: User; renting: boolean }) {
  const mine = item.owner.id === me.id;
  const canRent = item.rentable && !mine && me.role === "STUDENT";
  const rows = isRental(item)
    ? [
        ["대여 가능 수량", `${item.totalQuantity}개 중 ${item.availableQuantity}개`],
        ["대여 가능 기간", periodText(item)],
      ]
    : [["거래 유형", TRADE_TYPES[item.tradeType]]];
  rows.push([item.sourceType === "SCHOOL" ? "관리 기관" : "등록한 학생", item.owner.nickname]);
  if (item.location) rows.push(["거래 장소", item.location]);

  return (
    <>
      <div className="screen">
        <TopBar title="물품 상세" back={mine ? "/activity/items" : "/rent"} />
        <div className="scroll">
          <div className="detail__photo">
            <ZoomPhoto item={item} iconSize={88} />
          </div>
          <div className="detail__info">
            <ItemBadges item={item} />
            <h2>{item.name}</h2>
            <p className="detail__price">{priceText(item)}</p>
            <dl className="detail__rows">
              {rows.map(([name, value]) => (
                <div key={name}>
                  <dt>{name}</dt>
                  <dd>{value}</dd>
                </div>
              ))}
            </dl>
            {item.description && <p className="detail__text">{item.description}</p>}
          </div>
        </div>
        {mine ? (
          <DeleteButton item={item} />
        ) : (
          <div className="detail__buttons">
            {isRental(item) && (
              <button
                type="button"
                className="button"
                disabled={!canRent}
                onClick={() => go(`/items/${item.id}/rent`)}
              >
                {item.rentable ? "대여 신청하기" : "대여 불가"}
              </button>
            )}
            <a className="button button--plain" href={`#/items/${item.id}/chat`}>
              <Icon name="chat" />
              {ASK[item.tradeType]}
            </a>
          </div>
        )}
      </div>
      {renting && canRent && <RentalSheet item={item} me={me} />}
    </>
  );
}

function DeleteButton({ item }: { item: Item }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function remove() {
    if (!window.confirm(`'${item.name}'을(를) 삭제할까요?\n대기 중인 대여 신청은 거절되며, 되돌릴 수 없습니다.`)) return;
    setBusy(true);
    setError("");
    try {
      await deleteItem(item.id);
      go("/activity/items");
    } catch (e) {
      setError(errorText(e));
      setBusy(false);
    }
  }

  return (
    <>
      {error && (
        <p className="error detail__error" role="alert">
          {error}
        </p>
      )}
      <div className="detail__buttons">
        <button type="button" className="button button--danger" disabled={busy} onClick={remove}>
          {busy ? "삭제 중…" : "물품 삭제"}
        </button>
      </div>
    </>
  );
}
