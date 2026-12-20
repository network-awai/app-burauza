import { useOsdkObjects } from "@osdk/react";
import { useMemo, useState } from "react";
import { ActionButton, SkeletonBar } from "@osdk/react-components/primitives";
import { Button, Card, Container, Heading, Stack, Status } from "@awai/ui/react";
import { BrowsingHistoryEntry, clearBrowsingHistory } from "@burauza/osdk";
import { hostOfUrl } from "../osdk/url.js";
import { ScreenStateView, STATE_COPY, stateFromError, type ScreenState } from "../ui/ScreenState.js";
import { useRunAction, newId, nowIso } from "../ui/useRunAction.js";

export interface HistoryScreenProps { forcedState?: ScreenState }
export const CLEAR_RANGES = [["all", "すべての期間"], ["7", "7日より前"], ["30", "30日より前"]] as const;

export function HistoryScreen({ forcedState }: HistoryScreenProps) {
  if (forcedState) return <ScreenStateView state={forcedState} title="履歴" />;
  return <HistoryWorkspace />;
}

function HistoryWorkspace() {
  const { data, isLoading, error, refetch } = useOsdkObjects(BrowsingHistoryEntry, { orderBy: { visitedAt: "desc" }, pageSize: 200 });
  const [range, setRange] = useState<string>("all");
  const [mode, setMode] = useState<"date" | "site">("date");
  const state: ScreenState | "ready" = isLoading ? "loading" : error ? stateFromError(error) : "ready";
  const rows = useMemo(() => data ?? [], [data]);
  const clear = useRunAction(clearBrowsingHistory);
  const sites = useMemo(() => [...new Set(rows.map((row) => hostOfUrl(row.url ?? "")).filter((site): site is string => Boolean(site)))].sort(), [rows]);
  if (state !== "ready") return <ScreenStateView state={state} title="履歴" />;
  async function clearAll() {
    const latest = rows[0];
    if (!latest) return;
    await clear.run({
      historyEntryId: newId("history-clear"),
      url: latest.url ?? "awai://cleared",
      visitedAt: nowIso(),
      visitDurationSeconds: 0,
      egressPermitted: false,
      executionMode: "VALIDATE_AND_EXECUTE",
      validationDigest: "local",
      governanceStatus: "recorded",
      createdAt: nowIso(),
    }, "閲覧データを削除しました。");
  }
  return (
    <Container className="app-shell awai-native-host" data-state="ready">
      <Stack>
        <Heading level={1}>履歴</Heading>
        <Status>{rows.length}件の履歴があります。</Status>
        <div className="app-row" role="group" aria-label="並べ方">
          <Button variant={mode === "date" ? "primary" : "tonal"} aria-pressed={mode === "date"} onClick={() => setMode("date")}>日付ごと</Button>
          <Button variant={mode === "site" ? "primary" : "tonal"} aria-pressed={mode === "site"} onClick={() => setMode("site")}>サイトごと</Button>
          <ActionButton variant="primary" onClick={() => void clearAll()} disabled={clear.isPending}>閲覧データを削除</ActionButton>
          <Button variant="text" onClick={() => void refetch()}>再読み込み</Button>
        </div>
        {mode === "site" ? <p className="awai-caption awai-muted">サイト: {sites.join("、") || "未確認"}</p> : null}
        {rows.length === 0 ? <Card><p>{STATE_COPY.empty.title}</p></Card> : (
          <ul className="app-list" aria-label="履歴">
            {rows.map((entry) => (
              <li key={entry.historyEntryId} className="app-history-row">
                <Card>
                  <strong>{entry.url ?? "URL 未確認"}</strong>
                  <span className="awai-caption awai-muted">{entry.visitedAt ?? "時刻 未確認"} · {hostOfUrl(entry.url ?? "") ?? "サイト 未確認"}</span>
                </Card>
              </li>
            ))}
          </ul>
        )}
        <div className="app-row">
          {CLEAR_RANGES.map(([value, label]) => <Button key={value} variant="text" aria-pressed={range === value} onClick={() => setRange(value)}>{label}</Button>)}
        </div>
      </Stack>
    </Container>
  );
}
