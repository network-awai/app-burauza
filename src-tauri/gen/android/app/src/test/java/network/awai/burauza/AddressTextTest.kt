package network.awai.burauza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressTextTest {
  private fun shows(url: String, site: String, rest: String = "", unencrypted: Boolean = false) =
    assertEquals(url, AddressText(site, rest, unencrypted), AddressText.of(url))
  /** Every character is one wide. */
  private fun fit(url: String, width: Int) = AddressText.of(url).fit(width.toFloat()) { it.length.toFloat() }.first

  @Test fun theSiteAndTheRest() {
    shows("https://example.com/", "example.com")
    shows("https://example.com:8443/a?b#c", "example.com:8443", "/a?b#c")
    shows("https://example.com?q", "example.com", "?q")
    shows("http://example.com/a", "example.com", "/a", unencrypted = true)
    shows("about:blank", "about:blank")
    shows("https://[::1]:8080/a", "[::1]:8080", "/a")
  }

  @Test fun anAccountNameIsNotShownAsTheSite() {
    shows("https://bank.example@other.com/", "other.com")
    shows("https://bank.example:pass@other.com:81/a@b", "other.com:81", "/a@b")
    shows("https://other.com\\@bank.example/", "other.com", "\\@bank.example/")
  }

  @Test fun onlyJapaneseNamesLeaveTheirCodedForm() {
    shows("https://xn--wgv71a119e.jp/", "日本語.jp")
    shows("https://www.xn--p8j9a0d9c9a.xn--q9jyb4c/", "www.はじめよう.みんな")
    shows("https://xn--80ak6aa92e.com/", "xn--80ak6aa92e.com") // Cyrillic letters that look like apple
    shows("https://xn--mnchen-3ya.de/", "xn--mnchen-3ya.de")
    val slash = java.net.IDN.toASCII("example.comノlogin.other.com")
    shows("https://$slash/", slash)
    shows("https://xn--a.com/", "xn--a.com")
  }

  @Test fun noCharacterCanTurnTheLine() {
    shows("https://example.com/\u05E9\u202E/a", "example.com", "/%D7%A9%E2%80%AE/a")
    for (url in listOf("https://example.com/\u05D0?\u0627#\u202E", "https://\u05D0.com/\u200F")) {
      val text = AddressText.of(url)
      assertTrue(url, (text.site + text.rest).all { it in '!'..'~' })
    }
  }

  @Test fun theEndOfTheSiteStaysReadable() {
    val url = "https://accounts.example.com.many.other.parts.of-a-name.evil.com/login"
    assertEquals("…rts.of-a-name.evil.com", fit(url, 23))
    assertEquals("…evil.com", fit(url, 9))
    assertEquals("example.com/a/very…", fit("https://example.com/a/very/long/path", 19))
    assertEquals("example.com", fit("https://example.com/a", 12))
    assertEquals("example.com/a", fit("https://example.com/a", 13))
    val long = fit("https://example.com/" + "a".repeat(5000), 40)
    assertEquals(40, long.length)
    assertTrue(long.startsWith("example.com/aaa") && long.endsWith("…"))
  }

  @Test fun theLengthOfTheSitePartIsThatOfTheSite() {
    val (text, site) = AddressText.of("https://example.com/abc").fit(100f) { it.length.toFloat() }
    assertEquals("example.com", text.take(site))
    assertFalse(AddressText.of("https://example.com/").unencrypted)
  }
}
