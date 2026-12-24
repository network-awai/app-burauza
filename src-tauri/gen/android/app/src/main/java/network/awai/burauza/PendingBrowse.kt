package network.awai.burauza

/**
 * Delivers a cold-start ACTION_VIEW URL to the browser WebView (AWAI-4685).
 *
 * wry (android/main_pipe.rs, create_webview) calls WryActivity.setWebView, which runs
 * MainActivity.onWebViewCreate, and only afterwards issues the app's own
 * loadUrlMainThread(appUrl), itself a post to the main thread. A loadUrl posted from
 * onWebViewCreate therefore ran first and was overwritten by the app URL: a cold
 * `am start -a VIEW -d https://...` showed the app's default 履歴 screen instead of
 * the page.
 *
 * This waits until the WebView reports a URL (Chromium sets it as soon as wry's
 * loadUrl is issued) and then loads the intent URL, so the intent navigation is
 * always the last one. It gives up waiting after [MAX_ATTEMPTS] and loads anyway.
 * No android.* imports, so the ordering is unit-tested on the JVM.
 */
class PendingBrowse(private val host: Host) {

  interface Host {
    /** The WebView's current URL, or null while nothing has been loaded. */
    fun currentUrl(): String?
    fun load(url: String)
    fun postDelayed(delayMs: Long, action: () -> Unit)
  }

  fun deliver(url: String) = attempt(url, 0)

  private fun attempt(url: String, n: Int) {
    if (host.currentUrl().isNullOrEmpty() && n < MAX_ATTEMPTS) {
      host.postDelayed(if (n == 0) 0 else RETRY_MS) { attempt(url, n + 1) }
      return
    }
    host.load(url)
  }

  companion object {
    const val MAX_ATTEMPTS = 100
    const val RETRY_MS = 20L
  }
}
