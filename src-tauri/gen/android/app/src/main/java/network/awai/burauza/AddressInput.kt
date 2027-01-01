package network.awai.burauza

import java.net.IDN

/**
 * What a person typed into the address row (AWAI-5135): an address to open, or the reason why it is none.
 *
 * Nothing typed is ever sent to a search or suggestion service, and every address still has to pass [BrowseUrl].
 * Without a scheme the text must look like a site name: a dot, and letters after the last one. Otherwise ordinary
 * words would leave the device as a name lookup.
 *
 * No android.* imports, so the rules are tested on the JVM.
 */
object AddressInput {
  enum class Reason { NOT_AN_ADDRESS, OTHER_SCHEME, NUMBERS, ACCOUNT, MALFORMED }

  sealed class Result {
    data class Open(val url: String) : Result()
    data class Refused(val reason: Reason) : Result()
    object Empty : Result()
  }

  private val WEB = Regex("^https?://", RegexOption.IGNORE_CASE)
  private val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
  private val HOST_AND_PORT = Regex("^[^/?#\\s:]+:[0-9]+(?=[/?#]|$)")
  private val LETTERS = Regex("^([a-z]{2,63}|xn--[a-z0-9-]+)$")

  fun read(typed: String): Result {
    val text = typed.trim()
    if (text.isEmpty()) return Result.Empty
    val web = WEB.find(text)
    if (web == null) {
      if (text.any { it.isWhitespace() }) return Result.Refused(Reason.NOT_AN_ADDRESS)
      if (SCHEME.containsMatchIn(text) && !HOST_AND_PORT.containsMatchIn(text)) return Result.Refused(Reason.OTHER_SCHEME)
    }
    val scheme = web?.value?.lowercase() ?: "https://"
    val rest = text.substring(web?.value?.length ?: 0)
    val end = rest.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, end)
    if ('@' in authority) return Result.Refused(Reason.ACCOUNT)
    if (authority.startsWith('[')) return Result.Refused(Reason.NUMBERS)
    val typedHost = authority.substringBefore(':')
    val host = ascii(typedHost)
    if (BrowseUrl.isIpLiteral(host.trimEnd('.'))) return Result.Refused(Reason.NUMBERS)
    if (web == null) {
      // The end of a Japanese sentence is not the dot of a site name.
      val last = host.trimEnd('.').substringAfterLast('.', "")
      val typedAscii = last.startsWith("xn--") && typedHost.all { it.code < 128 }
      if (typedHost.any { it == '\u3002' || it == '\uFF61' } || !LETTERS.matches(last) || (last.startsWith("xn--") && !typedAscii))
        return Result.Refused(Reason.NOT_AN_ADDRESS)
    }
    val verdict = BrowseUrl.validate(scheme + host + authority.substring(typedHost.length) + rest.substring(end))
    return if (verdict is BrowseUrl.Verdict.Allowed) Result.Open(verdict.url) else Result.Refused(Reason.MALFORMED)
  }

  /** The name as the network knows it. What cannot be converted stays as it is, and [BrowseUrl] refuses it. */
  private fun ascii(host: String): String =
    (if (host.all { it.code < 128 }) host else runCatching { IDN.toASCII(host) }.getOrDefault(host)).lowercase()
}
