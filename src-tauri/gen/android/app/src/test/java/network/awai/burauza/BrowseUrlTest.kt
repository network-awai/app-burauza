package network.awai.burauza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseUrlTest {

  private fun allowed(raw: String): BrowseUrl.Verdict.Allowed {
    val verdict = BrowseUrl.validate(raw)
    assertTrue("expected allowed for $raw got $verdict", verdict is BrowseUrl.Verdict.Allowed)
    return verdict as BrowseUrl.Verdict.Allowed
  }

  private fun rejected(raw: String?) {
    assertEquals("expected rejected for $raw", BrowseUrl.Verdict.Rejected, BrowseUrl.validate(raw))
  }

  @Test fun authUrlsAllowed() {
    assertTrue(allowed("https://auth.awai.network/login?next=/link").https)
    assertTrue(allowed("https://awai.network/link/#token=abc").https)
    assertTrue(allowed("https://awai.network/link/").https)
    assertEquals("https://awai.network/link/#token=abc", allowed("https://awai.network/link/#token=abc").url)
  }

  @Test fun httpAllowedForRoutingButFlaggedNotHttps() {
    val v = allowed("http://example.com/page")
    assertEquals(false, v.https)
  }

  @Test fun dangerousSchemesRejected() {
    rejected("javascript:alert(1)")
    rejected("file:///etc/passwd")
    rejected("data:text/html;base64,SGk=")
    rejected("about:blank")
    rejected("content://media/external/1")
    rejected("awai://burauza/File/file-1")
  }

  @Test fun malformedRejected() {
    rejected(null)
    rejected("")
    rejected(" https://auth.awai.network/")
    rejected("https:auth.awai.network")
    rejected("//auth.awai.network/")
    rejected("https://192.168.1.10/")
    rejected("https://[::1]/")
    rejected("https://user@auth.awai.network/")
    rejected("https://auth.awai.network:99999/")
    rejected("https://auth.awai.network:abc/")
    rejected("https://auth.awai.network/\nnext")
  }

  @Test fun portAndCaseHandled() {
    allowed("https://auth.awai.network:8443/login")
    allowed("HTTPS://AUTH.AWAI.NETWORK/login")
  }

  @Test fun aPageMayOnlyLinkToTheWeb() {
    for (url in listOf("https://example.com/a", "http://example.com/", "HTTPS://EXAMPLE.COM/")) assertTrue(url, BrowseUrl.isWeb(url))
    for (url in listOf("intent://x#Intent;end", "file:///sdcard/a", "javascript:alert(1)", "awai://burauza/File/1",
      "content://a/1", "data:text/html,a", "tauri://localhost/", "httpsx://example.com/", "")) assertFalse(url, BrowseUrl.isWeb(url))
  }
}
