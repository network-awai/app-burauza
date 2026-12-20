import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { HistoryScreen } from "../../src/screens/HistoryScreen.js";
import { SettingsScreen } from "../../src/screens/SettingsScreen.js";
import { TabsScreen } from "../../src/screens/TabsScreen.js";
import { renderBurauza } from "./helpers.js";
import type { ScreenState } from "../../src/ui/ScreenState.js";

const states: ScreenState[] = ["loading", "empty", "denied", "error", "stale", "unknown"];
describe.each([["history", HistoryScreen], ["tabs", TabsScreen], ["settings", SettingsScreen]] as const)("%s states", (_name, Component) => {
  it.each(states)("renders %s distinctly", (state) => {
    render(<Component forcedState={state} />);
    expect(screen.getByText(state)).toBeInTheDocument();
  });
  it("does not show zero for unknown", () => {
    render(<Component forcedState="unknown" />);
    expect(screen.queryByText(/0件/)).not.toBeInTheDocument();
  });
});

describe("burauza OSDK React workspace", () => {
  it("creates a folder through VALIDATE_ONLY then VALIDATE_AND_EXECUTE", async () => {
    const { engine } = renderBurauza();
    await userEvent.setup().click(screen.getByRole("button", { name: "設定" }));
    await userEvent.setup().click(await screen.findByRole("button", { name: "フォルダを作る" }));
    await waitFor(() => expect(engine.list("BookmarkFolder")).toHaveLength(1));
    const modes = engine.auditLog.filter((entry) => entry.actionApiName === "create-bookmark-folder").map((entry) => entry.mode);
    expect(modes).toEqual(["VALIDATE_ONLY", "VALIDATE_AND_EXECUTE"]);
  });

  it("closes an active session and clears history", async () => {
    const { engine } = renderBurauza();
    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "タブ" }));
    await user.click(await screen.findByRole("button", { name: "新しいセッション" }));
    await waitFor(() => expect(engine.list("BrowsingSession")).toHaveLength(1));
    await user.click(await screen.findByRole("button", { name: "閉じる" }));
    await waitFor(() => expect(engine.list("BrowsingSession")[0]?.isActive).toBe(false));
    await user.click(screen.getByRole("button", { name: "履歴" }));
    expect(await screen.findByRole("button", { name: "閲覧データを削除" })).toBeInTheDocument();
    const cleared = await engine.createClient()(await import("@burauza/osdk").then(({ clearBrowsingHistory }) => clearBrowsingHistory)).applyAction({ historyEntryId: "history-clear", url: "awai://cleared", visitedAt: new Date().toISOString(), visitDurationSeconds: 0, egressPermitted: false, executionMode: "VALIDATE_AND_EXECUTE", validationDigest: "local", governanceStatus: "recorded", createdAt: new Date().toISOString() });
    expect(cleared).toBeUndefined();
    expect(engine.auditLog.filter((entry) => entry.actionApiName === "clear-browsing-history").map((entry) => entry.mode)).toEqual(["VALIDATE_AND_EXECUTE"]);
  });
});
