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
    expect(prepare).toContain("WebSettingsCompat.setWebAuthenticationSupport(webView.settings, WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER)");
    expect(main.split("setWebAuthenticationSupport(").length).toBe(2);
    expect(main.split("preparePage").length).toBe(3);
  });

  it("closes a passkey question when the process of the page dies", () => {
    // The app's own WebView shares the process and is asked first. wry makes its client from this text.
    const wry = readFileSync(join(ROOT, ".cargo/config.toml"), "utf8").replace(/^#.*$/gm, "");
    expect(wry).toMatch(/\[env\]\s+WRY_RUSTWEBVIEWCLIENT_CLASS_EXTENSION = """\s*override fun onRenderProcessGone\([^)]*\): Boolean \{\s*\(view\.context as\? MainActivity\)\?\.pageProcessGone\(\)/);
    expect(kotlin("MainActivity")).toContain("fun pageProcessGone() = page.endQuestion()");
  });

  it("closes a passkey question when another page takes the place of the one that asked", () => {
    const page = kotlin("PageView");
    expect(page.slice(page.indexOf("override fun onPageStarted"), page.indexOf("override fun doUpdateVisitedHistory"))).toContain("if (view === page) endQuestion()");
    expect(page.slice(page.indexOf("override fun close()"), page.indexOf("fun key("))).toContain("endQuestion()");
    expect(page.slice(page.indexOf("override fun onRenderProcessGone"))).toContain("if (view === page) close()");
  });

  it("opens pages in a plain WebView without a native interface, files or mixed content", () => {
    const page = kotlin("PageView");
    expect(page).toContain("WebView(activity)");
    expect(page).not.toMatch(/addJavascriptInterface|addWebMessageListener|RustWebView|Ipc\(/);
    expect(page).toContain("allowFileAccess = false");
    expect(page).toContain("allowContentAccess = false");
    expect(page).toContain("MIXED_CONTENT_NEVER_ALLOW");
  });

  // AWAI-5178: Android makes Back of an Esc that nobody used.
  it("keeps an unused Esc, whether WebView or a view of the app gives it back", () => {
    expect(kotlin("PageView")).toMatch(/override fun onUnhandledKeyEvent\([^)]*\) \{\s*if \(!unused\(event\)\) super\.onUnhandledKeyEvent\(view, event\)/);
    expect(kotlin("MainActivity")).toContain("return super.dispatchKeyEvent(event).also { page.used(event, editing) } || page.unused(event)");
  });

  it("names no remote address that may use the app's commands", () => {
    expect(capabilities).not.toContain('"remote"');
  });
});
