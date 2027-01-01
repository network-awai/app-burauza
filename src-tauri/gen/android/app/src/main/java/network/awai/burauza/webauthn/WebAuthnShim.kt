package network.awai.burauza.webauthn

/**
 * JavaScript shim injected at document start for top-level https documents
 * (AWAI-4683). The shim only translates between the WebAuthn JS API and the
 * native bridge; all security decisions happen natively in [WebAuthnBridge]
 * and [WebAuthnOriginPolicy].
 *
 * The vitest suite (test/unit/webauthn-shim.test.ts) extracts the text between
 * the BEGIN_SHIM / END_SHIM markers and evaluates it against a fake native
 * port, so this file is the single source of truth for the shim.
 */
object WebAuthnShim {

  const val SHIM_JS: String = """
// BEGIN_SHIM
(function () {
  'use strict';
  if (typeof window === 'undefined') return;
  // AWAI-4685: the shim is registered with the Chromium origin rule "*" (bare
  // "https://*" is rejected by OriginMatcher and crashed the app on launch), so
  // the https-only and main-frame-only scoping is enforced here, before any
  // WebAuthn API is wrapped. WebAuthnBridge re-checks both natively.
  if (typeof location === 'undefined' || location.protocol !== 'https:') return;
  try { if (window.top !== window) return; } catch (e) { return; }
  if (window.__awaiWebAuthnInstalled) return;
  window.__awaiWebAuthnInstalled = true;

  var LISTENER = '__awai_webauthn__';
  var counter = 0;
  var pending = new Map();

  function nextId() { counter += 1; return 'wa-' + Date.now().toString(36) + '-' + counter; }

  function b64urlEncode(buffer) {
    var bytes = new Uint8Array(buffer);
    var text = '';
    for (var i = 0; i < bytes.length; i += 1) text += String.fromCharCode(bytes[i]);
    return btoa(text).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+\$/, '');
  }

  function b64urlDecodeToBuffer(value) {
    var text = String(value == null ? '' : value).replace(/-/g, '+').replace(/_/g, '/');
    while (text.length % 4 !== 0) text += '=';
    var binary = atob(text);
    var bytes = new Uint8Array(binary.length);
    for (var i = 0; i < binary.length; i += 1) bytes[i] = binary.charCodeAt(i);
    return bytes.buffer;
  }

  function domError(name, message) {
    return new DOMException(message || name, name); // its name is read-only
  }

  function serializeValue(value) {
    if (value instanceof ArrayBuffer) return { __b64url: b64urlEncode(value) };
    if (ArrayBuffer.isView(value)) return { __b64url: b64urlEncode(value.buffer.slice(value.byteOffset, value.byteOffset + value.byteLength)) };
    if (Array.isArray(value)) return value.map(serializeValue);
    if (value && typeof value === 'object') {
      var out = {};
      Object.keys(value).forEach(function (key) { out[key] = serializeValue(value[key]); });
      return out;
    }
    return value;
  }

  function deserializeValue(value) {
    if (value && typeof value === 'object' && typeof value.__b64url === 'string') return b64urlDecodeToBuffer(value.__b64url);
    if (Array.isArray(value)) return value.map(deserializeValue);
    if (value && typeof value === 'object') {
      var out = {};
      Object.keys(value).forEach(function (key) { out[key] = deserializeValue(value[key]); });
      return out;
    }
    return value;
  }

  function nativePort() {
    var bridge = window[LISTENER];
    if (bridge && typeof bridge.postMessage === 'function') return bridge;
    return null;
  }

  function callNative(op, payload, signal) {
    return new Promise(function (resolve, reject) {
      var port = nativePort();
      if (!port) { reject(domError('NotSupportedError', 'native webauthn bridge unavailable')); return; }
      var id = nextId();
      var onAbort = null;
      function cleanup() { pending.delete(id); if (signal && onAbort) signal.removeEventListener('abort', onAbort); }
      if (signal) {
        if (signal.aborted) { reject(domError('AbortError', 'operation aborted')); return; }
        onAbort = function () {
          cleanup();
          try { port.postMessage(JSON.stringify({ id: id, op: 'cancel' })); } catch (e) {}
          reject(domError('AbortError', 'operation aborted'));
        };
        signal.addEventListener('abort', onAbort, { once: true });
      }
      pending.set(id, {
        resolve: function (value) { cleanup(); resolve(value); },
        reject: function (error) { cleanup(); reject(error); },
      });
      try {
        port.postMessage(JSON.stringify(Object.assign({ id: id, op: op }, payload || {})));
      } catch (e) {
        cleanup();
        reject(domError('NotSupportedError', 'native webauthn bridge unavailable'));
      }
    });
  }

  // Replies arrive as messages on the listener object, as bytes (see WebAuthnBridge).
  // The handler also has a name on window so that tests can deliver them directly.
  function onReply(raw) {
    var message;
    try { message = typeof raw === 'string' ? JSON.parse(raw) : raw; } catch (e) { return; }
    if (!message || typeof message.id !== 'string') return;
    var entry = pending.get(message.id);
    if (!entry) return;
    if (message.ok) entry.resolve(message.result);
    else entry.reject(domError(message.errorName || 'NotAllowedError', message.errorMessage || 'webauthn failed'));
  }
  window.__awaiWebAuthnOnMessage = onReply;
  var replies = nativePort();
  if (replies && typeof replies.addEventListener === 'function') {
    replies.addEventListener('message', function (event) {
      onReply(typeof event.data === 'string' ? event.data : new TextDecoder().decode(event.data));
    });
  }

  function toArrayBuffer(value) {
    if (value == null) return null;
    if (typeof value === 'string') return b64urlDecodeToBuffer(value);
    if (value instanceof ArrayBuffer) return value;
    if (ArrayBuffer.isView(value)) return value.buffer.slice(value.byteOffset, value.byteOffset + value.byteLength);
    return null;
  }

  function buildAttestationCredential(result) {
    var response = result.response || {};
    var credential = result;
    function getBuffer(key) { return toArrayBuffer(response[key]); }
    var attestation = {
      clientDataJSON: getBuffer('clientDataJSON'),
      attestationObject: getBuffer('attestationObject'),
      getTransports: function () { return Array.isArray(response.transports) ? response.transports.slice() : []; },
      getPublicKeyAlgorithm: function () { return typeof response.publicKeyAlgorithm === 'number' ? response.publicKeyAlgorithm : -7; },
      getAuthenticatorData: function () { return getBuffer('authenticatorData'); },
      getPublicKey: function () { return getBuffer('publicKey'); },
      getClientExtensionResults: function () { return {}; },
      toJSON: function () {
        return {
          id: credential.id,
          rawId: b64urlEncode(toArrayBuffer(credential.rawId) || new ArrayBuffer(0)),
          type: credential.type || 'public-key',
          response: {
            clientDataJSON: b64urlEncode(attestation.clientDataJSON || new ArrayBuffer(0)),
            attestationObject: b64urlEncode(attestation.attestationObject || new ArrayBuffer(0)),
            transports: attestation.getTransports(),
          },
          clientExtensionResults: {},
        };
      },
    };
    credential.response = attestation;
    credential.getClientExtensionResults = function () { return {}; };
    credential.toJSON = attestation.toJSON;
    return credential;
  }

  function buildAssertionCredential(result) {
    var response = result.response || {};
    var credential = result;
    function getBuffer(key) { return toArrayBuffer(response[key]); }
    var assertion = {
      clientDataJSON: getBuffer('clientDataJSON'),
      authenticatorData: getBuffer('authenticatorData'),
      signature: getBuffer('signature'),
      userHandle: getBuffer('userHandle'),
      getAuthenticatorData: function () { return getBuffer('authenticatorData'); },
      getPublicKey: function () { return getBuffer('publicKey'); },
      getClientExtensionResults: function () { return {}; },
      toJSON: function () {
        return {
          id: credential.id,
          rawId: b64urlEncode(toArrayBuffer(credential.rawId) || new ArrayBuffer(0)),
          type: credential.type || 'public-key',
          response: {
            clientDataJSON: b64urlEncode(assertion.clientDataJSON || new ArrayBuffer(0)),
            authenticatorData: b64urlEncode(assertion.authenticatorData || new ArrayBuffer(0)),
            signature: b64urlEncode(assertion.signature || new ArrayBuffer(0)),
            userHandle: assertion.userHandle ? b64urlEncode(assertion.userHandle) : null,
          },
          clientExtensionResults: {},
        };
      },
    };
    credential.response = assertion;
    credential.getClientExtensionResults = function () { return {}; };
    credential.toJSON = assertion.toJSON;
    return credential;
  }

  var PKC = (typeof PublicKeyCredential !== 'undefined' && PublicKeyCredential)
    ? PublicKeyCredential
    : (window.PublicKeyCredential = function PublicKeyCredential() {});
  PKC.isUserVerifyingPlatformAuthenticatorAvailable = function () {
    return callNative('isAvailable', {}, null).then(function (result) {
      return Boolean(result && result.available);
    }).catch(function () { return false; });
  };

  var creds = navigator.credentials;
  if (!creds || typeof creds !== 'object') {
    creds = navigator.credentials = {};
  }
  var originalCreate = typeof creds.create === 'function' ? creds.create.bind(creds) : null;
  var originalGet = typeof creds.get === 'function' ? creds.get.bind(creds) : null;
  creds.create = function (options) {
    var opts = options || {};
    if (!opts.publicKey) {
      return originalCreate ? originalCreate(opts) : Promise.reject(domError('NotSupportedError', 'credentials.create unavailable'));
    }
    var signal = opts.signal || null;
    if (signal && signal.aborted) return Promise.reject(domError('AbortError', 'operation aborted'));
    return callNative('create', { publicKey: serializeValue(opts.publicKey) }, signal).then(function (result) {
      return buildAttestationCredential(result);
    });
  };
  creds.get = function (options) {
    var opts = options || {};
    if (!opts.publicKey) {
      return originalGet ? originalGet(opts) : Promise.reject(domError('NotSupportedError', 'credentials.get unavailable'));
    }
    var signal = opts.signal || null;
    if (signal && signal.aborted) return Promise.reject(domError('AbortError', 'operation aborted'));
    return callNative('get', { publicKey: serializeValue(opts.publicKey) }, signal).then(function (result) {
      return buildAssertionCredential(result);
    });
  };
})();
// END_SHIM
"""
}
