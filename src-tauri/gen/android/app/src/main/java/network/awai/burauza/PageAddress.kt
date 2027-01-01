package network.awai.burauza

/**
 * Which address belongs to what the person sees (AWAI-5135).
 *
 * WebView.getUrl() already names a typed address while the page before it is still on the screen. So the row follows the
 * moment a page has really replaced the other ([arrived]), and a page that is still loading is only [loading].
 *
 * No android.* imports, so the order of events is tested on the JVM.
 */
class PageAddress {
  enum class Cause { CERTIFICATE, NO_SITE, OFFLINE, NO_ANSWER, UNENCRYPTED, OTHER }

  /** [detail]: the number of the certificate error. [error]: the name of the network error.
   * [replaced]: the failed page has an entry of its own in the page's history. Otherwise the page before it is still there. */
  data class Failure(val url: String, val cause: Cause, val detail: Int = 0, val error: String = "", val replaced: Boolean = false)

  /** The page that is open. */
  var open: String? = null
    private set
  var loading: String? = null
    private set
  var failure: Failure? = null
    private set

  /** The address in the row. A page that could not be opened is named too: its message covers the page before it. */
  val shown: String? get() = failure?.url ?: open

  /** [url], WebView's own idea of the address, if it belongs to the page that is on the screen. Otherwise null. */
  fun confirmed(url: String?): String? {
    fun site(of: String) = AddressText.of(of).let { it.site to it.unencrypted }
    return url?.takeIf { failure == null && open != null && site(it) == site(open!!) }
  }

  /** The person asks for [url]. */
  fun start(url: String) { loading = url; failure = null }

  /** The page itself goes to [url], or the server sends it on to there. */
  fun goes(url: String) { loading = url }

  /** A page is now on the screen under [url], or the page that is open changed its own address (history.pushState). */
  fun arrived(url: String) {
    val site = AddressText.of(url).site
    fun waitsFor(other: String) = open != null && AddressText.of(open!!).site == site && AddressText.of(other).site != site
    loading = loading?.takeIf(::waitsFor)
    failure = failure?.let { if (it.url == url) it.copy(replaced = true) else it.takeIf { f -> !f.replaced && waitsFor(f.url) } }
    open = url
  }

  fun failed(url: String, cause: Cause, detail: Int = 0, error: String = "") {
    failure = Failure(url, cause, detail, error)
    loading = null
  }

  /** A certificate is refused for the page or for a part of one. Returns true if the page that is loading comes from that site. */
  fun certificateRefused(url: String, detail: Int): Boolean {
    val target = loading ?: return false
    if (AddressText.of(target).site != AddressText.of(url).site) return false
    failed(target, Cause.CERTIFICATE, detail)
    return true
  }

  /** Nothing is loading any more, and no page came. */
  fun ended() { loading = null }

  fun dismissFailure() { failure = null }

  fun closed() { open = null; loading = null; failure = null }

  companion object {
    /** From the name of the network error, such as net::ERR_NAME_NOT_RESOLVED. */
    fun cause(error: String): Cause = when (error.removePrefix("net::")) {
      "ERR_NAME_NOT_RESOLVED", "ERR_NAME_RESOLUTION_FAILED" -> Cause.NO_SITE
      "ERR_INTERNET_DISCONNECTED", "ERR_NETWORK_CHANGED", "ERR_ADDRESS_UNREACHABLE", "ERR_NETWORK_ACCESS_DENIED" -> Cause.OFFLINE
      "ERR_TIMED_OUT", "ERR_CONNECTION_TIMED_OUT", "ERR_CONNECTION_REFUSED", "ERR_CONNECTION_RESET", "ERR_CONNECTION_CLOSED",
      "ERR_CONNECTION_FAILED", "ERR_EMPTY_RESPONSE" -> Cause.NO_ANSWER
      "ERR_CLEARTEXT_NOT_PERMITTED" -> Cause.UNENCRYPTED
      else -> if (error.contains("ERR_CERT_") || error.contains("ERR_SSL_")) Cause.CERTIFICATE else Cause.OTHER
    }
  }
}
