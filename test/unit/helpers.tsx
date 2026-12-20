import { render } from "@testing-library/react";
import { App } from "../../src/App.js";
import { createBurauzaEngine } from "../../src/osdk/engine.js";
import type { ShellHost } from "../../src/osdk/shell.js";

export function memoryStore() {
  const values = new Map<string, string>();
  return { getItem: (key: string) => values.get(key) ?? null, setItem: (key: string, value: string) => void values.set(key, value), values };
}

export function renderBurauza() {
  const storage = memoryStore();
  const engine = createBurauzaEngine({ storage });
  const shell: ShellHost = { native: false, openApp: async () => "unsupported", launchTarget: async () => null };
  return { ...render(<App client={engine.createClient()} engine={engine} shell={shell} />), engine, storage };
}
