// Canonical consent boundary for Burauza. The app declares the operation; the
// vendored kotoba-client-runtime owns the dialog, allow arming and one-time approval.
import {
  createClientConsentHost,
  createClientOperationBroker,
  type ClientOperationBroker,
} from "../../vendor/awai-ui/kotoba-client-runtime.js";

export const SESSION_OPEN_SELECTOR = Object.freeze({
  capability: "awai.burauza.session",
  service: "local-browser",
  operation: "open-session",
});

export function openSessionOperation() {
  return Object.freeze({
    ...SESSION_OPEN_SELECTOR,
    consent: "each-operation",
    "data-categories": Object.freeze(["browsing-session"]),
    endpoint: Object.freeze({ "browser-action": "open-session", recipient: "user-selected-app" }),
    disclosure: Object.freeze({
      recipient: "利用者がこの端末で選ぶブラウザー",
      country: "JP",
      data: Object.freeze(["閲覧セッションの記録"]),
      "special-care": false,
      purpose: "閲覧セッションをこの端末に記録する",
      frequency: "one-time",
    }),
  });
}

export function createSessionBroker(onApprove: (payload: { sessionId: string }) => Promise<unknown>): ClientOperationBroker {
  const operation = openSessionOperation();
  const descriptor = Object.freeze({
    schema: "kotoba.app.client-runtime.v1",
    target: "browser",
    profile: "restricted-wasm-v1",
    entry: "index.html",
    "local-state": { adapter: "memory", schema: "awai.burauza.consent.v1", version: 1 },
    workers: [],
    operations: [operation],
  });
  return createClientOperationBroker({
    runtime: descriptor,
    requestedCapabilities: [SESSION_OPEN_SELECTOR.capability],
    approvedOperations: descriptor.operations,
    hostSupportedOperations: [[SESSION_OPEN_SELECTOR.capability, SESSION_OPEN_SELECTOR.service, SESSION_OPEN_SELECTOR.operation]],
    consentHost: createClientConsentHost(),
    browserAdapters: {
      [SESSION_OPEN_SELECTOR.service]: {
        [SESSION_OPEN_SELECTOR.operation]: async ({ payload }: { payload: { sessionId: string } }) => onApprove(payload),
      },
    },
  });
}

export async function openSessionThroughCanonicalConsent(
  sessionId: string,
  onApprove: (payload: { sessionId: string }) => Promise<unknown>,
) {
  const broker = createSessionBroker(onApprove);
  return broker.invoke(SESSION_OPEN_SELECTOR, { sessionId });
}
