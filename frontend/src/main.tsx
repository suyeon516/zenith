import { StrictMode, useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import { Activity } from "./Activity";
import { call, errorText, hasToken, logout, setOnExpired, type Item, type User } from "./backend";
import { Chat, ChatTab } from "./Chat";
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
      {me ? <Screens key={me.id} me={me} onLogout={leave} /> : !checking && <Login onLogin={login} />}
    </div>
  );
}

function Screens({ me, onLogout }: { me: User; onLogout: () => void }) {
  const [page = "", id, action] = useHash().split("/").slice(1);
  const home = !["rent", "register", "chat", "activity", "me", "items"].includes(page);
  const hasTabs = home || ["chat", "activity", "me"].includes(page);

  return (
    <>
      {/* 홈과 대여하기는 숨기기만 해서, 상세 화면에서 돌아와도 검색 결과가 남아 있게 합니다. */}
      <ItemSearch me={me} view={home ? "home" : page === "rent" ? "list" : null} />
      {page === "register" && <ItemForm me={me} />}
      {page === "chat" && <ChatTab />}
      {page === "activity" && <Activity path={id} me={me} />}
      {page === "me" && <MyPage me={me} onLogout={onLogout} />}
      {page === "items" && <ItemScreens key={id} id={id} action={action} me={me} />}
      {hasTabs && <BottomTabs current={home ? "/" : `/${page}`} />}
    </>
  );
}

function ItemScreens({ id, action, me }: { id: string; action: string | undefined; me: User }) {
  const [item, setItem] = useState<Item | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    call<Item>(`/api/items/${id}`).then(setItem, (e) => setError(errorText(e)));
  }, [id]);

  if (!item) {
    return (
      <div className="screen">
        <TopBar title="물품 상세" back="/" />
        {error && <p className="empty">{error}</p>}
      </div>
    );
  }
  if (action === "chat") return <Chat item={item} me={me} />;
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
