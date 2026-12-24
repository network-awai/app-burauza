import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

const ROOT = join(import.meta.dirname, "..", "..");
const kotlin = (name: string) =>
  readFileSync(join(ROOT, `src-tauri/gen/android/app/src/main/java/network/awai/burauza/${name}.kt`), "utf8")
    .replace(/\/\*[\s\S]*?\*\/|\/\/.*$/gm, "");
const capabilities = readFileSync(join(ROOT, "src-tauri/tauri.conf.json"), "utf8");

// AWAI-3525: Tauri gives its own WebView the app's bridge. A web page in that WebView could call it.
describe("web pages stay away from the app's bridge", () => {
  it("never loads a page into the app's own WebView", () => {
    const main = kotlin("MainActivity");
    const created = main.slice(main.indexOf("override fun onWebViewCreate"), main.indexOf("override fun onCreate"));
    expect(created).not.toMatch(/webView\.(loadUrl|evaluateJavascript|postUrl|loadData)/);
    expect(created).toContain("page.open(it)");
    expect(main).not.toContain("loadUrl(");
  });

  it("gives passkeys to pages only, not to the app's own WebView", () => {
    const main = kotlin("MainActivity");
    const prepare = main.slice(main.indexOf("private fun preparePage"), main.indexOf("override fun onWebViewCreate"));
    expect(prepare).toContain("WebAuthnBridge.install(webView)");
    expect(main.split("WebAuthnBridge.install(").length).toBe(2);
  });

  it("opens pages in a plain WebView without a native interface, files or mixed content", () => {
    const page = kotlin("PageView");
    expect(page).toContain("WebView(activity)");
    expect(page).not.toMatch(/addJavascriptInterface|addWebMessageListener|RustWebView|Ipc\(/);
    expect(page).toContain("allowFileAccess = false");
    expect(page).toContain("allowContentAccess = false");
    expect(page).toContain("MIXED_CONTENT_NEVER_ALLOW");
  });

  it("names no remote address that may use the app's commands", () => {
    expect(capabilities).not.toContain('"remote"');
  });
});
