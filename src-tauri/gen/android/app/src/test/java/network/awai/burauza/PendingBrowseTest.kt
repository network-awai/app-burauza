package network.awai.burauza

import org.junit.Assert.assertEquals
import org.junit.Test

class PendingBrowseTest {

  /** A main-thread queue that runs posted actions in FIFO order, like Handler.post. */
  private class FakeWebView : PendingBrowse.Host {
    val queue = ArrayDeque<() -> Unit>()
    val loads = mutableListOf<String>()
    var url: String? = null
    override fun currentUrl() = url
    override fun load(url: String) { loads += url; this.url = url }
    override fun postDelayed(delayMs: Long, action: () -> Unit) { queue.addLast(action) }
    fun loadUrlMainThread(url: String) = queue.addLast { load(url) }
    fun drain(limit: Int = 1000) { var i = 0; while (queue.isNotEmpty() && i++ < limit) queue.removeFirst()() }
  }

  private val appUrl = "http://tauri.localhost/"
  private val intentUrl = "https://auth.awai.network/"

  @Test fun coldStartIntentUrlWinsOverWryAppLoad() {
    val web = FakeWebView()
    // wry order: setWebView -> onWebViewCreate (deliver), then loadUrlMainThread(appUrl).
    PendingBrowse(web).deliver(intentUrl)
    web.loadUrlMainThread(appUrl)
    web.drain()
    assertEquals(listOf(appUrl, intentUrl), web.loads)
    assertEquals(intentUrl, web.url)
  }

  @Test fun oldImmediatePostWasOverwritten() {
    // Documents the AWAI-4685 bug: a plain post from onWebViewCreate loses to wry.
    val web = FakeWebView()
    web.queue.addLast { web.load(intentUrl) }
    web.loadUrlMainThread(appUrl)
    web.drain()
    assertEquals(appUrl, web.url)
  }

  @Test fun alreadyLoadedWebViewLoadsImmediately() {
    val web = FakeWebView()
    web.url = appUrl
    PendingBrowse(web).deliver(intentUrl)
    assertEquals(listOf(intentUrl), web.loads)
  }

  @Test fun givesUpWaitingAndStillLoads() {
    val web = FakeWebView()
    PendingBrowse(web).deliver(intentUrl)
    web.drain()
    assertEquals(listOf(intentUrl), web.loads)
  }
}
