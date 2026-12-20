import { useOsdkObjects } from "@osdk/react";
import { ActionButton } from "@osdk/react-components/primitives";
import { Button, Card, Container, Heading, Stack, Status } from "@awai/ui/react";
import { BookmarkFolder, createBookmarkFolder } from "@burauza/osdk";
import { ScreenStateView, stateFromError, type ScreenState } from "../ui/ScreenState.js";
import { newId, nowIso, useRunAction } from "../ui/useRunAction.js";

export interface SettingsScreenProps { forcedState?: ScreenState }

export function SettingsScreen({ forcedState }: SettingsScreenProps) {
  if (forcedState) return <ScreenStateView state={forcedState} title="設定" />;
  return <SettingsWorkspace />;
}

function SettingsWorkspace() {
  const folders = useOsdkObjects(BookmarkFolder, { orderBy: { depth: "asc" }, pageSize: 100 });
  const state: ScreenState | "ready" = folders.isLoading ? "loading" : folders.error ? stateFromError(folders.error) : "ready";
  const create = useRunAction(createBookmarkFolder);
  if (state !== "ready") return <ScreenStateView state={state} title="設定" />;
  const rows = folders.data ?? [];
  async function addFolder() {
    await create.run({ folderId: newId("folder"), name: "新しいフォルダ", depth: 0, isDefault: false, egressPermitted: false, executionMode: "VALIDATE_AND_EXECUTE", validationDigest: "local", governanceStatus: "recorded", createdAt: nowIso() }, "ブックマークフォルダを作りました。");
  }
  return (
    <Container className="app-shell awai-native-host" data-state="ready">
      <Stack>
        <Heading level={1}>設定</Heading>
        <Status>{rows.length}件のブックマークフォルダがあります。</Status>
        <div className="app-row">
          <ActionButton variant="primary" onClick={() => void addFolder()} disabled={create.isPending}>フォルダを作る</ActionButton>
          <Button variant="text" onClick={() => void folders.refetch()}>再読み込み</Button>
        </div>
        <Card>
          <Heading level={2}>ブックマークフォルダ</Heading>
          {rows.length === 0 ? <p className="awai-caption awai-muted">ブックマークフォルダはまだありません。</p> : null}
          <ul className="app-list">
            {rows.map((folder) => <li key={folder.folderId}><strong>{folder.name ?? folder.folderId}</strong><span className="awai-caption awai-muted"> · 深さ {folder.depth ?? "未確認"}</span></li>)}
          </ul>
        </Card>
        <Card>
          <Heading level={2}>この画面で未実装の設定</Heading>
          <p className="awai-caption awai-muted">プロフィール、サイト権限、同期の編集は現在の生成 SDK に操作がないため、この移行では表示だけにしています。</p>
        </Card>
      </Stack>
    </Container>
  );
}
