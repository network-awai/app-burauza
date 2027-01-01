package network.awai.burauza

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat

/**
 * The WebView that shows web pages (AWAI-3525).
 *
 * Tauri's own WebView draws the app and carries its bridge (window.ipc, __TAURI__ and the app's
 * commands). A page must not share it, so every page is loaded here, in a plain WebView that lies
 * on top of the app. [prepare] adds what a page may have: passkeys, and nothing else.
 *
 * Above both lies the [AddressBar] (AWAI-5135). [PageAddress] decides which address it shows.
 *
 * Android's back key goes back in the page first and closes the page at its first entry.
 */
class PageView(private val activity: AppCompatActivity, private val prepare: (WebView) -> Unit) : AddressBar.Actions {
  private var page: WebView? = null
  private val address = PageAddress()
  private var app: View? = null
  private lateinit var root: LinearLayout
  private lateinit var bar: AddressBar
  private lateinit var stage: FrameLayout
  private lateinit var notice: TextView
  private lateinit var message: PageMessage
  /** The key that was used up when it went down. Its way up belongs to nobody else. */
  private var usedKey = KeyEvent.KEYCODE_UNKNOWN
  private var chosen: ValueCallback<Array<Uri>>? = null

  // Must be registered before the activity starts, so this class is created in a field of the activity.
  private val chooser = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
    chosen?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
    chosen = null
  }

  private val back = object : OnBackPressedCallback(false) {
    override fun handleOnBackPressed() = this@PageView.back()
  }

  /** Call after the activity's own onCreate, so that this callback is asked before the app's. */
  fun attach() = activity.onBackPressedDispatcher.addCallback(activity, back)

  /** The window: the row, and below it the app's own WebView [view] with the page on top. */
  fun around(view: View): View {
    if (!::root.isInitialized) build()
    app?.let(stage::removeView)
    app = view
    stage.addView(view, 0, fill())
    view.requestFocus()
    return root
  }

  private fun build() {
    bar = AddressBar(activity, this)
    stage = FrameLayout(activity)
    message = PageMessage(activity) { address.failure?.let { open(it.url) } }.apply { visibility = View.GONE }
    notice = TextView(activity).apply {
      visibility = View.GONE
      textSize = 14f
      val space = (12 * resources.displayMetrics.density).toInt()
      setPadding(space, space, space, space)
      ViewCompat.setAccessibilityLiveRegion(this, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE)
      setOnClickListener { say(null) }
    }
    stage.addView(message, fill())
    stage.addView(notice, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
    root = LinearLayout(activity).apply {
      orientation = LinearLayout.VERTICAL
      addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
      addView(stage, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }
    colours()
  }

  /** The address to open again when Android starts the activity anew. */
  val current: String? get() = address.shown

  /** [url] has passed [BrowseUrl], or is the address of a page that failed here. */
  fun open(url: String) {
    val view = page ?: create().also { page = it }
    back.isEnabled = true
    address.start(url)
    refresh()
    view.loadUrl(url)
    view.requestFocus()
    watch()
  }

  override fun typed(url: String) = open(url)

  override fun refused(reason: AddressInput.Reason) = say(activity.getString(when (reason) {
    AddressInput.Reason.NOT_AN_ADDRESS -> R.string.typed_not_an_address
    AddressInput.Reason.OTHER_SCHEME -> R.string.typed_other_scheme
    AddressInput.Reason.NUMBERS -> R.string.typed_numbers
    AddressInput.Reason.ACCOUNT -> R.string.typed_account
    AddressInput.Reason.MALFORMED -> R.string.typed_malformed
  }))

  override fun edited() = say(null)

  override fun leave() {
    when {
      address.failure != null -> message.requestFocus()
      page != null -> page?.requestFocus()
      else -> app?.requestFocus()
    }
  }

  override fun back() {
    val view = page ?: return
    leave()
    val failure = address.failure
    address.dismissFailure()
    when {
      // The page before the failed one never went away.
      failure != null && !failure.replaced -> if (address.open != null) { refresh(); leave() } else close()
      view.canGoBack() -> { refresh(); leave(); view.goBack() }
      else -> close()
    }
  }

  override fun reload() {
    val view = page ?: return
    val open = address.open
    val again = address.failure?.url ?: address.loading.takeIf { open == null }
    if (again != null) return open(again)
    view.reload()
    leave()
  }

  override fun close() {
    back.isEnabled = false
    chosen?.onReceiveValue(null)
    chosen = null
    val view = page ?: return
    page = null
    endQuestion()
    address.closed()
    bar.hideKeyboard()
    app?.visibility = View.VISIBLE
    app?.requestFocus()
    (view.parent as? ViewGroup)?.removeView(view)
    view.destroy()
    bar.progress(100)
    refresh()
  }

  /** The keys of a PC. Returns true if the key was for the row; a page never sees it then. */
  fun key(event: KeyEvent): Boolean {
    if (event.action == KeyEvent.ACTION_UP && event.keyCode == usedKey) { usedKey = KeyEvent.KEYCODE_UNKNOWN; return true }
    if (event.action != KeyEvent.ACTION_DOWN || !::root.isInitialized) return false
    val action: () -> Unit = when {
      event.keyCode == KeyEvent.KEYCODE_L && event.hasModifiers(KeyEvent.META_CTRL_ON) -> bar::edit
      page == null -> return false
      event.keyCode == KeyEvent.KEYCODE_F5 && event.hasNoModifiers() -> ::reload
      event.keyCode == KeyEvent.KEYCODE_R && event.hasModifiers(KeyEvent.META_CTRL_ON) -> ::reload
      event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT && event.hasModifiers(KeyEvent.META_ALT_ON) -> ::back
      else -> return false
    }
    usedKey = event.keyCode
    if (event.repeatCount == 0) action()
    return true
  }

  /** The row used this key itself, and the focus may be in the page before the key comes up again. */
  fun used(event: KeyEvent, wasEditing: Boolean) {
    if (event.action == KeyEvent.ACTION_DOWN && wasEditing && !bar.editing) usedKey = event.keyCode
  }

  /** Nobody used this key, and it goes no further, see [EscapeKey]. The start screen keeps its keys as they are. */
  fun unused(event: KeyEvent) = page != null && EscapeKey.endsHere(event.keyCode, event.metaState)

  val editing get() = ::root.isInitialized && bar.editing

  fun colours() {
    if (!::root.isInitialized) return
    bar.colours()
    message.colours()
    root.setBackgroundColor(ContextCompat.getColor(activity, R.color.awai_background))
    notice.setBackgroundColor(ContextCompat.getColor(activity, R.color.awai_surface))
    notice.setTextColor(ContextCompat.getColor(activity, R.color.awai_text))
  }

  private fun refresh() {
    val failure = address.failure
    // Behind a page, the app's own screen is out of reach of the keyboard and of a screen reader.
    app?.visibility = if (page == null) View.VISIBLE else View.INVISIBLE
    bar.show(address.shown, page != null)
    if (failure != null) {
      say(null)
      message.show(failure)
    }
    page?.visibility = if (failure == null) View.VISIBLE else View.INVISIBLE
    if (failure == null && message.visibility == View.VISIBLE) {
      if (message.hasFocus()) leave()
      message.visibility = View.GONE
    }
  }

  private fun say(text: String?) {
    notice.text = text
    notice.visibility = if (text == null) View.GONE else View.VISIBLE
  }

  /** Says so when a site takes long to answer, and when it answers without a page. */
  private val slow = object : Runnable {
    override fun run() {
      val view = page ?: return
      val url = address.loading ?: return
      val ended = view.progress == 100
      if (ended) address.ended()
      if (!bar.editing) say(activity.getString(if (ended) R.string.page_nothing else R.string.page_waiting, AddressText.of(url).site))
      if (!ended) root.postDelayed(this, 1000)
    }
  }

  private fun watch() {
    root.removeCallbacks(slow)
    root.postDelayed(slow, 1500)
  }

  /**
   * The system asks the person about a passkey in windows on top of this one. WebView does not take the question back when
   * the page that asked has gone, so it is closed here: when another page starts, when the page is closed, and when its
   * process dies (`MainActivity.pageProcessGone`). It would otherwise make a passkey that no page ever hears of.
   *
   * A gap stays. Between the page's request and the system's window there is a short moment in which nothing is there to
   * close. If the page goes away in it, the question still comes up. It names the site that asked, and its answer reaches
   * no other page.
   */
  fun endQuestion() {
    val task = activity.getSystemService(ActivityManager::class.java).appTasks.mapNotNull { it.taskInfo }.find { it.taskId == activity.taskId }
    if (task == null || !task.isVisible || task.topActivity?.packageName == activity.packageName || chosen != null) return
    activity.startActivity(Intent(activity, activity.javaClass).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
  }

  private fun fill() = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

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
      override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        if (!BrowseUrl.isWeb(request.url.toString())) return true
        if (request.isForMainFrame) { address.goes(request.url.toString()); watch() }
        return false
      }

      // Another page, not the same one under a new address.
      override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        if (view === page) endQuestion()
      }

      // Called when a page has taken the place of the one before, and when a page changes its own address.
      override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        if (view !== page) return
        address.arrived(url)
        if (!bar.editing) say(null)
        refresh()
      }

      override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (view !== page || !request.isForMainFrame) return
        val name = error.description?.toString().orEmpty()
        address.failed(request.url.toString(), PageAddress.cause(name), error = name)
        refresh()
      }

      // No way past it: the page stays closed, and the message says why.
      override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
        if (view === page && address.certificateRefused(error.url, error.primaryError)) refresh()
      }

      override fun onFormResubmission(view: WebView, dontResend: Message, resend: Message) {
        dontResend.sendToTarget()
        address.ended()
        say(activity.getString(R.string.page_resend))
      }

      // The page had this key first and did not use it. WebView's own answer is to give it to Android.
      override fun onUnhandledKeyEvent(view: WebView, event: KeyEvent) {
        if (!unused(event)) super.onUnhandledKeyEvent(view, event)
      }

      // The page's process ended (memory, a crash in the page). Without this the whole app would end.
      override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        if (view === page) close()
        return true
      }
    }
    view.webChromeClient = object : WebChromeClient() {
      override fun onProgressChanged(view: WebView, percent: Int) {
        if (view === page) bar.progress(percent)
      }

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
    stage.addView(view, stage.indexOfChild(message), fill())
    return view
  }
}
