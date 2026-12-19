import { BurauzaScreen, type ScreenState } from "./BurauzaScreen.js";
const meta = { title: "ブラウザ/BurauzaScreen", component: BurauzaScreen, args: { forcedState: "empty" as ScreenState }, parameters: { layout: "fullscreen" } };
export default meta;
const states: ScreenState[] = ["loading", "empty", "denied", "error", "stale", "unknown"];
export const LightAndDark = { render: () => <div>{(["light", "dark"] as const).flatMap((theme) => states.map((state) => <div key={`${theme}-${state}`} data-awai-theme={theme} data-state={state}><BurauzaScreen forcedState={state} /></div>))}</div> };

