import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

const MAIN = join(import.meta.dirname, "..", "..", "src-tauri/gen/android/app/src/main");
const read = (path: string) => readFileSync(join(MAIN, path), "utf8");
const kotlin = (name: string) => read(`java/network/awai/burauza/${name}.kt`).replace(/\/\*[\s\S]*?\*\/|\/\/.*$/gm, "");

// AWAI-5135. What is typed and what is shown is tested in Kotlin (AddressInputTest, AddressTextTest, PageAddressTest).
// Here: how the parts are put together.
describe("the row with the address", () => {
  const page = kotlin("PageView");
  const bar = kotlin("AddressBar");

  it("lies beside both WebViews, above them in the window and in the order of the keyboard", () => {
    const window = page.slice(page.indexOf("root = LinearLayout"), page.indexOf("colours()", page.indexOf("root = LinearLayout")));
    expect(window.indexOf("addView(bar")).toBeGreaterThan(0);
    expect(window.indexOf("addView(stage")).toBeGreaterThan(window.indexOf("addView(bar"));
    expect(page.match(/bar\.addView|addView\(view, (?!0, fill\(\)|stage\.indexOfChild)/g)).toBeNull();
    expect(kotlin("MainActivity")).toContain("super.setContentView(view?.let(page::around))");
    expect(bar).not.toContain("WebView");
  });

  it("shows the address of the page that has arrived, never the one WebView only intends to open", () => {
    expect(page).toContain("bar.show(address.shown, page != null)");
    expect(page).not.toMatch(/\b(view|page)\??\.(url|getUrl\(\)|originalUrl|title)\b/);
    expect(page.split("address.arrived(").length).toBe(2);
    expect(page.slice(page.indexOf("fun doUpdateVisitedHistory"), page.indexOf("fun onReceivedError"))).toContain("address.arrived(url)");
  });

  it("gives the passkey listener the address of the page on the screen", () => {
    expect(page).toContain("override fun getUrl(): String? = address.confirmed(super.getUrl())");
  });

  it("sends what is typed through the same rule as a link, and nowhere else", () => {
    const input = kotlin("AddressInput");
    expect(input).toContain("BrowseUrl.validate(");
    for (const source of [input, bar, page, kotlin("AddressText"), kotlin("PageAddress"), kotlin("PageMessage")]) {
      expect(source).not.toMatch(/"https?:\/\/[a-z]|HttpURLConnection|java\.net\.(URL|Socket|InetAddress)|openConnection|[?&]q=/);
    }
  });

  it("offers no way past a certificate error", () => {
    expect(page).toContain("handler.cancel()");
    expect(page).not.toContain("proceed(");
  });

  it("keeps the address from the keyboard's memory and from autofill services", () => {
    for (const word of ["TYPE_TEXT_FLAG_NO_SUGGESTIONS", "IME_FLAG_NO_PERSONALIZED_LEARNING", "IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS", "TEXT_DIRECTION_LTR"]) expect(bar).toContain(word);
  });

  it("has every colour for light and for dark", () => {
    const names = (path: string) => [...read(path).matchAll(/<color name="(\w+)"/g)].map((m) => m[1]).sort();
    expect(names("res/values-night/awai_colors.xml")).toEqual(names("res/values/awai_colors.xml"));
    expect(names("res/values/awai_colors.xml").length).toBeGreaterThan(5);
  });

  it("uses every text, and only texts that exist", () => {
    const defined = [...read("res/values/strings.xml").matchAll(/<string name="((?:row|typed|page|failed)_\w+)"/g)].map((m) => m[1]!);
    const dir = join(MAIN, "java/network/awai/burauza");
    const used = new Set(readdirSync(dir).filter((f) => f.endsWith(".kt")).flatMap((f) => [...readFileSync(join(dir, f), "utf8").matchAll(/R\.string\.(\w+)/g)].map((m) => m[1]!)));
    expect([...used].sort()).toEqual([...defined].sort());
  });
});
