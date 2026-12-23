import { useEffect } from "react";
import { API_URL, getToken } from "./backend";

/** 이 간격으로 토큰을 보내고, 다음 차례까지 답이 없으면 끊긴 것으로 봅니다. */
const CHECK_MS = 20_000;
/** 연결되어 있어도 혹시 놓친 알림이 있을까 봐 가끔 한 번 더 확인합니다. */
const SAFETY_MS = 30_000;

let connected = false;
const listeners = new Set<() => void>();
const tellAll = () => listeners.forEach((run) => run());

/** 새 메시지 알림을 받는 웹소켓을 엽니다. 끊기면 알아서 다시 연결합니다. 돌려받은 함수를 부르면 닫습니다. */
export function connectChat(): () => void {
  let socket: WebSocket;
  let timer = 0;
  let answered = true;
  let failures = 0;

  function open() {
    socket = new WebSocket(`${API_URL.replace(/^http/, "ws")}/ws/chat`);
    answered = true;
    socket.onopen = check;
    socket.onmessage = ({ data }) => {
      if (data === "ok") {
        answered = true;
        if (connected) return;
        connected = true;
        failures = 0;
      }
      tellAll(); // 새 메시지가 왔거나 방금 연결되었습니다.
    };
    socket.onclose = reconnect;
  }

  function check() {
    if (!answered) return reconnect(); // 와이파이가 바뀌면 끊겼다는 신호 없이 조용히 끊기기도 합니다.
    answered = false;
    socket.send(getToken() ?? "");
    timer = window.setTimeout(check, CHECK_MS);
  }

  function reconnect() {
    const lost = connected;
    close();
    if (lost) tellAll(); // 다시 연결될 때까지는 몇 초마다 확인하는 방식으로 돌아갑니다.
    timer = window.setTimeout(open, Math.min(1000 * 2 ** failures++, 10_000));
  }

  function close() {
    window.clearTimeout(timer);
    socket.onopen = socket.onmessage = socket.onclose = null;
    socket.close();
    connected = false;
  }

  open();
  return close;
}

/**
 * load 를 바로 한 번, 그 뒤로는 새 메시지 알림이 올 때마다 실행합니다.
 * 웹소켓이 끊겨 있는 동안에는 ms 마다 실행합니다. 다른 탭을 보는 동안에는 쉬고, 돌아오면 바로 실행합니다.
 */
export function useChatUpdates(load: () => Promise<void>, ms: number) {
  useEffect(() => {
    let timer = 0;
    let first = true;
    let loading = false;
    let again = false;
    let stopped = false;

    async function run() {
      again = true;
      if (loading) return; // 불러오는 중에 온 알림은 끝난 뒤에 한 번 더 불러옵니다.
      loading = true;
      window.clearTimeout(timer);
      while (again && !stopped) {
        again = false;
        if (first || !document.hidden) await load();
        first = false;
      }
      loading = false;
      if (!stopped) timer = window.setTimeout(run, connected ? SAFETY_MS : ms);
    }

    void run();
    listeners.add(run);
    document.addEventListener("visibilitychange", run);
    return () => {
      stopped = true;
      window.clearTimeout(timer);
      listeners.delete(run);
      document.removeEventListener("visibilitychange", run);
    };
  }, [load, ms]);
}
