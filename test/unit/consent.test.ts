import { describe, expect, it } from "vitest";
import { createSessionBroker, SESSION_OPEN_SELECTOR } from "../../src/ui/Consent.js";

describe("canonical consent", () => {
  it("declares session opening through kotoba-client-runtime", () => {
    const operation = createSessionBroker(async () => ({ opened: true })).operations[0] as { consent: string; endpoint: { "browser-action": string } };
    expect(SESSION_OPEN_SELECTOR).toMatchObject({ capability: "awai.burauza.session", service: "local-browser", operation: "open-session" });
    expect(operation.consent).toBe("each-operation");
    expect(operation.endpoint["browser-action"]).toBe("open-session");
  });
});
