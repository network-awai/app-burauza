import { ActionButton, SkeletonBar } from "@osdk/react-components/primitives";
import { Card, Container, Heading, Stack, Status } from "@awai/ui/react";
import type { ReactNode } from "react";

export type ScreenState = "loading" | "empty" | "denied" | "error" | "stale" | "unknown";

export const STATE_COPY: Record<ScreenState, { title: string; detail: string }> = {
  loading: { title: "読み込んでいます。", detail: "読み込みが終わるまで、値は表示しません。" },
  empty: { title: "まだありません。", detail: "最初の項目を作ると、ここに表示されます。" },
  denied: { title: "表示できません。", detail: "この端末では、この内容を見る許可がありません。" },
  error: { title: "読み込めませんでした。", detail: "もう一度読み込んでください。" },
  stale: { title: "内容が古い可能性があります。", detail: "読み込み済みの内容は残していますが、最新とは確認できません。" },
  unknown: { title: "状態を確認できません。", detail: "値が未確認のため、件数や内容を表示しません。" },
};

export function stateFromError(error: unknown): ScreenState {
  const status = (error as { status?: number } | null)?.status;
  const code = (error as { code?: string } | null)?.code;
  if (status === 401 || status === 403 || code === "PERMISSION_DENIED" || code === "DENIED") return "denied";
  if (status === 503 || status === 504 || code === "STALE") return "stale";
  if (status === 502 || code === "UNKNOWN") return "unknown";
  return "error";
}

export function ScreenStateView({ state, title, children }: { state: ScreenState; title: string; children?: ReactNode }) {
  const copy = STATE_COPY[state];
  return (
    <Container className="app-shell awai-native-host" data-state={state}>
      <Stack>
        <Heading level={1}>{title}</Heading>
        <Status>{state}</Status>
        <Card>
          <Heading level={2}>{copy.title}</Heading>
          <p>{copy.detail}</p>
          {state === "loading" ? <SkeletonBar width="72%" height={16} /> : null}
          {state === "error" ? <ActionButton variant="primary" onClick={() => window.location.reload()}>再読み込み</ActionButton> : null}
        </Card>
        {children}
      </Stack>
    </Container>
  );
}
