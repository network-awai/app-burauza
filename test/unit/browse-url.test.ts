// AWAI-4683 blocker b: ACTION_VIEW routing + INTERNET manifest checks.
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import { isAwaiSchemeUrl, validateBrowseUrl } from "../../src/osdk/browseUrl.ts";

const ROOT = join(import.meta.dirname, "..", "..");

describe("browse URL validation (mirrors native BrowseUrl.kt)", () => {
  it("allows the account-link https URLs", () => {
    expect(validateBrowseUrl("https://auth.awai.network/login?next=/link")).toMatchObject({ allowed: true, https: true });
    expect(validateBrowseUrl("https://awai.network/link/#token=abc")).toMatchObject({ allowed: true, https: true });
    expect(validateBrowseUrl("https://awai.network/link/")).toMatchObject({ allowed: true, https: true });
  });

  it("allows http for general browsing routing (bridge still refuses http)", () => {
    expect(validateBrowseUrl("http://example.com/page")).toMatchObject({ allowed: true, https: false });
  });

  it("rejects dangerous and non-http schemes", () => {
    for (const bad of [
      "javascript:alert(1)",
      "file:///etc/passwd",
      "data:text/html;base64,SGk=",
      "about:blank",
      "content://media/external/1",
      "awai://burauza/File/file-1",
      "https://192.168.1.10/",
      "https://[::1]/",
      "https://user@auth.awai.network/",
      "https://auth.awai.network:99999/",
      "https://auth.awai.network:abc/",
      "https:auth.awai.network",
      "//auth.awai.network/",
      "",
      " https://auth.awai.network/",
    ]) {
      expect(validateBrowseUrl(bad), bad).toEqual({ allowed: false });
    }
    expect(validateBrowseUrl(null)).toEqual({ allowed: false });
    expect(validateBrowseUrl(undefined)).toEqual({ allowed: false });
  });

  it("keeps awai:// routing separate from browse routing", () => {
    expect(isAwaiSchemeUrl("awai://burauza/File/file-1")).toBe(true);
    expect(isAwaiSchemeUrl("https://awai.network/link/")).toBe(false);
    expect(validateBrowseUrl("awai://burauza/File/file-1")).toEqual({ allowed: false });
  });
});

describe("AndroidManifest INTERNET permission + BROWSABLE filter", () => {
  const manifest = readFileSync(join(ROOT, "src-tauri/gen/android/app/src/main/AndroidManifest.xml"), "utf8");

  it("declares INTERNET", () => {
    expect(manifest).toContain('android:name="android.permission.INTERNET"');
  });

  it("keeps the BROWSABLE https filter and the awai filter", () => {
    expect(manifest).toContain("android.intent.category.BROWSABLE");
    expect(manifest).toContain('android:scheme="https"');
    expect(manifest).toContain('android:scheme="awai"');
  });

  it("does not reintroduce the no-INTERNET comment", () => {
    expect(manifest).not.toContain("No INTERNET permission");
  });
});

describe("native routing wiring", () => {
  const main = readFileSync(join(ROOT, "src-tauri/gen/android/app/src/main/java/network/awai/burauza/MainActivity.kt"), "utf8");
  const gradle = readFileSync(join(ROOT, "src-tauri/gen/android/app/build.gradle.kts"), "utf8");

  it("routes ACTION_VIEW on cold and warm start", () => {
    expect(main).toContain("routeBrowseIntent(intent)");
    expect((main.match(/routeBrowseIntent\(intent\)/g) ?? []).length).toBeGreaterThanOrEqual(2);
    expect(main).toContain("BrowseUrl.validate");
    expect(main).toContain("page.open(verdict.url)");
  });

  // Without the permission, a page that asks for a passkey closes the app (AWAI-5140).
  it("has the permission that WebView's own passkey support needs, and no script or bridge of its own", () => {
    const manifest = readFileSync(join(ROOT, "src-tauri/gen/android/app/src/main/AndroidManifest.xml"), "utf8");
    expect(main).toContain("WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER");
    expect(manifest.match(/<uses-permission android:name="[^"]+"/g)).toEqual([
      '<uses-permission android:name="android.permission.INTERNET"',
      '<uses-permission android:name="android.permission.CREDENTIAL_MANAGER_SET_ORIGIN"',
    ]);
    expect(main).not.toMatch(/addDocumentStartJavaScript|addWebMessageListener|addJavascriptInterface/);
  });

  it("uses uncompressed JNI packaging for 16 KiB alignment", () => {
    expect(gradle).toContain("useLegacyPackaging = false");
    expect(gradle).not.toContain("androidx.credentials");
  });
});
