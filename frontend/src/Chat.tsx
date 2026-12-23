import { Fragment, useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { errorText, readChat, sendMessage, type ChatMessage, type Item, type User } from "./backend";
import { useChatUpdates } from "./chatSocket";
import { dayText, isRental, priceText, timeText } from "./format";
import { Icon } from "./icons";
import { TopBar } from "./ui";
import { ZoomPhoto } from "./ZoomPhoto";

interface Props {
  item: Item;
  me: User;
  /** 문의한 사람의 번호. 내가 문의하는 쪽이면 내 번호입니다. */
  askerId: number;
  back: string;
}

/** 대화 화면. 새 메시지 알림이 오면 바로 다시 불러옵니다. */
export function Chat({ item, me, askerId, back }: Props) {
  const [partner, setPartner] = useState("");
  const [messages, setMessages] = useState<ChatMessage[] | null>(null);
  const [text, setText] = useState("");
  const [sending, setSending] = useState(false);
  const [loadError, setLoadError] = useState("");
  const [sendError, setSendError] = useState("");
  const bottom = useRef<HTMLDivElement>(null);
  const canRent = item.rentable && item.owner.id !== me.id && me.role === "STUDENT";

  const load = useCallback(
    () =>
      readChat(item.id, askerId).then(
        (chat) => {
          setPartner(chat.partnerName);
          // 늦게 도착한 예전 응답이 새 메시지를 지우지 않게 합니다.
          setMessages((now) => (now && now.length > chat.messages.length ? now : chat.messages));
          setLoadError("");
        },
        (e) => setLoadError(errorText(e)),
      ),
    [item.id, askerId],
  );
  useChatUpdates(load, 2000);

  // 새 메시지가 있을 때만 내려서, 지난 대화를 올려 보는 중에는 화면이 움직이지 않게 합니다.
  const lastId = messages?.at(-1)?.id;
  useEffect(() => {
    bottom.current?.scrollIntoView({ block: "end" });
  }, [lastId]);

  async function send(e: FormEvent) {
    e.preventDefault();
    if (!text.trim() || sending) return;
    setSending(true);
    setSendError("");
    setText("");
    try {
      await sendMessage(item.id, askerId, text);
      await load();
    } catch (err) {
      setText((typed) => typed || text); // 보내지 못한 글은 입력 칸에 되돌려 놓습니다.
      setSendError(errorText(err));
    }
    setSending(false);
  }

  return (
    <div className="screen">
      <TopBar title={partner || "채팅"} back={back} />
      <div className="chat__item">
        <ZoomPhoto item={item} iconSize={26} />
        <div>
          <strong>{item.name}</strong>
          <small>
            {priceText(item)}
            {isRental(item) && ` · ${item.totalQuantity}개 중 ${item.availableQuantity}개 대여 가능`}
          </small>
        </div>
        {canRent && (
          <a className="button" href={`#/items/${item.id}/rent`}>
            신청하기
          </a>
        )}
      </div>
      <div className="scroll chat__messages">
        {messages?.length === 0 && <p className="chat__date">궁금한 점을 물어보세요.</p>}
        {messages?.map((message, i) => (
          <Fragment key={message.id}>
            {dayText(message.createdAt) !== dayText(messages[i - 1]?.createdAt) && (
              <p className="chat__date">{dayText(message.createdAt)}</p>
            )}
            <div className={message.mine ? "message is-mine" : "message"}>
              <p>{message.text}</p>
              <time>{timeText(message.createdAt)}</time>
            </div>
          </Fragment>
        ))}
        <div ref={bottom} />
      </div>
      {(sendError || loadError) && (
        <p className="error chat__error" role="alert">
          {sendError || loadError}
        </p>
      )}
      <form className="chat__input" onSubmit={send}>
        <input
          aria-label="메시지"
          placeholder="메시지를 입력하세요"
          maxLength={500}
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
        <button aria-label="보내기" disabled={sending}>
          <Icon name="send" />
        </button>
      </form>
    </div>
  );
}
