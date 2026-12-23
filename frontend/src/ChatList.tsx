import type { ChatRoom } from "./backend";
import { dayText, timeText, toDateText } from "./format";
import { Photo, TopBar } from "./ui";

/** 내 채팅 목록. 메뉴의 읽지 않은 수와 같은 자료를 쓰므로 Screens 에서 받아 옵니다. */
export function ChatList({ rooms, error }: { rooms: ChatRoom[] | null; error: string }) {
  const today = toDateText(new Date());
  return (
    <div className="screen">
      <TopBar title="채팅" />
      <div className="scroll activity">
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        {rooms?.length === 0 && (
          <p className="empty">아직 대화가 없습니다. 물품 상세에서 '문의 하기'를 눌러 시작해 보세요.</p>
        )}
        {rooms?.map((room) => (
          <a key={`${room.item.id}/${room.askerId}`} className="card chat-room" href={`#/chats/${room.item.id}/${room.askerId}`}>
            <Photo item={room.item} iconSize={26} />
            <div>
              <header>
                <strong>{room.partnerName}</strong>
                <time>{room.lastMessageAt.startsWith(today) ? timeText(room.lastMessageAt) : dayText(room.lastMessageAt)}</time>
              </header>
              <small>{room.item.name}</small>
              <p>{room.lastMessage}</p>
            </div>
            {room.unread > 0 && (
              <span className="unread" aria-label={`읽지 않은 메시지 ${room.unread}개`}>
                {room.unread}
              </span>
            )}
          </a>
        ))}
      </div>
    </div>
  );
}
