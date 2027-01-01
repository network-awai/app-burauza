// Builds dist/: the Vite bundle for release, the pinned shared Awai UI assets and a
// SHA-256 manifest of every emitted file. Fails on any Awai UI pin drift.
import { createHash } from "node:crypto";
import { mkdir, readFile, readdir, writeFile } from "node:fs/promises";
import { dirname, relative, resolve } from "node:path";
import { build } from "vite";

const APP_ID = "network.awai.burauza";
const app = resolve(import.meta.dirname, "..");
const out = resolve(app, "dist");
const SAFE = /^(?:[a-zA-Z0-9_-][a-zA-Z0-9_.-]*\/)*[a-zA-Z0-9_-][a-zA-Z0-9_.-]*$/;
const sha = (b: Uint8Array) => createHash("sha256").update(b).digest("hex");

// The release page, also when the shell says NODE_ENV=development: the development build of React writes the path of
// every source file on this computer into the bundle.
process.env.NODE_ENV = "production";
await build({ configFile: resolve(app, "vite.config.ts"), mode: "production", logLevel: "warn" });
if ((await readFile(resolve(out, "app.js"), "utf8")).includes(`${app}/`)) throw new Error("the bundle names the source folder");

const pins = JSON.parse(await readFile(resolve(app, "vendor/AWAI-UI-PINS.json"), "utf8")) as { files: Record<string, string> };
for (const [name, expected] of Object.entries(pins.files)) {
  if (!SAFE.test(name)) throw new Error(`unsafe Awai UI asset path: ${name}`);
  const bytes = await readFile(resolve(app, "vendor/awai-ui", name));
  if (sha(bytes) !== expected) throw new Error(`Awai UI pin drift: ${name}`);
  const target = resolve(out, "awai-ui", name);
  await mkdir(dirname(target), { recursive: true });
  await writeFile(target, bytes);
}

const files: Record<string, string> = {};
for (const entry of await readdir(out, { recursive: true, withFileTypes: true })) {
  if (!entry.isFile()) continue;
  const name = relative(out, resolve(entry.parentPath, entry.name)).replaceAll("\\", "/");
  if (name === "release.json") continue;
  if (!SAFE.test(name)) throw new Error(`unsafe static path: ${name}`);
  files[name] = sha(await readFile(resolve(out, name)));
}
const pkg = JSON.parse(await readFile(resolve(app, "package.json"), "utf8")) as { version: string };
const sorted = Object.fromEntries(Object.entries(files).sort(([a], [b]) => a.localeCompare(b)));
await writeFile(resolve(out, "release.json"), JSON.stringify({ schema: "awai.app.artifact.v1", id: APP_ID, version: pkg.version, files: sorted }, null, 2) + "\n");
console.log(`dist: ${Object.keys(sorted).length} files`);
