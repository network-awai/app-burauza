import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { BurauzaScreen, type ScreenState } from "../../src/BurauzaScreen.js";
afterEach(cleanup);
const labels: Record<ScreenState, string> = { loading: "ブラウザを読み込んでいます。", empty: "ブラウザはまだありません。", denied: "ブラウザを表示できません。", error: "ブラウザを読み込めませんでした。", stale: "ブラウザが古い可能性があります。", unknown: "ブラウザの状態を確認できません。" };
describe("BurauzaScreen states", () => { it.each(Object.entries(labels) as Array<[ScreenState, string]>)("renders %s distinctly", (state, label) => { render(<BurauzaScreen forcedState={state} />); expect(screen.getByRole("heading", { name: label })).toBeTruthy(); expect(screen.getByText(state)).toBeTruthy(); }); it("has a retry control for error", () => { render(<BurauzaScreen forcedState="error" />); expect(screen.getByRole("button", { name: "再読み込み" })).toBeTruthy(); }); });

