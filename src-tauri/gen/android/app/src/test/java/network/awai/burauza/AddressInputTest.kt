package network.awai.burauza

import network.awai.burauza.AddressInput.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressInputTest {
  private fun opens(typed: String, url: String) = assertEquals(typed, AddressInput.Result.Open(url), AddressInput.read(typed))
  private fun refused(typed: String, reason: Reason) = assertEquals(typed, AddressInput.Result.Refused(reason), AddressInput.read(typed))

  @Test fun anAddressWithoutASchemeIsOpenedWithHttps() {
    opens("example.com", "https://example.com")
    opens("  example.com/a?b=c#d \n", "https://example.com/a?b=c#d")
    opens("example.com:8443/a", "https://example.com:8443/a")
    opens("Example.COM.", "https://example.com.")
    opens("example.com?q=https://other.com", "https://example.com?q=https://other.com")
  }

  @Test fun aTypedSchemeIsKept() {
    opens("https://example.com/a b", "https://example.com/a b")
    opens("http://example.com/", "http://example.com/")
    opens("HTTPS://example.com", "https://example.com")
    opens("https://localhost/", "https://localhost/")
  }

  @Test fun japaneseNamesAndWideLettersAreConverted() {
    opens("日本語.jp/あ", "https://xn--wgv71a119e.jp/あ")
    opens("ｅｘａｍｐｌｅ．ｃｏｍ", "https://example.com")
    opens("https://はじめよう.みんな", "https://xn--p8j9a0d9c9a.xn--q9jyb4c")
    opens("xn--p8j9a0d9c9a.xn--q9jyb4c", "https://xn--p8j9a0d9c9a.xn--q9jyb4c")
  }

  @Test fun wordsAreNoAddressAndGoNowhere() {
    for (words in listOf("weather", "weather tokyo", "example.com is nice", "天気", "東京の天気", "今日は雨。明日は晴れ。", "今日は雨。ok", "東京.大阪",
      "3.14", "localhost", "localhost:3000", "a..b", "…", "tel:12345", "note: buy milk", "example.")) refused(words, Reason.NOT_AN_ADDRESS)
  }

  @Test fun everythingElseIsRefusedWithItsReason() {
    for (other in listOf("javascript:alert(1)", "file:///etc/passwd", "about:blank", "data:text/html,a", "intent://x#Intent;end", "awai://burauza/File/1",
      "content://a/1", "mailto:a@example.com", "view-source:https://example.com")) refused(other, Reason.OTHER_SCHEME)
    for (numbers in listOf("192.168.1.10", "https://192.168.1.10/", "https://[::1]/", "[::1]:80")) refused(numbers, Reason.NUMBERS)
    for (account in listOf("me@example.com", "https://example.com@other.com/", "https://other.com\\@example.com")) refused(account, Reason.ACCOUNT)
    for (bad in listOf("https://", "https:///a", "https://exa mple.com", "https://example.com:99999/", "https://-a.com/", "https://other.com\\.example.com",
      "https://a\u202Eb.com", "https://example.com/" + "a".repeat(BrowseUrl.MAX_LENGTH))) refused(bad, Reason.MALFORMED)
    for (empty in listOf("", "  ", "\u3000")) assertEquals(AddressInput.Result.Empty, AddressInput.read(empty))
  }

  /** The rule for links from other apps is the rule for the row too. */
  @Test fun whateverIsOpenedHasPassedBrowseUrl() {
    for (typed in listOf("example.com", "http://example.com:80/x", "日本語.jp", "https://a.example.com/?q=ノ")) {
      val result = AddressInput.read(typed)
      assertTrue(typed, result is AddressInput.Result.Open && BrowseUrl.validate(result.url) is BrowseUrl.Verdict.Allowed)
    }
  }
}
