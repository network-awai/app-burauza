import type { Client } from "@osdk/client";
import { OsdkProvider } from "@osdk/react";
import { OsdkThemeProvider } from "@osdk/react-components/experimental/theme";
import { bind_native } from "@awai/ui/react";
import { useEffect } from "react";
import { BurauzaScreen } from "./BurauzaScreen.js";
import { AwaiProvider } from "./awai-osdk/osdk.js";
import type { LocalOsdkEngine } from "./osdk/generatedEngine.js";
export interface AppProps { client: Client; engine: LocalOsdkEngine; me?: string }
export function App({ client, engine, me = "local-user" }: AppProps) { useEffect(() => bind_native(document.documentElement), []); return <OsdkThemeProvider defaultTheme="system"><OsdkProvider client={client}><AwaiProvider client={client} engine={engine} me={me}><BurauzaScreen /></AwaiProvider></OsdkProvider></OsdkThemeProvider>; }

