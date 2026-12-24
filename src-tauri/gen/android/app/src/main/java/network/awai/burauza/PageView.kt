package network.awai.burauza

import android.annotation.SuppressLint
import android.net.Uri
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

/**
 * The WebView that shows web pages (AWAI-3525).
 *
 * Tauri's own WebView draws the app and carries its bridge (window.ipc, __TAURI__ and the app's
 * commands). A page must not share it, so every page is loaded here, in a plain WebView that lies
 * on top of the app. [prepare] adds what a page may have: the passkey listener, and nothing else.
 *
 * Android's back key goes back in the page first and closes the page at its first entry.
 */
class PageView(private val activity: AppCompatActivity, private val prepare: (WebView) -> Unit) {
  private var page: WebView? = null
  private var chosen: ValueCallback<Array<Uri>>? = null

  // Must be registered before the activity starts, so this class is created in a field of the activity.
  private val chooser = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
    chosen?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
    chosen = null
  }

  private val back = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() {
      val view = page ?: return
      if (view.canGoBack()) view.goBack() else close()
    }
  }

  /** Call after the activity's own onCreate, so that this callback is asked before the app's. */
  fun attach() = activity.onBackPressedDispatcher.addCallback(activity, back)

  /** [url] has passed [BrowseUrl]. */
  fun open(url: String) {
    val view = page ?: create().also { page = it }
    back.isEnabled = true
    view.loadUrl(url)
    view.requestFocus()
  }

  fun close() {
    back.isEnabled = false
    chosen?.onReceiveValue(null)
    chosen = null
    val view = page ?: return
    page = null
    (view.parent as? ViewGroup)?.removeView(view)
    view.destroy()
  }

  fun pause() { page?.onPause() }
  fun resume() { page?.onResume() }

  @SuppressLint("SetJavaScriptEnabled")
  private fun create(): WebView {
    val view = WebView(activity)
    view.settings.apply {
      javaScriptEnabled = true
      domStorageEnabled = true
      allowFileAccess = false
      allowContentAccess = false
      mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    }
    view.webViewClient = object : WebViewClient() {
      override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
        !BrowseUrl.isWeb(request.url.toString())

      // The page's process ended (memory, a crash in the page). Without this the whole app would end.
      override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        if (view === page) close()
        return true
      }
    }
    view.webChromeClient = object : WebChromeClient() {
      override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
        chosen?.onReceiveValue(null)
        chosen = callback
        return runCatching { chooser.launch(params.createIntent()) }.onFailure {
          chosen = null
          callback.onReceiveValue(null)
        }.isSuccess
      }
    }
    prepare(view)
    activity.findViewById<FrameLayout>(android.R.id.content)
      .addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    return view
  }
}
