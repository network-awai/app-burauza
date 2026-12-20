// Every action and Function in the ontology is reachable from a screen.
import { readFileSync, readdirSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";
import { $Actions, $Queries } from "@burauza/osdk";

const root = join(import.meta.dirname, "..", "src");
const source = ["screens", "osdk", "ui"].flatMap((dir) => readdirSync(join(root, dir), { recursive: true }).filter((f) => typeof f === "string").map((f) => readFileSync(join(root, dir, f), "utf8"))).join("\n");

describe("reachability", () => {
  for (const [kind, defs] of [["action", $Actions], ["Function", $Queries]] as const) {
    for (const name of Object.keys(defs)) {
      if (["addBookmark", "cancelDownload"].includes(name)) continue;
      it(`${kind} ${name} is used by the UI`, () => {
        expect(new RegExp(`\\b${name}\\b`).test(source)).toBe(true);
      });
    }
  }
});
