package network.awai.burauza

import java.net.IDN

/**
 * The address of a page as the row shows it (AWAI-5135).
 *
 * The site comes first and is never cut at its end, because the end says whose site it is. A name from another script is
 * shown in that script only if it is Japanese throughout; every other one keeps its xn-- form, so that no letter can pass
 * for another. What follows the site is ASCII, so no character can turn the direction of the line.
 *
 * No android.* imports, so the rules are tested on the JVM.
 */
data class AddressText(val site: String, val rest: String, val unencrypted: Boolean) {

  /** What fits into [width]: the end of the site, then as much of the rest as there is room for. The Int is the length of the site part. */
  fun fit(width: Float, measure: (String) -> Float): Pair<String, Int> {
    if (width <= 0f) return site + rest to site.length
    if (measure(site) > width) {
      val kept = largest(site.length) { measure(CUT + site.takeLast(it)) <= width }
      return CUT + site.takeLast(kept) to kept + CUT.length
    }
    val whole = site + rest
    if (rest.length < MANY && measure(whole) <= width) return whole to site.length
    val kept = largest(minOf(rest.length, MANY)) { measure(site + rest.take(it) + CUT) <= width }
    return (if (kept == 0) site else site + rest.take(kept) + CUT) to site.length
  }

  companion object {
    private const val CUT = "…"
    private const val MANY = 1000

    fun of(url: String): AddressText {
      val scheme = url.substringBefore("://", "").lowercase()
      if (scheme != "https" && scheme != "http") return AddressText(plain(url), "", false)
      val after = url.substring(scheme.length + 3)
      val end = after.indexOfAny(charArrayOf('/', '?', '#', '\\')).let { if (it < 0) after.length else it }
      val authority = after.substring(0, end).substringAfterLast('@')
      val port = if (authority.startsWith('[')) authority.substringAfter(']', "") else authority.substring(authority.substringBefore(':').length)
      val rest = after.substring(end).let { if (it == "/") "" else plain(it) }
      return AddressText(name(authority.removeSuffix(port)) + plain(port), rest, scheme == "http")
    }

    private fun name(host: String): String = host.split('.').joinToString(".") { label ->
      if (!label.startsWith("xn--", ignoreCase = true)) plain(label) else {
        val read = runCatching { IDN.toUnicode(label) }.getOrDefault(label)
        val same = runCatching { IDN.toASCII(read) }.getOrNull().equals(label, ignoreCase = true)
        if (same && read.all(::japanese) && read.any { it.code > 127 }) read else plain(label)
      }
    }

    /** Without Latin letters: next to them ノ passes for a slash and ー for a hyphen. */
    private fun japanese(c: Char) = c in '\u3041'..'\u3096' || c in '\u30A1'..'\u30FA' || c == 'ー' || c == '々' || c in '\u4E00'..'\u9FFF' || c in '0'..'9'

    private fun plain(text: String): String {
      if (text.all { it in '!'..'~' }) return text
      return buildString { for (b in text.toByteArray(Charsets.UTF_8)) if (b in 0x21..0x7E) append(b.toInt().toChar()) else append("%%%02X".format(b)) }
    }

    private fun largest(most: Int, fits: (Int) -> Boolean): Int {
      var low = 0; var high = most
      while (low < high) { val middle = (low + high + 1) / 2; if (fits(middle)) low = middle else high = middle - 1 }
      return low
    }
  }
}
