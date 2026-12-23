import { StrictMode, useCallback, useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import { Activity } from "./Activity";
import {
  call,
  errorText,
  getChatRooms,
  hasToken,
  logout,
  setOnExpired,
  type ChatRoom,
  type Item,
  type User,
} from "./backend";
import { Chat } from "./Chat";
import { ChatList } from "./ChatList";
import { connectChat, useChatUpdates } from "./chatSocket";
import { ItemDetail } from "./ItemDetail";
import { ItemForm } from "./ItemForm";
import { ItemSearch } from "./ItemSearch";
import { Login } from "./Login";
import { MyPage } from "./MyPage";
import { BottomTabs, go, TopBar } from "./ui";
import "./styles.css";

function App() {
  const [me, setMe] = useState<User | null>(null);
  const [checking, setChecking] = useState(hasToken);

  useEffect(() => {
    setOnExpired(() => setMe(null));
    if (!hasToken()) return;
    call<User>("/api/auth/me")
      .then(setMe, () => {}) // 로그인이 풀렸으면 로그인 화면을 보여 줍니다.
      .finally(() => setChecking(false));
  }, []);

  function login(user: User) {
    go("/");
    setMe(user);
  }

  async function leave() {
    await logout();
    setMe(null);
  }

  return (
    <div className="phone">
      {me ? <Screens key={me.id} me={me} onChange={setMe} onLogout={leave} /> : !checking && <Login onLogin={login} />}
    </div>
  );
}

function Screens({ me, onChange, onLogout }: { me: User; onChange: (me: User) => void; onLogout: () => void }) {
  const [page = "", id, action] = useHash().split("/").slice(1);
  const home = !["rent", "register", "chats", "activity", "me", "items"].includes(page);
  const chatting = page === "chats" && id !== undefined;
  const hasTabs = home || (["chats", "activity", "me"].includes(page) && !chatting);
  const chats = useChatRooms(`${page}/${id}`);
  useEffect(connectChat, []); // 로그인한 동안 연결해 둡니다.

  return (
    <>
      {/* 홈과 대여하기는 숨기기만 해서, 상세 화면에서 돌아와도 검색 결과가 남아 있게 합니다. */}
      <ItemSearch me={me} view={home ? "home" : page === "rent" ? "list" : null} />
      {page === "register" && <ItemForm me={me} />}
      {page === "chats" && !chatting && <ChatList {...chats} />}
      {chatting && <ItemScreens key={`${id}/${action}`} id={id} action="chat" askerId={Number(action)} me={me} />}
      {page === "activity" && <Activity path={id} me={me} />}
      {page === "me" && <MyPage me={me} onChange={onChange} onLogout={onLogout} />}
      {page === "items" && <ItemScreens key={id} id={id} action={action} me={me} />}
      {hasTabs && (
        <BottomTabs
          current={home ? "/" : `/${page}`}
          unread={(chats.rooms ?? []).reduce((sum, room) => sum + room.unread, 0)}
        />
      )}
    </>
  );
}

/** 채팅 목록을 새 메시지 알림이 올 때마다, 그리고 화면(page)을 옮길 때마다 새로 가져옵니다. */
function useChatRooms(page: string) {
  const [rooms, setRooms] = useState<ChatRoom[] | null>(null);
  const [error, setError] = useState("");
  const load = useCallback(
    () =>
      getChatRooms().then(
        (list) => {
          setRooms(list);
          setError("");
        },
        (e) => setError(errorText(e)),
      ),
    [page],
  );
  useChatUpdates(load, 5000);
  return { rooms, error };
}

/** askerId 는 채팅 목록에서 들어왔을 때만 있습니다. */
function ItemScreens(props: { id: string; action: string | undefined; askerId?: number; me: User }) {
  const { id, action, askerId, me } = props;
  const [item, setItem] = useState<Item | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    call<Item>(`/api/items/${id}`).then(setItem, (e) => setError(errorText(e)));
  }, [id]);

  if (!item) {
    return (
      <div className="screen">
        <TopBar title={action === "chat" ? "채팅" : "물품 상세"} back={askerId ? "/chats" : "/rent"} />
        {error && <p className="empty">{error}</p>}
      </div>
    );
  }
  if (action === "chat") {
    return <Chat item={item} me={me} askerId={askerId ?? me.id} back={askerId ? "/chats" : `/items/${id}`} />;
  }
  return <ItemDetail item={item} me={me} renting={action === "rent"} />;
}

function useHash(): string {
  const [hash, setHash] = useState(window.location.hash);
  useEffect(() => {
    const update = () => setHash(window.location.hash);
    window.addEventListener("hashchange", update);
    return () => window.removeEventListener("hashchange", update);
  }, []);
  return hash;
}

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
