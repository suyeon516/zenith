import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { ItemForm } from "./ItemForm";
import "./demo.css";

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <ItemForm />
  </StrictMode>,
);
