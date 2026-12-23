import { useState, type FormEvent } from "react";
import { errorText, portalLogin, type User } from "./backend";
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
      {role === "STUDENT" && <StudentLogin onLogin={onLogin} onClose={() => setRole(null)} />}
      {role === "INSTITUTION" && (
        <Sheet title="기관 담당자 로그인" onClose={() => setRole(null)}>
          <p className="note">기관 담당자 로그인은 아직 준비 중입니다.</p>
        </Sheet>
      )}
    </main>
  );
}

function StudentLogin({ onLogin, onClose }: { onLogin: (user: User) => void; onClose: () => void }) {
  const [studentNo, setStudentNo] = useState("");
  const [password, setPassword] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError("");
    try {
      onLogin(await portalLogin(studentNo.trim(), password));
    } catch (e) {
      setPassword("");
      setError(errorText(e));
      setBusy(false);
    }
  }

  return (
    <Sheet title="학생 로그인" onClose={onClose}>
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
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
    </Sheet>
  );
}
