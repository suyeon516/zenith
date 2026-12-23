/** 백엔드 호출. 규격은 백엔드 담당자의 「CampusLoop API 명세」를 따릅니다. */

export const API_URL: string = import.meta.env.VITE_API_URL ?? "http://localhost:8080";

let token: string | null = null;

export async function call<T>(path: string, init: RequestInit = {}): Promise<T> {
  const res = await fetch(API_URL + path, init).catch(() => {
    throw new Error("백엔드 서버에 연결할 수 없습니다.");
  });
  const data = await res.json().catch(() => null);
  if (res.status === 401) token = null; // 서버가 재시작되면 토큰이 사라집니다. 다음 시도에서 다시 로그인합니다.
  if (!res.ok) throw new Error(data?.message ?? "요청을 처리하지 못했습니다.");
  return data as T;
}

/** 로그인 화면이 없는 예시라서 첫 번째 학생 계정으로 자동 로그인합니다. 실제 화면에서는 지우세요. */
async function demoLogin(): Promise<string> {
  const users = await call<{ id: number; role: string }[]>("/api/auth/demo-users");
  const student = users.find((u) => u.role === "STUDENT");
  if (!student) throw new Error("학생 데모 계정이 없습니다.");
  const login = await call<{ token: string }>("/api/auth/demo-login", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ userId: student.id }),
  });
  return login.token;
}

export async function post<T>(path: string, body: FormData | object): Promise<T> {
  token ??= await demoLogin();
  const isFile = body instanceof FormData;
  return call<T>(path, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, ...(isFile ? {} : { "Content-Type": "application/json" }) },
    body: isFile ? body : JSON.stringify(body),
  });
}
