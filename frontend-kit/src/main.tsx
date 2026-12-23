import { StrictMode, useState } from "react";
import { createRoot } from "react-dom/client";
import { ItemForm } from "./ItemForm";
import { ItemSearch } from "./ItemSearch";
import "./demo.css";

const SCREENS = { search: "물품 찾기", form: "물품 등록" };

function App() {
  const [screen, setScreen] = useState<keyof typeof SCREENS>("search");
  return (
    <>
      <nav className="demo-nav">
        {(Object.keys(SCREENS) as (keyof typeof SCREENS)[]).map((key) => (
          <button key={key} aria-current={screen === key ? "page" : undefined} onClick={() => setScreen(key)}>
            {SCREENS[key]}
          </button>
        ))}
      </nav>
      {screen === "search" ? <ItemSearch /> : <ItemForm />}
    </>
  );
}

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
