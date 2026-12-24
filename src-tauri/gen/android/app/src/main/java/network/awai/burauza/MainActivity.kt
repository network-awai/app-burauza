package network.awai.burauza

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.webkit.WebView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import network.awai.shell.AwaiShellPlugin
import network.awai.systembars.SystemBars
import network.awai.burauza.webauthn.WebAuthnBridge
import network.awai.burauza.webauthn.WebAuthnOriginRules
import network.awai.burauza.webauthn.WebAuthnShim
import kotlin.math.max

class MainActivity : TauriActivity() {
  @Volatile private var browserWebView: WebView? = null
  @Volatile private var pendingBrowseUrl: String? = null

  /**
   * AWAI-4683 blocker b: an ACTION_VIEW https/http intent (cold or warm) must
   * navigate the browser WebView. awai:// intents keep the existing shell routing
   * via AwaiShellPlugin. Only BrowseUrl-validated http/https URLs ever load;
   * javascript:/file:/data: and malformed values are dropped fail-closed.
   */
  private fun routeBrowseIntent(intent: Intent?) {
    if (intent?.action != Intent.ACTION_VIEW) return
    val raw = intent.data?.toString() ?: return
    val verdict = BrowseUrl.validate(raw)
    if (verdict !is BrowseUrl.Verdict.Allowed) return
    val target = browserWebView
    if (target != null) {
      target.post { target.loadUrl(verdict.url) }
    } else {
      pendingBrowseUrl = verdict.url
    }
  }

  override fun onWebViewCreate(webView: WebView) {
    super.onWebViewCreate(webView)
    // AWAI-4683 GMS-free WebAuthn: on AOSP SystemWebView 157 without Play Services
    // Chromium has no FIDO2 stack of its own. FOR_BROWSER tells Chromium to delegate
    // WebAuthn to the platform CredentialManager when the WebView supports it; the
    // native bridge below remains the authoritative, origin-pinned path and fails
    // closed when no CredentialProviderService is enabled.
    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) {
      WebSettingsCompat.setWebAuthenticationSupport(
        webView.settings,
        WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER,
      )
    }
    WebAuthnBridge.install(webView)
    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
      // AWAI-4685: "https://*" is not a valid Chromium origin rule and crashed cold launch.
      WebViewCompat.addDocumentStartJavaScript(webView, WebAuthnShim.SHIM_JS, WebAuthnOriginRules.ALLOWED_ORIGIN_RULES)
    }
    browserWebView = webView
    pendingBrowseUrl?.let { url ->
      pendingBrowseUrl = null
      // AWAI-4685: wry issues the app's own loadUrl after this callback returns, so a
      // plain post here was overwritten on cold start. PendingBrowse waits for it.
      PendingBrowse(object : PendingBrowse.Host {
        override fun currentUrl(): String? = webView.url
        override fun load(url: String) = webView.loadUrl(url)
        override fun postDelayed(delayMs: Long, action: () -> Unit) { webView.postDelayed({ action() }, delayMs) }
      }).deliver(url)
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    AwaiShellPlugin.remember(intent)
    routeBrowseIntent(intent)
    super.onCreate(savedInstanceState)
    val content = findViewById<View>(android.R.id.content)
    ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
      val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
      val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
      view.setPadding(bars.left, bars.top, bars.right, max(bars.bottom, ime.bottom))
      insets
    }
    SystemBars.applyForUiMode(this, resources.configuration)
    ViewCompat.requestApplyInsets(content)
  }
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    AwaiShellPlugin.remember(intent)
    routeBrowseIntent(intent)
  }
  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    SystemBars.applyForUiMode(this, newConfig)
  }
}
