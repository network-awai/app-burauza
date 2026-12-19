import { useMemo, useState } from "react";
import { useOsdkObjects } from "@osdk/react";
import { ActionButton, Dialog, SkeletonBar } from "@osdk/react-components/primitives";
import { Button, Card, Container, Field, Heading, Navigation, SearchField, Stack, Status } from "@awai/ui/react";
import { BrowserTab, createBookmarkFolder } from "@burauza/osdk";
import { useAction, useAwai, newId, nowIso } from "./awai-osdk/osdk.js";

export type ScreenState = "loading" | "empty" | "denied" | "error" | "stale" | "unknown";
export interface BurauzaScreenProps { forcedState?: ScreenState }
const COPY: Record<ScreenState, { title: string; detail: string }> = {
  loading: { title: "ブラウザを読み込んでいます。", detail: "読み込みが終わるまで、値は表示しません。" },
  empty: { title: "ブラウザはまだありません。", detail: "最初の項目を作ると、ここに表示されます。" },
  denied: { title: "ブラウザを表示できません。", detail: "この端末では、ブラウザを見る許可がありません。" },
  error: { title: "ブラウザを読み込めませんでした。", detail: "通信をやり直してください。" },
  stale: { title: "ブラウザが古い可能性があります。", detail: "読み込み済みの内容は残していますが、最新とは確認できません。" },
  unknown: { title: "ブラウザの状態を確認できません。", detail: "値が未確認のため、件数や内容を表示しません。" },
};
const stateFromError = (error: unknown): ScreenState => {
  const status = (error as { status?: number; code?: string } | null)?.status;
  const code = (error as { code?: string } | null)?.code;
  if (status === 401 || status === 403 || code === "PERMISSION_DENIED" || code === "DENIED") return "denied";
  if (status === 503 || status === 504 || code === "STALE") return "stale";
  if (status === 502 || code === "UNKNOWN") return "unknown";
  return "error";
};
const actionParams = (params: Record<string, unknown>) => ({ ...params, egressPermitted: false, executionMode: "VALIDATE_AND_EXECUTE", validationDigest: "governed", governanceStatus: "recorded" });

export function BurauzaScreen({ forcedState }: BurauzaScreenProps) { return forcedState ? <StateView state={forcedState} /> : <Workspace />; }
function StateView({ state }: { state: ScreenState }) {
  const copy = COPY[state];
  return <Container className="burauzascreen-shell awai-native-host" data-state={state}><Stack><Heading level={1}>ブラウザ</Heading><Status>{state}</Status><Card><Heading level={2}>{copy.title}</Heading><p>{copy.detail}</p>{state === "loading" ? <SkeletonBar width="72%" height={16} /> : null}{state === "error" ? <Button onClick={() => window.location.reload()}>再読み込み</Button> : null}</Card></Stack></Container>;
}
function Workspace() {
  const { me } = useAwai();
  const [query, setQuery] = useState("");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);
  const { data, isLoading, error, refetch } = useOsdkObjects(BrowserTab, { pageSize: 200 });
  const state: ScreenState | "ready" = isLoading ? "loading" : error ? stateFromError(error) : data && data.length === 0 ? "empty" : "ready";
  const rows = useMemo(() => (data ?? []).filter((row) => !query.trim() || String(row.title ?? "").toLowerCase().includes(query.trim().toLowerCase())), [data, query]);
  const selected = rows.find((row) => row.tabId === selectedId) ?? rows[0];
  const create = useAction(createBookmarkFolder);
  async function createItem() {
    const params: Record<string, unknown> = { tabId: newId("item"), title: "新しいタブ", currentUrl: "awai://newtab", isPinned: false, openedAt: nowIso(), createdAt: nowIso(), updatedAt: nowIso() };
    await create.run(actionParams(params), "新しいフォルダを作成しました。");
    setCreating(false);
  }
  return <Container className="burauzascreen-shell awai-native-host" data-state={state}><Stack><Heading level={1}>ブラウザ</Heading><Status>{state}</Status>{state === "empty" ? <Card><Heading level={2}>{COPY.empty.title}</Heading><p>{COPY.empty.detail}</p><ActionButton variant="primary" onClick={() => setCreating(true)}>新しいフォルダ</ActionButton></Card> : null}{state === "stale" || state === "unknown" ? <Card><p>{COPY[state].detail}</p><Button onClick={() => void refetch()}>再読み込み</Button></Card> : null}<SearchField id="app-search" label="タブを検索" value={query} onInput={(event) => setQuery((event.target as HTMLInputElement).value)} /><div className="app-toolbar"><ActionButton variant="primary" onClick={() => setCreating(true)} disabled={create.isPending}>新しいフォルダ</ActionButton><Button variant="text" onClick={() => void refetch()}>再読み込み</Button></div><div className="app-layout"><Card className="app-list"><Heading level={2}>タブ一覧</Heading>{state === "loading" ? <SkeletonBar width="100%" height={20} /> : null}<ul>{rows.map((row) => <li key={row.tabId}><button type="button" aria-current={row.tabId === selected?.tabId ? "page" : undefined} onClick={() => setSelectedId(row.tabId)}><strong>{String(row.title ?? "未確認")}</strong><span>{String(row.currentUrl ?? "未確認")}</span></button></li>)}</ul></Card><Card className="app-detail"><Heading level={2}>タブの詳細</Heading>{selected ? <><p>{String(selected.title ?? "未確認")}</p><p>URL: {String(selected.currentUrl ?? "未確認")}</p><p>状態: {String((selected as Record<string, unknown>).status ?? (selected as Record<string, unknown>).governanceStatus ?? "unknown")}</p></> : <p>一覧から項目を選んでください。</p>}</Card></div></Stack><Dialog isOpen={creating} onOpenChange={setCreating} title="新しいフォルダ" footer={<Button onClick={() => setCreating(false)}>閉じる</Button>}><Stack><Field id="item-title" label="ブラウザの名前"><input id="item-title" value={query} onChange={(event) => setQuery(event.target.value)} /></Field><ActionButton variant="primary" onClick={() => void createItem()} disabled={create.isPending}>ブックマークを保存</ActionButton></Stack></Dialog><Navigation label="ブラウザの画面" current="home" items={[{ id: "home", label: "ブラウザ", href: "#home" }]} /></Container>;
}

