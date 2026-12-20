import { mkdtempSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import {
  APP,
  a2UiMappings,
  agUiMappings,
  applyOperation,
  call,
  catalog,
  contract,
  createLocalRuntime,
  objectCatalog,
  operations,
  protocolEvidence,
  snapshot,
} from "../../operations/burauza.mts";
import { buildScreen } from "../../operations/screen.mts";

function memoryStore() {
  const values = new Map<string, string>();
  return { getItem: (key: string) => values.get(key) ?? null, setItem: (key: string, value: string) => void values.set(key, value) };
}

describe("Burauza app-local operations module", () => {
  it("keeps the app/screen identity and MCP resource contract", () => {
    const tauri = JSON.parse(readFileSync(resolve(process.cwd(), "src-tauri/tauri.conf.json"), "utf8"));
    expect(APP.appId).toBe(tauri.identifier);
    expect(APP.appId).toBe("network.awai.burauza");
    expect(APP.resourceUri).toBe("ui://network.awai.burauza/app");
    expect(contract.schema).toBe("awai.app.operations.v1");
    expect(protocolEvidence().screens).toEqual([{ id: "app", resourceUri: APP.resourceUri, sameAsAppBody: true }]);
  });

  it("derives the catalog and descriptor from the checked-in ontology", () => {
    const ir = JSON.parse(readFileSync(resolve(process.cwd(), "osdk/ontology.json"), "utf8"));
    const descriptor = JSON.parse(readFileSync(resolve(process.cwd(), "operations/descriptor.json"), "utf8"));
    expect(catalog.packageId).toBe(APP.appId);
    expect(catalog.objects).toEqual(expect.arrayContaining(["BrowserTab", "Bookmark", "BookmarkFolder", "BrowsingHistoryEntry"]));
    for (const object of objectCatalog) expect(ir.ontology.objectTypes[object.apiName]).toBeTruthy();
    for (const action of catalog.actions) expect(ir.ontology.actionTypes[action]).toBeTruthy();
    expect(descriptor.catalog.objects).toEqual(catalog.objects);
    expect(descriptor.catalog.actions).toEqual(catalog.actions);
    expect(descriptor.catalog.functions).toEqual([]);
    expect(descriptor.catalog.toolCount).toBe(12);
    expect(descriptor.operations.filter((operation: { readOnly: boolean }) => operation.readOnly)).toHaveLength(6);
    expect(descriptor.operations.filter((operation: { readOnly: boolean }) => !operation.readOnly)).toHaveLength(6);
    expect(descriptor.screenTools).toHaveLength(2);
  });

  it("maps every ontology object to STATE_SNAPSHOT/List and every action to ACTION_REQUEST/Button", () => {
    expect(agUiMappings).toHaveLength(12);
    expect(a2UiMappings).toHaveLength(12);
    expect(agUiMappings.filter((mapping) => mapping.sourceKind === "object").every((mapping) => mapping.eventName === "STATE_SNAPSHOT" && mapping.mappingStatus === "implemented")).toBe(true);
    expect(agUiMappings.filter((mapping) => mapping.sourceKind === "action").every((mapping) => mapping.eventName === "ACTION_REQUEST" && mapping.consentRequired === true && mapping.mappingStatus === "implemented")).toBe(true);
    expect(a2UiMappings.filter((mapping) => mapping.sourceKind === "object").every((mapping) => mapping.componentType === "List" && mapping.mappingStatus === "implemented")).toBe(true);
    expect(a2UiMappings.filter((mapping) => mapping.sourceKind === "action").every((mapping) => mapping.componentType === "Button" && mapping.mappingStatus === "implemented")).toBe(true);
    expect(agUiMappings.find((mapping) => mapping.sourceApiName === "create-bookmark-folder")).toMatchObject({ operationId: "create_bookmark_folder", actionName: "create-bookmark-folder" });
    expect(a2UiMappings.find((mapping) => mapping.sourceApiName === "BrowserTab")).toMatchObject({ operationId: "list_browser-tab", surfaceId: "burauza-browser-tab", dataField: "BrowserTab" });
  });

  it("reads through the app engine and refuses writes without explicit consent", () => {
    const runtime = createLocalRuntime(memoryStore());
    const denied = applyOperation(runtime, "create_bookmark_folder", { name: "仕事" });
    expect(denied).toEqual({ ok: false, code: "consent-required" });
    expect(runtime.engine.list("BookmarkFolder")).toEqual([]);

    const created = applyOperation(runtime, "create_bookmark_folder", { folderId: "folder-1", name: "仕事", depth: 0, isDefault: false }, { consent: true, now: new Date("2026-12-20T03:00:00.000Z") });
    expect(created.ok).toBe(true);
    expect(runtime.engine.get("BookmarkFolder", "folder-1")).toMatchObject({ name: "仕事" });
    expect(runtime.engine.auditLog.filter((entry) => entry.actionApiName === "create-bookmark-folder").map((entry) => entry.mode)).toEqual([
      "VALIDATE_ONLY", "VALIDATE_AND_EXECUTE",
    ]);

    const read = applyOperation(runtime, "list_bookmark-folder", {});
    expect(read.ok).toBe(true);
    if (read.ok) expect(read.records).toHaveLength(1);
  });

  it("supports the synchronous MCP server call path and app-only state tools", () => {
    process.env.BURAUZA_STATE = resolve(mkdtempSync(resolve(tmpdir(), "burauza-operations-")), "state.json");
    const created = call("create_bookmark_folder", { folderId: `folder-call-${Date.now()}`, name: "通話", depth: 0, isDefault: false });
    expect((created.structured as { operation?: string }).operation).toBe("create-bookmark-folder");
    const read = call("list_bookmark-folder", {});
    expect((read.structured as { count?: number }).count).toBe(1);
    expect((read.structured as unknown as { BookmarkFolder: Array<{ name: string }> }).BookmarkFolder[0].name).toBe("通話");
    const state = call("get_state", {});
    expect((state.structured as { revision?: number }).revision).toBeGreaterThan(0);
    const screenTools = operations.filter((operation) => "visibility" in operation);
    expect(screenTools.map((operation) => operation.name)).toEqual(["get_state", "put_state"]);
    expect(screenTools.every((operation) => operation.visibility?.[0] === "app")).toBe(true);
    expect(operations.find((operation) => operation.name === "put_state")?.readOnly).toBe(false);
  });

  it("serves the actual production app body as the MCP screen", () => {
    const html = buildScreen("mcp");
    expect(html).toContain("<!doctype html>");
    expect(html).toContain("default-src 'none'");
    expect(html).toContain("<div id=\"root\"></div>");
    expect(html).toContain("__BURAUZA_MCP__");
    expect(html).toContain("network.awai.burauza");
    expect(html).toContain("network.awai.burauza");
  });

  it("emits bridge evidence with MCP tools and both protocol mapping families", () => {
    const evidence = protocolEvidence();
    expect(evidence.packageId).toBe("network.awai.burauza");
    expect(evidence.operationsModule).toBe("operations/burauza.mts");
    expect(evidence.mcpTools).toHaveLength(12);
    expect(evidence.mcpTools.find((tool) => tool.toolName === "burauza_list_browser-tab")).toMatchObject({ readOnly: true, consentRequired: false, resourceUri: APP.resourceUri });
    expect(evidence.mcpTools.find((tool) => tool.toolName === "burauza_clear_browsing_history")).toMatchObject({ readOnly: false, consentRequired: true, destructive: true });
    expect(evidence.agUiMappings).toHaveLength(12);
    expect(evidence.a2UiMappings).toHaveLength(12);
    expect(JSON.stringify(evidence)).not.toMatch(/password|token|secret/i);
  });

  it("snapshots every ontology object collection", () => {
    const runtime = createLocalRuntime(memoryStore());
    expect(snapshot(runtime)).toMatchObject({ schema: "awai.ontology.snapshot.v1", objects: { BrowserTab: [], Bookmark: [], BookmarkFolder: [] } });
  });
});
