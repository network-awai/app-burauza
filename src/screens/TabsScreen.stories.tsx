import { TabsScreen, type TabsScreenProps } from "./TabsScreen.js";
import type { ScreenState } from "../ui/ScreenState.js";

const meta = { title: "Burauza/TabsScreen", component: TabsScreen, args: { forcedState: "empty" as ScreenState }, parameters: { layout: "fullscreen" } };
export default meta;
const states: ScreenState[] = ["loading", "empty", "denied", "error", "stale", "unknown"];
export const LightAndDark = {
  render: () => <div>{(["light", "dark"] as const).flatMap((theme) => states.map((state) => <div key={`${theme}-${state}`} data-awai-theme={theme} data-state={state}><TabsScreen forcedState={state} /></div>))}</div>,
};
