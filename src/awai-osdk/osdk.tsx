// React glue between the generated OSDK client and the on-device adapter.
// Screens use public @osdk/react hooks; this file only owns provider context and
// the VALIDATE_ONLY -> VALIDATE_AND_EXECUTE action helper.
import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from "react";
import type { Client } from "@osdk/client";
import { OsdkProvider, useOsdkAction } from "@osdk/react";
import type { LocalOsdkEngine } from "../osdk/generatedEngine.js";
export interface AwaiContextValue { engine: LocalOsdkEngine; me: string; notify: (text: string) => void }
const AwaiContext = createContext<AwaiContextValue | null>(null);
export function useAwai(): AwaiContextValue { const value = useContext(AwaiContext); if (!value) throw new Error("AwaiProvider missing"); return value; }
export function AwaiProvider(props: { client: Client; engine: LocalOsdkEngine; me: string; children: ReactNode }) {
  const [notice, setNotice] = useState("");
  const value = useMemo<AwaiContextValue>(() => ({ engine: props.engine, me: props.me, notify: setNotice }), [props.engine, props.me]);
  return <OsdkProvider client={props.client}><AwaiContext.Provider value={value}>{props.children}<p className="awai-status kit-toast" role="status" aria-live="polite">{notice}</p></AwaiContext.Provider></OsdkProvider>;
}
export function useAction(def: Parameters<typeof useOsdkAction>[0]) {
  const { notify } = useAwai();
  const action = useOsdkAction(def);
  const run = useCallback(async (params: Record<string, unknown>, done?: string): Promise<boolean> => {
    try {
      const validation = await action.validateAction(params as never);
      if (!validation || (validation as { result?: string }).result !== "VALID") throw new Error("VALIDATE_ONLY did not return a VALID receipt");
      await action.applyAction(params as never);
      if (done) notify(done);
      return true;
    } catch (error) {
      const message = (error as { validation?: { submissionCriteria?: Array<{ configuredFailureMessage?: string }> } })?.validation?.submissionCriteria?.find((item) => item.configuredFailureMessage)?.configuredFailureMessage;
      notify(message ?? "操作を完了できませんでした。もう一度お試しください。");
      return false;
    }
  }, [action, notify]);
  return { run, isPending: action.isPending };
}
export function newId(prefix: string): string { const bytes = new Uint8Array(12); crypto.getRandomValues(bytes); return `${prefix}-${Array.from(bytes, (value) => "abcdefghijklmnopqrstuvwxyz"[value % 26]).join("")}`; }
export const nowIso = () => new Date().toISOString();

