package network.awai.burauza

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.webkit.WebView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import network.awai.shell.AwaiShellPlugin
import network.awai.systembars.SystemBars
import network.awai.webview.FormServiceOff
import network.awai.burauza.webauthn.WebAuthnBridge
import network.awai.burauza.webauthn.WebAuthnOriginRules
import network.awai.burauza.webauthn.WebAuthnShim
import kotlin.math.max

class MainActivity : TauriActivity() {
  private val page = PageView(this, ::preparePage)
  private var shellReady = false
  private var pendingBrowseUrl: String? = null

  /**
   * AWAI-4683 blocker b: an ACTION_VIEW https/http intent (cold or warm) opens the
   * page view. awai:// intents keep the existing shell routing via AwaiShellPlugin.
   * Only BrowseUrl-validated http/https URLs ever load; javascript:/file:/data: and
   * malformed values are dropped fail-closed.
   */
  private fun routeBrowseIntent(intent: Intent?) {
    if (intent?.action != Intent.ACTION_VIEW) return
    val raw = intent.data?.toString() ?: return
    val verdict = BrowseUrl.validate(raw)
    if (verdict !is BrowseUrl.Verdict.Allowed) return
    if (shellReady) page.open(verdict.url) else pendingBrowseUrl = verdict.url
  }

  /** What a web page gets besides the web itself: passkeys, checked per origin in WebAuthnBridge. */
  private fun preparePage(webView: WebView) {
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
  }

  override fun onWebViewCreate(webView: WebView) {
    super.onWebViewCreate(webView)
    // This WebView shows the app only (AWAI-3525). wry puts it into the window after this callback,
    // which would drop a page that is already there; a page asked for at a cold start waits for that.
    webView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
      override fun onViewAttachedToWindow(v: View) {
        v.removeOnAttachStateChangeListener(this)
        v.post {
          shellReady = true
          pendingBrowseUrl?.let { pendingBrowseUrl = null; page.open(it) }
        }
      }
      override fun onViewDetachedFromWindow(v: View) = Unit
    })
  }

  /** wry puts the app's WebView into the window with this call. It goes below the address row. */
  override fun setContentView(view: View?) = super.setContentView(view?.let(page::around))

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    if (page.key(event)) return true
    val editing = page.editing
    return super.dispatchKeyEvent(event).also { page.used(event, editing) }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    // Before the first WebView: it also holds for the pages of other sites, which share the process.
    FormServiceOff.apply()
    AwaiShellPlugin.remember(intent)
    // Android starts the activity anew, for example for a new text size: the page that was open, not the first link again.
    if (savedInstanceState == null) routeBrowseIntent(intent)
    else pendingBrowseUrl = (BrowseUrl.validate(savedInstanceState.getString(PAGE)) as? BrowseUrl.Verdict.Allowed)?.url
    super.onCreate(savedInstanceState)
    page.attach()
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
  override fun onSaveInstanceState(outState: Bundle) {
    super.onSaveInstanceState(outState)
    outState.putString(PAGE, page.current)
  }
  override fun onPause() { page.pause(); super.onPause() }
  override fun onResume() { super.onResume(); page.resume() }
  override fun onDestroy() { page.close(); super.onDestroy() }
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    AwaiShellPlugin.remember(intent)
    routeBrowseIntent(intent)
  }
  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    SystemBars.applyForUiMode(this, newConfig)
    page.colours()
  }

  private companion object {
    const val PAGE = "network.awai.burauza.page"
  }
}
