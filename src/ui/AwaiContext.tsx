import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from "react";
import type { ShellHost } from "../osdk/shell.js";
import { openResultMessage, type OpenTarget } from "../osdk/shell.js";
import type { LocalOntologyEngine } from "../osdk/engine.js";

export interface AwaiContextValue {
  readonly engine: LocalOntologyEngine;
  readonly shell: ShellHost;
  readonly status: string;
  setStatus(message: string): void;
  openApp(target: OpenTarget): Promise<void>;
}

const Ctx = createContext<AwaiContextValue | null>(null);

export function useAwai(): AwaiContextValue {
  const value = useContext(Ctx);
  if (!value) throw new Error("AwaiProvider is missing");
  return value;
}

export function AwaiProvider({ engine, shell, children }: { engine: LocalOntologyEngine; shell: ShellHost; children: ReactNode }) {
  const [status, setStatus] = useState("");
  const openApp = useCallback(async (target: OpenTarget) => {
    const result = await shell.openApp(target);
    setStatus(openResultMessage(result, target.app));
  }, [shell]);
  const value = useMemo<AwaiContextValue>(() => ({ engine, shell, status, setStatus, openApp }), [engine, shell, status, openApp]);
  return (
    <Ctx.Provider value={value}>
      {children}
      <p className="awai-status app-status" role="status" aria-live="polite">{status}</p>
    </Ctx.Provider>
  );
}
