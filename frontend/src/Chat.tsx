import { useEffect, useRef, useState, type FormEvent } from "react";
import type { Item, User } from "./backend";
import { isRental, priceText } from "./format";
import { Icon } from "./icons";
import { Photo, TopBar } from "./ui";

interface Message {
  text: string;
  time: string;
}

/** 문의 화면. 채팅 API 가 아직 없어서, 입력한 글은 화면에만 보이고 전송하거나 저장하지 않습니다. */
export function Chat({ item, me }: { item: Item; me: User }) {
  const [messages, setMessages] = useState<Message[]>([]);
  const [text, setText] = useState("");
  const bottom = useRef<HTMLDivElement>(null);
  const canRent = item.rentable && item.owner.id !== me.id && me.role === "STUDENT";

  useEffect(() => {
    bottom.current?.scrollIntoView({ block: "end" });
  }, [messages]);

  function send(e: FormEvent) {
    e.preventDefault();
    if (!text.trim()) return;
    const time = new Date().toLocaleTimeString("ko-KR", { hour: "numeric", minute: "2-digit" });
    setMessages((list) => [...list, { text: text.trim(), time }]);
    setText("");
  }

  return (
    <div className="screen">
      <TopBar title={item.owner.nickname} back={`/items/${item.id}`} />
      <div className="chat__item">
        <Photo item={item} iconSize={26} />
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
        <p className="chat__date">
          {new Date().toLocaleDateString("ko-KR", { year: "numeric", month: "long", day: "numeric" })}
          <br />
          채팅 기능은 준비 중입니다. 입력한 메시지는 전송되지 않습니다.
        </p>
        {messages.map((message, i) => (
          <div key={i} className="message is-mine">
            <p>{message.text}</p>
            <time>{message.time}</time>
          </div>
        ))}
        <div ref={bottom} />
      </div>
      <form className="chat__input" onSubmit={send}>
        <input
          aria-label="메시지"
          placeholder="메시지를 입력하세요"
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
        <button aria-label="보내기">
          <Icon name="send" />
        </button>
      </form>
    </div>
  );
}

/** 하단 탭의 채팅. 대화 목록 API 와 디자인이 아직 없어서 안내만 보여 줍니다. */
export function ChatTab() {
  return (
    <div className="screen">
      <TopBar title="채팅" />
      <div className="scroll">
        <p className="empty">채팅 기능은 준비 중입니다.</p>
      </div>
    </div>
  );
}
