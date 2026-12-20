import "@osdk/react-components/styles.css";
import "@awai/ui/style.css";
import "../vendor/awai-ui/kotoba-client-consent.css";
import "./styles/app.css";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { App } from "./App.js";
import { createBurauzaEngine } from "./osdk/engine.js";
import { createShellHost } from "./osdk/shell.js";

const root = document.getElementById("root");
if (!root) throw new Error("Missing #root");
document.documentElement.classList.add("awai-ui");
const engine = createBurauzaEngine({ storage: globalThis.localStorage });
createRoot(root).render(
  <StrictMode>
    <App client={engine.createClient()} engine={engine} shell={createShellHost()} />
  </StrictMode>,
);
