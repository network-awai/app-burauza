package network.awai.burauza.webauthn

import android.content.Context
import android.os.Build
import android.os.CancellationSignal
import android.webkit.WebView
import androidx.credentials.CreateCredentialResponse
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialException
import androidx.webkit.WebViewCompat
import java.util.concurrent.Executors
import org.json.JSONObject

/**
 * GMS-free WebAuthn bridge: WebView page -> AndroidX CredentialManager (AWAI-4683).
 *
 * Transport is a WebMessageListener (preferred over addJavascriptInterface). The
 * listener name is fixed and the allowed-origin rule only admits https origins;
 * every message is then re-validated natively against the WebView's current
 * main-frame URL. A JavaScript-supplied origin string is never trusted.
 *
 * Only androidx.credentials core is used. credentials-play-services-auth is
 * deliberately absent so the bridge works on GMS-free Awai OS (SystemWebView 157
 * has no Play Services FIDO2 stack). SystemWebView's own WebAuthenticationSupport
 * is enabled separately in MainActivity; Chromium delegates to the platform
 * CredentialManager there when it can, and this bridge covers the remaining path.
 */
object WebAuthnBridge {

  const val LISTENER_NAME = "__awai_webauthn__"

  private val executor = Executors.newCachedThreadPool { runnable ->
    Thread(runnable, "awai-webauthn").apply { isDaemon = true }
  }

  private val signals = java.util.concurrent.ConcurrentHashMap<String, CancellationSignal>()

  /**
   * Registers the bridge on [webView]. Must be called on the main thread
   * (addWebMessageListener requires the WebView thread). No-op when the
   * WEB_MESSAGE_LISTENER feature is unavailable, so older WebViews fail closed.
   */
  fun install(webView: WebView) {
    try {
      WebViewCompat.addWebMessageListener(
        webView,
        LISTENER_NAME,
        WebAuthnOriginRules.ALLOWED_ORIGIN_RULES,
      ) { view, message, sourceOrigin, isMainFrame, replyProxy ->
        if (!isMainFrame) {
          replyProxy.postMessage(errorJson("", "SecurityError", "webauthn bridge is main-frame only").toByteArray(Charsets.UTF_8))
          return@addWebMessageListener
        }
        val data = message.data ?: run {
          replyProxy.postMessage(errorJson("", "SecurityError", "empty bridge message").toByteArray(Charsets.UTF_8))
          return@addWebMessageListener
        }
        // AWAI-4685: the rule set is "*", so https-only is enforced here.
        if (!WebAuthnOriginRules.isAllowedSourceOrigin(sourceOrigin?.toString())) {
          replyProxy.postMessage(errorJson("", "SecurityError", "webauthn bridge is https-only").toByteArray(Charsets.UTF_8))
          return@addWebMessageListener
        }
        handle(view, data) { reply -> replyProxy.postMessage(reply.toByteArray(Charsets.UTF_8)) }
      }
    } catch (_: Exception) {
      // Feature missing or already registered. Fail closed: no shim surface.
    }
  }

  /**
   * Handles one bridge request. [reply] is invoked exactly once. Kept internal
   * (not private) so JVM tests can drive the JSON/origin logic with a fake
   * page URL provider and a fake CredentialManager boundary is avoided by
   * testing [handle] only through [WebAuthnOriginPolicy] in unit tests.
   */
  internal fun handle(webView: WebView, raw: String, reply: (String) -> Unit) {
    val request = try {
      JSONObject(raw)
    } catch (_: Exception) {
      reply(errorJson("", "SecurityError", "malformed bridge message"))
      return
    }
    val id = request.optString("id", "")
    val op = request.optString("op", "")
    // Native URL capture: the WebView URL on this (main) thread is authoritative.
    val pageUrl = webView.url ?: ""
    when (op) {
      "isAvailable" -> reply(okJson(id, JSONObject().put("available", isAvailable(webView.context))))
      "create" -> handleCreate(webView.context, pageUrl, id, request, reply)
      "get" -> handleGet(webView.context, pageUrl, id, request, reply)
      "cancel" -> {
        signals.remove(id)?.cancel()
        reply(okJson(id, JSONObject()))
      }
      else -> reply(errorJson(id, "NotSupportedError", "unknown bridge operation"))
    }
  }

