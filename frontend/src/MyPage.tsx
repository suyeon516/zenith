import { useCallback, useEffect, useState, type FormEvent } from "react";
import { call, errorText, updateProfile, type User } from "./backend";
import { Icon } from "./icons";
import { Sheet, TopBar } from "./ui";

/** 대여 신청은 학생만 할 수 있어서 기관 담당자에게는 '신청한 대여'가 없습니다. */
const MENUS = [
  { label: "등록한 물품", path: "/activity/items", api: "/api/items/me" },
  { label: "신청한 대여", path: "/activity/sent", api: "/api/rentals/me", studentOnly: true },
  { label: "받은 신청", path: "/activity/received", api: "/api/rentals/received" },
];

interface Props {
  me: User;
  onChange: (me: User) => void;
  onLogout: () => void;
}

export function MyPage({ me, onChange, onLogout }: Props) {
  const [editing, setEditing] = useState(false);
  const closeEdit = useCallback(() => setEditing(false), []);
  const menus = MENUS.filter((menu) => me.role === "STUDENT" || !menu.studentOnly);
  const [counts, setCounts] = useState<number[]>([]);
  const [error, setError] = useState("");

  useEffect(() => {
    Promise.all(menus.map((menu) => call<unknown[]>(menu.api).then((list) => list.length))).then(setCounts, (e) =>
      setError(errorText(e)),
    );
  }, []);

  return (
    <>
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
          {me.role === "STUDENT" && (
            <button type="button" className="button button--plain" onClick={() => setEditing(true)}>
              프로필 수정
            </button>
          )}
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
      {editing && <ProfileSheet me={me} onChange={onChange} onClose={closeEdit} />}
    </>
  );
}

function ProfileSheet({ me, onChange, onClose }: Pick<Props, "me" | "onChange"> & { onClose: () => void }) {
  const [nickname, setNickname] = useState(me.nickname);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");

  async function submit(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError("");
    try {
      onChange(await updateProfile({ nickname: nickname.trim() }));
      onClose();
    } catch (err) {
      setError(errorText(err));
      setSaving(false);
    }
  }

  return (
    <Sheet title="프로필 수정" onClose={onClose}>
      <form className="stack" onSubmit={submit}>
        <label className="field">
          <span>닉네임</span>
          <input required maxLength={20} value={nickname} onChange={(e) => setNickname(e.target.value)} />
        </label>
        <p className="note">
          {me.realName
            ? `물품을 올릴 때는 닉네임과 실명 중에 고를 수 있고, 빌릴 때는 도난을 막기 위해 물품 주인에게 항상 실명(${me.realName})이 보입니다. 실명은 학교 포털에서 가져오며 바꿀 수 없습니다.`
            : "아직 실명이 확인되지 않아 물품을 빌릴 수 없습니다. 학교 포털로 다시 로그인해 주세요."}
        </p>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <button className="button" disabled={saving}>
          {saving ? "저장 중…" : "저장"}
        </button>
      </form>
    </Sheet>
  );
}
