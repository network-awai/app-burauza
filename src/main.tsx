import "@osdk/react-components/styles.css";
import "@awai/ui/style.css";
import "../vendor/awai-ui/kotoba-client-consent.css";
import "./styles/app.css";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { App } from "./App.js";
import { LocalOsdkEngine } from "./osdk/generatedEngine.js";
const root = document.getElementById("root"); if (!root) throw new Error("Missing #root mount point"); document.documentElement.classList.add("awai-ui");
const engine = new LocalOsdkEngine({ storage: globalThis.localStorage, storageKey: "network.awai.burauza.react.v1" });
createRoot(root).render(<StrictMode><App client={engine.createOsdkClient()} engine={engine} /></StrictMode>);