  private fun handleCreate(context: Context, pageUrl: String, id: String, request: JSONObject, reply: (String) -> Unit) {
    val options = request.optJSONObject("publicKey")
      ?: return reply(errorJson(id, "NotSupportedError", "missing publicKey options"))
    val rpId = options.optJSONObject("rp")?.optString("id")?.takeIf { it.isNotBlank() }
    val verdict = WebAuthnOriginPolicy.validateRpId(pageUrl, rpId)
    if (verdict !is WebAuthnOriginPolicy.Verdict.Allowed) {
      val reason = (verdict as WebAuthnOriginPolicy.Verdict.Rejected).reason
      return reply(errorJson(id, WebAuthnErrors.SECURITY, "rpId rejected: $reason"))
    }
    if (!isAvailable(context)) {
      return reply(errorJson(id, "NotSupportedError", "credential manager unavailable"))
    }
    val signal = CancellationSignal()
    signals[id] = signal
    val credentialRequest = CreatePublicKeyCredentialRequest(options.toString())
    val manager = CredentialManager.create(context)
    try {
      manager.createCredentialAsync(context, credentialRequest, signal, executor, object : CredentialManagerCallback<CreateCredentialResponse, CreateCredentialException> {
        override fun onResult(response: CreateCredentialResponse) {
          signals.remove(id)
          val pk = response as? CreatePublicKeyCredentialResponse
          val json = pk?.registrationResponseJson
          if (json.isNullOrBlank()) {
            reply(errorJson(id, "NotAllowedError", "empty registration response"))
          } else {
            reply(okJson(id, JSONObject(json)))
          }
        }

        override fun onError(error: CreateCredentialException) {
          signals.remove(id)
          val name = if (WebAuthnErrors.isNoCredential(error)) WebAuthnErrors.NOT_ALLOWED else WebAuthnErrors.forCreate(error)
          reply(errorJson(id, name, error.message ?: "create failed"))
        }
      })
    } catch (error: Exception) {
      signals.remove(id)
      reply(errorJson(id, WebAuthnErrors.forCreate(error), error.message ?: "create failed"))
    }
  }

  private fun handleGet(context: Context, pageUrl: String, id: String, request: JSONObject, reply: (String) -> Unit) {
    val options = request.optJSONObject("publicKey")
      ?: return reply(errorJson(id, "NotSupportedError", "missing publicKey options"))
    val rpId = options.optString("rpId")?.takeIf { it.isNotBlank() }
    val verdict = WebAuthnOriginPolicy.validateRpId(pageUrl, rpId)
    if (verdict !is WebAuthnOriginPolicy.Verdict.Allowed) {
      val reason = (verdict as WebAuthnOriginPolicy.Verdict.Rejected).reason
      return reply(errorJson(id, WebAuthnErrors.SECURITY, "rpId rejected: $reason"))
    }
    if (!isAvailable(context)) {
      return reply(errorJson(id, "NotSupportedError", "credential manager unavailable"))
    }
    val signal = CancellationSignal()
    signals[id] = signal
    val getRequest = GetCredentialRequest(listOf(GetPublicKeyCredentialOption(options.toString())))
    val manager = CredentialManager.create(context)
    try {
      manager.getCredentialAsync(context, getRequest, signal, executor, object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
        override fun onResult(response: GetCredentialResponse) {
          signals.remove(id)
          val credential = response.credential as? PublicKeyCredential
          val json = credential?.authenticationResponseJson
          if (json.isNullOrBlank()) {
            reply(errorJson(id, "NotAllowedError", "empty authentication response"))
          } else {
            reply(okJson(id, JSONObject(json)))
          }
        }

        override fun onError(error: GetCredentialException) {
          signals.remove(id)
          val name = if (WebAuthnErrors.isNoCredential(error)) WebAuthnErrors.NOT_ALLOWED else WebAuthnErrors.forGet(error)
          reply(errorJson(id, name, error.message ?: "get failed"))
        }
      })
    } catch (error: Exception) {
      signals.remove(id)
      reply(errorJson(id, WebAuthnErrors.forGet(error), error.message ?: "get failed"))
    }
  }

  /**
   * True only when Android 14+ CredentialManager exists AND at least one enabled
   * CredentialProviderService can serve public-key credentials. Any failure is
   * reported as unavailable so isUserVerifyingPlatformAuthenticatorAvailable()
   * resolves false cleanly instead of throwing.
   */
  fun isAvailable(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
    return try {
      CredentialManager.create(context)
      hasPublicKeyProvider(context)
    } catch (_: Exception) {
      false
    }
  }

  private fun hasPublicKeyProvider(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
    return try {
      val intent = android.content.Intent("android.service.credentials.CredentialProviderService")
      val services = context.packageManager.queryIntentServices(intent, android.content.pm.PackageManager.GET_META_DATA)
      val manager = context.getSystemService(android.credentials.CredentialManager::class.java)
      services.any { resolve ->
        val component = android.content.ComponentName(resolve.serviceInfo.packageName, resolve.serviceInfo.name)
        manager?.isEnabledCredentialProviderService(component) == true
      }
    } catch (_: Exception) {
      false
    }
  }

  internal fun errorJson(id: String, errorName: String, message: String): String =
    JSONObject().put("id", id).put("ok", false).put("errorName", errorName).put("errorMessage", message).toString()

  internal fun okJson(id: String, payload: JSONObject): String =
    JSONObject().put("id", id).put("ok", true).put("result", payload).toString()
}
