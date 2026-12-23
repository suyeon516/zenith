import { useEffect, useRef, useState, type FormEvent } from "react";
import type { Item, User } from "./backend";
import { isRental, priceText } from "./format";
import { Icon } from "./icons";
import { Photo, TopBar } from "./ui";

interface Message {
  mine: boolean;
  text: string;
  time: string;
}

/** 문의 화면. 채팅 API 가 없어서 예시 대화만 보여 주며, 입력한 글은 전송하거나 저장하지 않습니다. */
export function Chat({ item, me }: { item: Item; me: User }) {
  const [messages, setMessages] = useState<Message[]>(() => exampleMessages(item));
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
    setMessages((list) => [...list, { mine: true, text: text.trim(), time }]);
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
          예시 대화입니다. 입력한 메시지는 전송되지 않습니다.
        </p>
        {messages.map((message, i) => (
          <div key={i} className={message.mine ? "message is-mine" : "message"}>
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

/** 피그마의 예시 대화. 노트북이 아닌 물품에서는 맞지 않는 말을 뺐습니다. */
function exampleMessages(item: Item): Message[] {
  if (!isRental(item)) {
    return [
      { mine: true, text: "안녕하세요. 아직 거래할 수 있나요?", time: "오후 2:10" },
      { mine: false, text: "네, 가능합니다.", time: "오후 2:12" },
    ];
  }
  const laptop = item.name.includes("노트북");
  const messages: Message[] = [
    {
      mine: true,
      text: `안녕하세요. 28일부터 30일까지\n${laptop ? "노트북을 " : ""}빌릴 수 있을까요?`,
      time: "오후 2:10",
    },
    { mine: false, text: "네, 가능합니다.\n대여 신청을 보내주세요.", time: "오후 2:12" },
  ];
  if (laptop) {
    messages.push(
      { mine: true, text: "충전기도 함께 받을 수 있나요?", time: "오후 2:13" },
      { mine: false, text: "네, 충전기도 함께 드립니다.", time: "오후 2:14" },
    );
  }
  messages.push({ mine: true, text: "감사합니다. 바로 신청할게요.", time: "오후 2:15" });
  return messages;
}
