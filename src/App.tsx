import type { Client } from "@osdk/client";
import { OsdkProvider } from "@osdk/react";
import { OsdkThemeProvider } from "@osdk/react-components/experimental/theme";
import { bind_native } from "@awai/ui/react";
import { useEffect, useState } from "react";
import { HistoryScreen } from "./screens/HistoryScreen.js";
import { SettingsScreen } from "./screens/SettingsScreen.js";
import { TabsScreen } from "./screens/TabsScreen.js";
import { AwaiProvider } from "./ui/AwaiContext.js";
import type { LocalOntologyEngine } from "./osdk/engine.js";
import type { ShellHost } from "./osdk/shell.js";

export type Screen = "history" | "tabs" | "settings";
export interface AppProps { client: Client; engine: LocalOntologyEngine; shell: ShellHost }

export function App({ client, engine, shell }: AppProps) {
  useEffect(() => bind_native(document.documentElement), []);
  return (
    <OsdkThemeProvider defaultTheme="system">
      <OsdkProvider client={client}>
        <AwaiProvider engine={engine} shell={shell}>
          <Workspace />
        </AwaiProvider>
      </OsdkProvider>
    </OsdkThemeProvider>
  );
}

function Workspace() {
  const [screen, setScreen] = useState<Screen>("history");
  return (
    <div className="app-root">
      <main className="app-main">
        {screen === "history" ? <HistoryScreen /> : null}
        {screen === "tabs" ? <TabsScreen /> : null}
        {screen === "settings" ? <SettingsScreen /> : null}
      </main>
      <nav className="app-nav" aria-label="画面">
        {([["history", "履歴"], ["tabs", "タブ"], ["settings", "設定"]] as const).map(([id, label]) => (
          <button key={id} type="button" className="app-nav-button" aria-current={screen === id ? "page" : undefined} onClick={() => setScreen(id)}>{label}</button>
        ))}
      </nav>
    </div>
  );
}
