import { createHash } from "node:crypto";
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

const ROOT = join(import.meta.dirname, "..", "..");
const vendor = join(ROOT, "vendor/awai-webview-privacy");
const android = join(ROOT, "src-tauri/gen/android/app");

// AWAI-5004: the shared rule of awai-os; it works only when it is set before the first WebView exists.
describe("WebView's form service is off", () => {
  it("uses the recorded copy of the shared source", () => {
    const { revision, sourceFiles } = JSON.parse(readFileSync(join(vendor, "provenance.json"), "utf8")) as { revision: string; sourceFiles: Record<string, string> };
    expect(revision).toMatch(/^[0-9a-f]{40}$/);
    const here = readdirSync(join(vendor, "android"), { recursive: true, encoding: "utf8" }).filter((f) => f.endsWith(".java")).sort();
    expect(here).toEqual(Object.keys(sourceFiles).sort());
    for (const [file, digest] of Object.entries(sourceFiles)) {
      expect(createHash("sha256").update(readFileSync(join(vendor, "android", file))).digest("hex")).toBe(digest);
    }
  });

  it("sets the rule before Tauri creates the first WebView, and sets no other proxy", () => {
    const main = readFileSync(join(android, "src/main/java/network/awai/burauza/MainActivity.kt"), "utf8");
    const rule = main.indexOf("FormServiceOff.apply()"), create = main.indexOf("super.onCreate(");
    expect(rule).toBeGreaterThan(0);
    expect(create).toBeGreaterThan(rule);
    const gradle = readFileSync(join(android, "build.gradle.kts"), "utf8");
    expect(gradle).toMatch(/java\.srcDir\("\.\.\/\.\.\/\.\.\/\.\.\/vendor\/awai-webview-privacy\/android"\)/);
    expect(gradle).toMatch(/implementation\("androidx\.webkit:webkit:/);
    const own = join(android, "src/main/java");
    for (const f of readdirSync(own, { recursive: true, encoding: "utf8" }).filter((f) => /\.(kt|java)$/.test(f))) {
      expect(readFileSync(join(own, f), "utf8")).not.toContain("setProxyOverride");
    }
  });
});
