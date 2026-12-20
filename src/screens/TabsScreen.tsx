import { useOsdkObjects } from "@osdk/react";
import { ActionButton } from "@osdk/react-components/primitives";
import { Button, Card, Container, Heading, Stack, Status } from "@awai/ui/react";
import { BrowserTab, BrowsingSession, closeBrowsingSession, createBrowsingSession } from "@burauza/osdk";
import { ScreenStateView, stateFromError, type ScreenState } from "../ui/ScreenState.js";
import { newId, nowIso, useRunAction } from "../ui/useRunAction.js";

export interface TabsScreenProps { forcedState?: ScreenState }

export function TabsScreen({ forcedState }: TabsScreenProps) {
  if (forcedState) return <ScreenStateView state={forcedState} title="タブ" />;
  return <TabsWorkspace />;
}

function TabsWorkspace() {
  const sessions = useOsdkObjects(BrowsingSession, { orderBy: { startedAt: "desc" }, pageSize: 50 });
  const tabs = useOsdkObjects(BrowserTab, { orderBy: { openedAt: "asc" }, pageSize: 200 });
  const state: ScreenState | "ready" = sessions.isLoading || tabs.isLoading ? "loading" : sessions.error || tabs.error ? stateFromError(sessions.error ?? tabs.error) : "ready";
  const create = useRunAction(createBrowsingSession);
  const close = useRunAction(closeBrowsingSession);
  if (state !== "ready") return <ScreenStateView state={state} title="タブ" />;
  const rows = sessions.data ?? [];
  const tabRows = tabs.data ?? [];
  async function startSession() {
    const sessionId = newId("session");
    await create.run({ sessionId, startedAt: nowIso(), endedAt: nowIso(), isActive: true, egressPermitted: false, executionMode: "VALIDATE_AND_EXECUTE", validationDigest: "local", governanceStatus: "recorded", createdAt: nowIso() }, "新しい閲覧セッションを始めました。");
  }
  async function endSession(sessionId: string) {
    await close.run({ sessionId, startedAt: nowIso(), endedAt: nowIso(), isActive: false, egressPermitted: false, executionMode: "VALIDATE_AND_EXECUTE", validationDigest: "local", governanceStatus: "recorded", createdAt: nowIso() }, "閲覧セッションを閉じました。");
  }
  return (
    <Container className="app-shell awai-native-host" data-state="ready">
      <Stack>
        <Heading level={1}>タブ</Heading>
        <Status>{rows.length}件のセッションと{tabRows.length}件のタブがあります。</Status>
        <div className="app-row">
          <ActionButton variant="primary" onClick={() => void startSession()} disabled={create.isPending}>新しいセッション</ActionButton>
          <Button variant="text" onClick={() => void sessions.refetch()}>再読み込み</Button>
        </div>
        <ul className="app-list" aria-label="閲覧セッション">
          {rows.length === 0 ? <li className="awai-caption awai-muted">閲覧セッションはまだありません。</li> : null}
          {rows.map((session) => (
            <li key={session.sessionId}>
              <Card>
                <Heading level={2}>{session.sessionId}</Heading>
                <p className="awai-caption awai-muted">{session.isActive ? "使用中" : "終了"} · {session.startedAt ?? "開始時刻 未確認"}</p>
                {session.isActive ? <Button variant="text" onClick={() => void endSession(session.sessionId)}>閉じる</Button> : null}
              </Card>
            </li>
          ))}
        </ul>
        <ul className="app-list" aria-label="タブ">
          {tabRows.map((tab) => (
            <li key={tab.tabId}>
              <Card>
                <strong>{tab.title || tab.currentUrl || tab.tabId}</strong>
                <span className="awai-caption awai-muted">{tab.currentUrl ?? "URL 未確認"}</span>
              </Card>
            </li>
          ))}
        </ul>
      </Stack>
    </Container>
  );
}
