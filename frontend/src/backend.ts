import type { Category, TradeType } from "./ai/aiClient";

/** 백엔드 호출. 규격은 백엔드 코드와 Swagger(http://localhost:8080/swagger-ui.html)를 따릅니다. */

export const API_URL: string = import.meta.env.VITE_API_URL ?? "http://localhost:8080";

export interface User {
  id: number;
  /** 포털로 로그인한 학생은 null 입니다. */
  email: string | null;
  nickname: string;
  role: "STUDENT" | "INSTITUTION";
}

export interface Item {
  id: number;
  sourceType: "SCHOOL" | "STUDENT";
  owner: { id: number; nickname: string };
  name: string;
  description: string | null;
  category: Category;
  tradeType: TradeType;
  price: number;
  imageUrl: string | null;
  location: string | null;
  availableFrom: string | null;
  availableTo: string | null;
  status: "AVAILABLE" | "PAUSED" | "CLOSED";
  totalQuantity: number;
  availableQuantity: number;
  rentable: boolean;
}

export type RentalStatus = "PENDING" | "RESERVED" | "RENTED" | "RETURNED" | "REJECTED" | "CANCELLED";
export type RentalAction = "approve" | "reject" | "start" | "return" | "cancel";

export interface Rental {
  id: number;
  status: RentalStatus;
  item: { id: number; name: string };
  owner: { id: number; nickname: string };
  borrower: { id: number; nickname: string };
  startDate: string;
  endDate: string;
}

// 새로고침해도 로그인이 유지되도록 토큰만 보관합니다. 비밀번호는 어디에도 저장하지 않습니다.
const TOKEN_KEY = "campusloop-token";
let token = sessionStorage.getItem(TOKEN_KEY);
let onExpired = () => {};

export const hasToken = () => token !== null;

function setToken(next: string | null) {
  token = next;
  if (next) sessionStorage.setItem(TOKEN_KEY, next);
  else sessionStorage.removeItem(TOKEN_KEY);
}

/** 로그인이 풀렸을 때(백엔드 재시작 등) 할 일을 정합니다. */
export function setOnExpired(handler: () => void) {
  onExpired = handler;
}

export async function call<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  if (token) headers.set("Authorization", `Bearer ${token}`);
  const res = await fetch(API_URL + path, { ...init, headers }).catch(() => {
    throw new Error("백엔드 서버에 연결할 수 없습니다. 서버가 켜져 있는지 확인해 주세요.");
  });
  const data = await res.json().catch(() => null);
  // 401 이라도 LOGIN_FAILED 는 학번이나 비밀번호가 틀린 것이라 메시지만 보여 줍니다.
  if (res.status === 401 && data?.code === "UNAUTHORIZED") {
    setToken(null);
    onExpired();
  }
  if (!res.ok) throw new Error(data?.message ?? "요청을 처리하지 못했습니다.");
  return data as T;
}

export function post<T>(path: string, body: FormData | object): Promise<T> {
  if (body instanceof FormData) return call<T>(path, { method: "POST", body });
  return call<T>(path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

async function login(path: string, body: object): Promise<User> {
  const result = await post<{ token: string; user: User }>(path, body);
  setToken(result.token);
  return result.user;
}

export const demoLogin = (userId: number) => login("/api/auth/demo-login", { userId });
export const portalLogin = (studentNo: string, password: string) =>
  login("/api/auth/portal-login", { studentNo, password });

export async function logout() {
  await call("/api/auth/logout", { method: "POST" }).catch(() => {}); // 서버가 꺼져 있어도 화면에서는 로그아웃합니다.
  setToken(null);
}

export const changeRental = (id: number, action: RentalAction) =>
  call<Rental>(`/api/rentals/${id}/${action}`, { method: "PATCH" });

export const errorText = (e: unknown) => (e instanceof Error ? e.message : "요청을 처리하지 못했습니다.");
