import { SettingsScreen, type SettingsScreenProps } from "./SettingsScreen.js";
import type { ScreenState } from "../ui/ScreenState.js";

const meta = { title: "Burauza/SettingsScreen", component: SettingsScreen, args: { forcedState: "empty" as ScreenState }, parameters: { layout: "fullscreen" } };
export default meta;
const states: ScreenState[] = ["loading", "empty", "denied", "error", "stale", "unknown"];
export const LightAndDark = {
  render: () => <div>{(["light", "dark"] as const).flatMap((theme) => states.map((state) => <div key={`${theme}-${state}`} data-awai-theme={theme} data-state={state}><SettingsScreen forcedState={state} /></div>))}</div>,
};
