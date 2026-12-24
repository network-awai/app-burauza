package network.awai.burauza

/**
 * Fail-closed validation for incoming ACTION_VIEW browse URLs (AWAI-4683 blocker b).
 *
 * Only absolute http/https URLs with a valid host may navigate the browser WebView.
 * The auth/link flows use https; http is accepted for general browsing routing while
 * the WebAuthn bridge still refuses http pages natively. Everything else
 * (javascript:, file:, data:, about:, content:, awai:, missing scheme, IP-literal
 * hosts, userinfo, control characters, overlong input) is rejected.
 *
 * This file has no android.* imports so it is unit-testable on the JVM. It does not
 * parse with java.net.URI on purpose: the accepted shape is small and strict by hand.
 */
object BrowseUrl {

  const val MAX_LENGTH = 8192

  sealed class Verdict {
    data class Allowed(val url: String, val https: Boolean) : Verdict()
    object Rejected : Verdict()
  }

  private val LABEL = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$")

  fun validate(raw: String?): Verdict {
    if (raw.isNullOrBlank() || raw.length > MAX_LENGTH) return Verdict.Rejected
    if (raw.any { it < ' ' || it == '\u007f' }) return Verdict.Rejected
    val trimmed = raw.trim()
    if (trimmed !== raw) return Verdict.Rejected
    val schemeEnd = trimmed.indexOf("://")
    if (schemeEnd <= 0) return Verdict.Rejected
    val scheme = trimmed.substring(0, schemeEnd).lowercase()
    if (scheme != "https" && scheme != "http") return Verdict.Rejected
    val rest = trimmed.substring(schemeEnd + 3)
    if (rest.isEmpty()) return Verdict.Rejected
    val authorityEnd = rest.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, authorityEnd)
    if (authority.isEmpty() || authority.contains('@')) return Verdict.Rejected
    val host = if (authority.startsWith('[')) {
      val close = authority.indexOf(']')
      if (close < 0) return Verdict.Rejected
      authority.substring(0, close + 1)
    } else {
      val colon = authority.indexOf(':')
      if (colon < 0) authority else authority.substring(0, colon)
    }
    val normalizedHost = host.lowercase().trimEnd('.')
    if (normalizedHost.isEmpty()) return Verdict.Rejected
    if (isIpLiteral(normalizedHost)) return Verdict.Rejected
    if (!isValidHost(normalizedHost)) return Verdict.Rejected
    // Reject a port that is present but not numeric or out of range.
    if (!authority.startsWith('[')) {
      val colon = authority.indexOf(':')
      if (colon >= 0) {
        val portText = authority.substring(colon + 1)
        val port = portText.toIntOrNull() ?: return Verdict.Rejected
        if (port !in 1..65535) return Verdict.Rejected
      }
    }
    return Verdict.Allowed(trimmed, scheme == "https")
  }

  /** A link inside a page may go to any web address; other schemes (intent:, file:, awai: …) are refused. */
  fun isWeb(url: String): Boolean =
    url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

  fun isIpLiteral(host: String): Boolean {
    if (host.startsWith('[') && host.endsWith(']')) return true
    if (host.contains(':')) return true
    val parts = host.split('.')
    if (parts.size != 4) return false
    return parts.all { part ->
      part.isNotEmpty() && part.length <= 3 && part.all { it.isDigit() } &&
        (part.toIntOrNull() ?: -1) in 0..255
    }
  }

  fun isValidHost(host: String): Boolean {
    if (host.isEmpty() || host.length > 253) return false
    if (host.startsWith('.') || host.endsWith('.') || host.contains("..")) return false
    return host.split('.').all { LABEL.matches(it) }
  }
}
