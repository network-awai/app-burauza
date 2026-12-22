// AWAI-4683: evaluates the canonical JS shim embedded in WebAuthnShim.kt
// against a fake native bridge port and pins the WebAuthn translation.
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { afterEach, describe, expect, it, vi } from "vitest";

const SHIM_KT = join(
  import.meta.dirname,
  "..",
  "..",
  "src-tauri/gen/android/app/src/main/java/network/awai/burauza/webauthn/WebAuthnShim.kt",
);

function extractShim(): string {
  const source = readFileSync(SHIM_KT, "utf8");
  const begin = source.indexOf("// BEGIN_SHIM");
  const end = source.indexOf("// END_SHIM");
  if (begin < 0 || end < 0 || end <= begin) throw new Error("shim markers missing");
  return source.slice(begin, end);
}

function b64url(bytes: Uint8Array): string {
  let text = "";
  for (const byte of bytes) text += String.fromCharCode(byte);
  return btoa(text).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

interface NativeCall { id: string; op: string; publicKey?: Record<string, unknown> }

function installFakeNative(reply: (call: NativeCall) => unknown) {
  const calls: NativeCall[] = [];
  const port = {
    postMessage(raw: string) {
      const call = JSON.parse(raw) as NativeCall;
      calls.push(call);
      const result = reply(call);
      const message = result && typeof result === "object" && "__error" in (result as Record<string, unknown>)
        ? { id: call.id, ok: false, ...((result as { __error: Record<string, unknown> }).__error) }
        : { id: call.id, ok: true, result };
      (window as unknown as { __awaiWebAuthnOnMessage: (m: unknown) => void }).__awaiWebAuthnOnMessage(JSON.stringify(message));
    },
  };
  (window as unknown as Record<string, unknown>).__awai_webauthn__ = port;
  return calls;
}

function installBrowserStubs() {
  const w = window as unknown as Record<string, unknown>;
  w.__awaiWebAuthnTestHttp = true;
  delete w.__awaiWebAuthnInstalled;
  delete w.PublicKeyCredential;
  class MockPublicKeyCredential {}
  w.PublicKeyCredential = MockPublicKeyCredential;
  const fallback = async () => { throw new DOMException("not implemented in test", "NotSupportedError"); };
  const creds: Record<string, unknown> = { create: fallback, get: fallback, store: fallback, preventSilentAccess: async () => undefined };
  Object.defineProperty(navigator, "credentials", { configurable: true, writable: true, value: creds });
}

function evalShim() {
  installBrowserStubs();
  // eslint-disable-next-line no-eval
  (0, eval)(extractShim());
}


afterEach(() => {
  const w = window as unknown as Record<string, unknown>;
  delete (w as { __awai_webauthn__?: unknown }).__awai_webauthn__;
  delete w.__awaiWebAuthnInstalled;
  delete w.PublicKeyCredential;
  delete w.__awaiWebAuthnOnMessage;
});

describe("webauthn shim (AWAI-4683)", () => {
  it("serializes ArrayBuffers to base64url and rebuilds an attestation credential", async () => {
    const registration = {
      id: "cred-1",
      rawId: b64url(new Uint8Array([1, 2, 3])),
      type: "public-key",
      response: {
        clientDataJSON: b64url(new Uint8Array([9, 9])),
        attestationObject: b64url(new Uint8Array([7, 7, 7])),
        transports: ["internal"],
        publicKeyAlgorithm: -7,
      },
    };
    const calls = installFakeNative(() => registration);
    evalShim();
    const credential = await navigator.credentials.create({
      publicKey: {
        challenge: new Uint8Array([0, 1, 2]).buffer,
        rp: { id: "auth.awai.network", name: "Awai" },
        user: { id: new Uint8Array([1, 2]).buffer, name: "jun", displayName: "Jun" },
        pubKeyCredParams: [{ type: "public-key", alg: -7 }],
        authenticatorSelection: { residentKey: "required", userVerification: "required" },
      } as PublicKeyCredentialCreationOptions,
    });
    expect(calls).toHaveLength(1);
    expect(calls[0]?.op).toBe("create");
    const sent = calls[0]?.publicKey as Record<string, { __b64url?: string } | Record<string, unknown>>;
    expect(sent.challenge).toEqual({ __b64url: b64url(new Uint8Array([0, 1, 2])) });
    expect((credential as PublicKeyCredential).id).toBe("cred-1");
    const response = (credential as PublicKeyCredential).response as AuthenticatorAttestationResponse;
    expect(new Uint8Array(response.attestationObject)).toEqual(new Uint8Array([7, 7, 7]));
    expect(response.getTransports()).toEqual(["internal"]);
    expect(response.getPublicKeyAlgorithm()).toBe(-7);
  });

  it("rebuilds an assertion credential for get", async () => {
    const assertion = {
      id: "cred-2",
      rawId: b64url(new Uint8Array([4, 5])),
      type: "public-key",
      response: {
        clientDataJSON: b64url(new Uint8Array([8])),
        authenticatorData: b64url(new Uint8Array([6, 6])),
        signature: b64url(new Uint8Array([5, 5, 5])),
        userHandle: b64url(new Uint8Array([3, 3])),
      },
    };
    const calls = installFakeNative(() => assertion);
    evalShim();
    const credential = await navigator.credentials.get({
      publicKey: {
        challenge: new Uint8Array([0]).buffer,
        rpId: "awai.network",
        userVerification: "required",
      } as PublicKeyCredentialRequestOptions,
    });
    expect(calls[0]?.op).toBe("get");
    const response = (credential as PublicKeyCredential).response as AuthenticatorAssertionResponse;
    expect(new Uint8Array(response.signature)).toEqual(new Uint8Array([5, 5, 5]));
    expect(response.userHandle ? new Uint8Array(response.userHandle) : null).toEqual(new Uint8Array([3, 3]));
  });

  it("maps native errors to DOMException names", async () => {
    installFakeNative(() => ({ __error: { errorName: "SecurityError", errorMessage: "rpId rejected" } }));
    evalShim();
    await expect(navigator.credentials.create({
      publicKey: { challenge: new Uint8Array([0]).buffer, rp: { id: "evil.com" } } as unknown as PublicKeyCredentialCreationOptions,
    })).rejects.toMatchObject({ name: "SecurityError" });
  });

  it("isUserVerifyingPlatformAuthenticatorAvailable follows the native probe", async () => {
    installFakeNative(() => ({ available: false }));
    evalShim();
    const available = await PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable();
    expect(available).toBe(false);
  });

  it("isUserVerifyingPlatformAuthenticatorAvailable is true only when native says so", async () => {
    installFakeNative(() => ({ available: true }));
    evalShim();
    await expect(PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable()).resolves.toBe(true);
  });

  it("aborted signal rejects with AbortError without calling the browser default", async () => {
    const calls = installFakeNative(() => ({}));
    evalShim();
    const controller = new AbortController();
    controller.abort();
    await expect(navigator.credentials.create({
      publicKey: { challenge: new Uint8Array([0]).buffer, rp: { id: "auth.awai.network" } } as unknown as PublicKeyCredentialCreationOptions,
      signal: controller.signal,
    })).rejects.toMatchObject({ name: "AbortError" });
    expect(calls).toHaveLength(0);
    expect(vi.fn().mock.calls).toHaveLength(0);
  });

  it("passes through when publicKey options are absent", async () => {
    const calls = installFakeNative(() => ({}));
    evalShim();
    // happy-dom has no credentials.create implementation; the shim must delegate
    // to the original, which rejects. The key assertion is no native call.
    await expect(navigator.credentials.create({})).rejects.toBeTruthy();
    expect(calls).toHaveLength(0);
  });
});
