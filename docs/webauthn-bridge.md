# GMS-free WebAuthn bridge (AWAI-4683 / AWAI-4593 Track 3B)

Burauza bridges the WebAuthn JavaScript API to Android CredentialManager without Google Play Services, so https pages on Awai OS 17 (LineageOS 24.0, SystemWebView 157) can use passkeys registered by the Kagitaba provider (Track 3A) instead of falling back to the WebAuthn-less Jelly browser.

## How it works

- WebView's own passkey support (WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER) stays off. It works without Play Services, but it needs the permission CREDENTIAL_MANAGER_SET_ORIGIN, which the app does not declare; switched on without it, a page that asks for a passkey closes the app (AWAI-5140). A page that the shim does not serve (http://localhost, a frame) gets NotSupportedError from WebView. credentials-play-services-auth is deliberately not a dependency.
- The native bridge in network.awai.burauza.webauthn.WebAuthnBridge is registered through WebViewCompat.addWebMessageListener (name __awai_webauthn__, https origins, main frame only). addJavascriptInterface is not used. Every request is re-validated natively before CredentialManager is touched.
- The JavaScript shim in WebAuthnShim.kt is injected with addDocumentStartJavaScript under the Chromium origin rule "*" (bare "https://*" is not a valid OriginMatcher rule and crashed cold launch, AWAI-4685); the shim returns early unless the document is a top-level https page, and WebAuthnBridge rejects any message whose sourceOrigin is not https. It wraps navigator.credentials.create and navigator.credentials.get only when publicKey options are supplied, serializes ArrayBuffer and typed-array fields to base64url JSON, and rebuilds standard PublicKeyCredential objects with AuthenticatorAttestationResponse or AuthenticatorAssertionResponse helpers. Calls without publicKey pass through to the browser default. An already-aborted AbortSignal rejects with AbortError, and abort during a call cancels the native request. The bridge posts its answer as a message with bytes on the listener object; the shim listens there and settles the promise, so a refusal reaches the page at once (AWAI-5135).
- PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable() resolves true only when Android 14 or newer exposes CredentialManager and at least one enabled CredentialProviderService exists. It resolves false cleanly in every other case.

## Origin pinning

The native side reads the page URL from the WebView and never trusts a JavaScript-supplied origin. WebAuthnOriginPolicy requires an https URL with a non-IP host, rejects userinfo, and validates rp.id for create or rpId for get against the page host. The RP ID must equal the host or be a registrable parent domain of the host. Bare public suffixes such as network, com, and co.uk, IP literals, sibling subdomains, and cross-origin values such as evil.com or notawai.network are rejected with SecurityError before any provider is contacted.

## Error mapping

AndroidX credential exceptions map to standard WebAuthn DOMException names in WebAuthnErrors. Cancellation and no-create-option failures become NotAllowedError. Unsupported failures become NotSupportedError. SecurityException and provider SecurityError values become SecurityError. Provider-supplied DOM errors keep their normalized DOM name. Unknown failures fail closed to NotAllowedError.

## Browser routing

AndroidManifest.xml declares android.permission.INTERNET and registers a BROWSABLE ACTION_VIEW filter for https and http on network.awai.burauza.MainActivity. Awai OS and AwaiHome can therefore route https://auth.awai.network and https://awai.network/link/ to Burauza. The bridge itself still refuses http pages natively. MainActivity validates incoming ACTION_VIEW URLs with BrowseUrl on both cold start and warm start, loads valid http/https targets into the browser WebView, and drops javascript:, file:, data:, and malformed values fail-closed. Existing awai:// shell routing in AwaiShellPlugin is unchanged. Gradle uses useLegacyPackaging = false so JNI libraries are stored uncompressed for the RC 148 packaging step, and llvm-readelf shows 0x4000 LOAD alignment on both ABIs.

## RC 148 readiness

| Item | Value |
|---|---|
| applicationId | network.awai.burauza |
| versionCode shown by the local debug build | 1000 from generated tauri.properties |
| versionName shown by the local debug build | 0.1.0 |
| BROWSABLE activity component | network.awai.burauza.MainActivity |
| Native ABIs in the local universal debug APK | arm64-v8a, x86_64 |
| Credentials library | androidx.credentials:credentials:1.5.0 core only |
| WebKit library | androidx.webkit:webkit:1.14.0 |
| Signing in this build | Android debug signer (CN=Android Debug) |
| Release signing | none configured in this repo; release APKs remain unsigned until the owner signing role is assigned |

The local verification build was a universal debug APK containing both arm64-v8a and x86_64 native libraries. It is suitable for device bring-up and provider pairing tests, and it is not the RC 148 release artifact.

## Tests

- Kotlin JVM tests cover origin rejection, RP ID matching, registrable-domain handling, error mapping, and bridge JSON envelopes under src/test/java/network/awai/burauza/webauthn/.
- test/unit/webauthn-shim.test.ts evaluates the canonical shim from WebAuthnShim.kt against a fake native port and pins create, get, error-name, availability, abort, and pass-through behavior.
