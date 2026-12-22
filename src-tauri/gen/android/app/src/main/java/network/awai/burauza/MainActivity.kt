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
import network.awai.burauza.webauthn.WebAuthnShim
import kotlin.math.max

class MainActivity : TauriActivity() {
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
      WebViewCompat.addDocumentStartJavaScript(webView, WebAuthnShim.SHIM_JS, setOf("https://*"))
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    AwaiShellPlugin.remember(intent)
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
  }
  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    SystemBars.applyForUiMode(this, newConfig)
  }
}
