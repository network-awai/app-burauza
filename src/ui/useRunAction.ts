import type { ActionDefinition } from "@osdk/client";
import { useOsdkAction } from "@osdk/react";
import { useCallback } from "react";
import { useAwai } from "./AwaiContext.js";

export interface RunResult { readonly ok: boolean; readonly message?: string }

export function useRunAction(definition: Parameters<typeof useOsdkAction>[0]) {
  const action = useOsdkAction(definition);
  const { setStatus } = useAwai();
  const run = useCallback(async (params: Record<string, unknown>, success: string): Promise<RunResult> => {
    try {
      const validation = await action.validateAction(params as never);
      if (!validation || (validation as { result?: string }).result !== "VALID") {
        const message = (validation as { submissionCriteria?: Array<{ configuredFailureMessage?: string }> } | undefined)?.submissionCriteria?.find((item) => item.configuredFailureMessage)?.configuredFailureMessage ?? "入力を確かめてください。";
        setStatus(message);
        return { ok: false, message };
      }
      await action.applyAction(params as never);
      setStatus(success);
      return { ok: true };
    } catch (error) {
      const message = (error as { validation?: { submissionCriteria?: Array<{ configuredFailureMessage?: string }> } }).validation?.submissionCriteria?.find((item) => item.configuredFailureMessage)?.configuredFailureMessage ?? "操作できませんでした。";
      setStatus(message);
      return { ok: false, message };
    }
  }, [action, setStatus]);
  return { run, isPending: action.isPending };
}

export const newId = (prefix: string) => `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`;
export const nowIso = () => new Date().toISOString();
