import "@osdk/react-components/styles.css";
import "@awai/ui/style.css";
import "../vendor/awai-ui/kotoba-client-consent.css";
import "./styles/app.css";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { App } from "./App.js";
import { createBurauzaEngine, type KeyValueStore } from "./osdk/engine.js";
import { createShellHost } from "./osdk/shell.js";

const root = document.getElementById("root");
if (!root) throw new Error("Missing #root");
document.documentElement.classList.add("awai-ui");
const mcp = Boolean((globalThis as { __BURAUZA_MCP__?: boolean }).__BURAUZA_MCP__);
async function bootstrap(storage: KeyValueStore): Promise<void> {
  const engine = createBurauzaEngine({ storage });
  createRoot(root!).render(
    <StrictMode>
      <App client={engine.createClient()} engine={engine} shell={createShellHost()} />
    </StrictMode>,
  );
}
if (!mcp) {
  await bootstrap(globalThis.localStorage);
} else {
  const pending = new Map<string, (message: { result?: unknown; error?: { message?: string } }) => void>();
  let nextId = 1;
  window.addEventListener("message", (event) => {
    if (event.source !== window.parent) return;
    const message = event.data as { jsonrpc?: string; id?: string; method?: string; result?: unknown; error?: { message?: string } };
    if (message?.jsonrpc === "2.0" && message.id && pending.has(message.id) && !message.method) {
      pending.get(message.id)?.(message);
      pending.delete(message.id);
    }
  });
  const rpc = (method: string, params: Record<string, unknown>) => new Promise<{ result?: unknown; error?: { message?: string } }>((resolve) => {
    const id = `view-${nextId++}`;
    pending.set(id, resolve);
    window.parent.postMessage({ jsonrpc: "2.0", id, method, params }, "*");
  });
  const tool = async (name: string, args: Record<string, unknown>) => {
    const response = await rpc("tools/call", { name, arguments: args });
    const result = response.result as { isError?: boolean; structuredContent?: unknown } | undefined;
    if (response.error || !result || result.isError) throw new Error(response.error?.message ?? "mcp-tool-failed");
    return result.structuredContent as { revision: number; data: Record<string, unknown> | null };
  };
  try {
    await rpc("ui/initialize", { appInfo: { name: "network.awai.burauza", version: "1" }, appCapabilities: {} });
    const first = await tool("burauza_get_state", {});
    let raw: string | null = first.revision === 0 ? null : JSON.stringify(first.data);
    let revision = first.revision;
    let chain = Promise.resolve();
    const storage: KeyValueStore = {
      getItem: () => raw,
      setItem: (_key, value) => {
        const before = raw;
        raw = value;
        const data = JSON.parse(value) as Record<string, unknown>;
        chain = chain.then(async () => {
          try {
            const saved = await tool("burauza_put_state", { expectedRevision: revision, data });
            revision = saved.revision;
          } catch (error) {
            raw = before;
            throw error;
          }
        }).catch(() => {});
      },
    };
    await bootstrap(storage);
  } catch {
    // A host that cannot serve the state read gets no writes and no partially hydrated screen.
  }
}
