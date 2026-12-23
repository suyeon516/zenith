import { useEffect, useState, type FormEvent } from "react";
import { call, demoLogin, errorText, portalLogin, type User } from "./backend";
import { Icon } from "./icons";
import { Sheet } from "./ui";

type Role = User["role"];

export function Login({ onLogin }: { onLogin: (user: User) => void }) {
  const [role, setRole] = useState<Role | null>(null);

  return (
    <main className="login">
      <div className="login__intro">
        <div className="login__logo">
          <Icon name="loop" size={44} />
        </div>
        <h1>CampusLoop</h1>
        <p>
          구매하기 전에,
          <br />
          CampusLoop에서 먼저 찾아보세요.
        </p>
      </div>
      <div className="login__buttons">
        <button type="button" className="button" onClick={() => setRole("STUDENT")}>
          학생으로 시작
        </button>
        <button type="button" className="button button--plain" onClick={() => setRole("INSTITUTION")}>
          기관 담당자로 시작
        </button>
      </div>
      {role && <LoginSheet role={role} onLogin={onLogin} onClose={() => setRole(null)} />}
    </main>
  );
}

function LoginSheet({ role, onLogin, onClose }: { role: Role; onLogin: (user: User) => void; onClose: () => void }) {
  const [users, setUsers] = useState<User[]>([]);
  const [studentNo, setStudentNo] = useState("");
  const [password, setPassword] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    call<User[]>("/api/auth/demo-users").then(setUsers, (e) => setError(errorText(e)));
  }, []);

  async function run(login: () => Promise<User>) {
    setBusy(true);
    setError("");
    try {
      onLogin(await login());
    } catch (e) {
      setPassword("");
      setError(errorText(e));
      setBusy(false);
    }
  }

  function submit(e: FormEvent) {
    e.preventDefault();
    void run(() => portalLogin(studentNo.trim(), password));
  }

  return (
    <Sheet title={role === "STUDENT" ? "학생 로그인" : "기관 담당자 로그인"} onClose={onClose}>
      {role === "STUDENT" && (
        <form className="stack" onSubmit={submit}>
          <label className="field">
            <span>학번</span>
            <input
              required
              maxLength={50}
              inputMode="numeric"
              autoComplete="username"
              value={studentNo}
              onChange={(e) => setStudentNo(e.target.value)}
            />
          </label>
          <label className="field">
            <span>포털 비밀번호</span>
            <input
              required
              type="password"
              maxLength={100}
              autoComplete="current-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </label>
          <button className="button" disabled={busy}>
            {busy ? "로그인 중…" : "학교 포털로 로그인"}
          </button>
        </form>
      )}
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <div className="stack">
        <p className="note">데모 계정으로 시작</p>
        <div className="menu">
          {users
            .filter((user) => user.role === role)
            .map((user) => (
              <button key={user.id} type="button" disabled={busy} onClick={() => run(() => demoLogin(user.id))}>
                <span>{user.nickname}</span>
                <Icon name="next" />
              </button>
            ))}
        </div>
      </div>
    </Sheet>
  );
}
