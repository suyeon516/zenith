import { useEffect, useState } from "react";
import { call, errorText, type User } from "./backend";
import { Icon } from "./icons";
import { TopBar } from "./ui";

/** 대여 신청은 학생만 할 수 있어서 기관 담당자에게는 '신청한 대여'가 없습니다. */
const MENUS = [
  { label: "등록한 물품", path: "/activity/items", api: "/api/items/me" },
  { label: "신청한 대여", path: "/activity/sent", api: "/api/rentals/me", studentOnly: true },
  { label: "받은 신청", path: "/activity/received", api: "/api/rentals/received" },
];

export function MyPage({ me, onLogout }: { me: User; onLogout: () => void }) {
  const menus = MENUS.filter((menu) => me.role === "STUDENT" || !menu.studentOnly);
  const [counts, setCounts] = useState<number[]>([]);
  const [error, setError] = useState("");

  useEffect(() => {
    Promise.all(menus.map((menu) => call<unknown[]>(menu.api).then((list) => list.length))).then(setCounts, (e) =>
      setError(errorText(e)),
    );
  }, []);

  return (
    <div className="screen">
      <TopBar title="마이페이지" />
      <div className="scroll my-page">
        <div className="profile">
          <div className="profile__photo">
            <Icon name="user" size={32} />
          </div>
          <div>
            <div className="profile__name">
              <h2>{me.nickname}</h2>
              <span className="badge">{me.role === "STUDENT" ? "학생" : "기관 담당자"}</span>
            </div>
            {me.email && <p className="note">{me.email}</p>}
          </div>
        </div>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <div className="menu">
          {menus.map((menu, i) => (
            <a key={menu.path} href={`#${menu.path}`}>
              <span>{menu.label}</span>
              <b>{counts[i]}</b>
              <Icon name="next" />
            </a>
          ))}
        </div>
        <button type="button" className="logout" onClick={onLogout}>
          로그아웃
        </button>
      </div>
    </div>
  );
}
