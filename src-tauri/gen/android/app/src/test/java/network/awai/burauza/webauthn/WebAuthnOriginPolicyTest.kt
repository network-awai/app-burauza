package network.awai.burauza.webauthn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebAuthnOriginPolicyTest {

  private fun allowed(page: String, rp: String): WebAuthnOriginPolicy.Verdict.Allowed {
    val verdict = WebAuthnOriginPolicy.validateRpId(page, rp)
    assertTrue("expected allowed for page=$page rp=$rp got $verdict", verdict is WebAuthnOriginPolicy.Verdict.Allowed)
    return verdict as WebAuthnOriginPolicy.Verdict.Allowed
  }

  private fun rejected(page: String, rp: String?): WebAuthnOriginPolicy.RejectReason {
    val verdict = WebAuthnOriginPolicy.validateRpId(page, rp)
    assertTrue("expected rejected for page=$page rp=$rp got $verdict", verdict is WebAuthnOriginPolicy.Verdict.Rejected)
    return (verdict as WebAuthnOriginPolicy.Verdict.Rejected).reason
  }

  @Test fun exactHostAllowed() {
    val v = allowed("https://auth.awai.network/login", "auth.awai.network")
    assertEquals("auth.awai.network", v.rpId)
    assertEquals("auth.awai.network", v.host)
  }

  @Test fun registrableParentAllowed() {
    val v = allowed("https://auth.awai.network/link/", "awai.network")
    assertEquals("awai.network", v.rpId)
  }

  @Test fun crossOriginRejected() {
    assertEquals(WebAuthnOriginPolicy.RejectReason.RP_ID_MISMATCH, rejected("https://auth.awai.network/", "evil.com"))
    assertEquals(WebAuthnOriginPolicy.RejectReason.RP_ID_MISMATCH, rejected("https://auth.awai.network/", "notawai.network"))
  }

  @Test fun bareSuffixRejected() {
    assertEquals(WebAuthnOriginPolicy.RejectReason.BARE_PUBLIC_SUFFIX, rejected("https://auth.awai.network/", "network"))
    assertEquals(WebAuthnOriginPolicy.RejectReason.BARE_PUBLIC_SUFFIX, rejected("https://auth.awai.network/", "com"))
  }

  @Test fun httpPageRejected() {
    assertEquals(WebAuthnOriginPolicy.RejectReason.NOT_HTTPS, rejected("http://auth.awai.network/", "auth.awai.network"))
  }

  @Test fun nonHttpsSchemesRejected() {
    assertEquals(WebAuthnOriginPolicy.RejectReason.NOT_HTTPS, rejected("file:///etc/passwd", "auth.awai.network"))
    assertEquals(WebAuthnOriginPolicy.RejectReason.NOT_HTTPS, rejected("data:text/html,hi", "auth.awai.network"))
    assertEquals(WebAuthnOriginPolicy.RejectReason.NOT_HTTPS, rejected("about:blank", "auth.awai.network"))
  }

  @Test fun ipLiteralPageRejected() {
    assertEquals(WebAuthnOriginPolicy.RejectReason.IP_LITERAL_HOST, rejected("https://192.168.1.10/", "192.168.1.10"))
    assertEquals(WebAuthnOriginPolicy.RejectReason.IP_LITERAL_HOST, rejected("https://[::1]/", "::1"))
  }

  @Test fun userinfoRejected() {
    assertEquals(WebAuthnOriginPolicy.RejectReason.USERINFO_PRESENT, rejected("https://user@auth.awai.network/", "auth.awai.network"))
  }

  @Test fun missingRpIdRejected() {
    assertEquals(WebAuthnOriginPolicy.RejectReason.RP_ID_INVALID, rejected("https://auth.awai.network/", null))
    assertEquals(WebAuthnOriginPolicy.RejectReason.RP_ID_INVALID, rejected("https://auth.awai.network/", ""))
  }

  @Test fun subdomainOfRpAllowedWhenRpIsRegistrable() {
    allowed("https://deep.auth.awai.network/", "awai.network")
    allowed("https://deep.auth.awai.network/", "auth.awai.network")
  }

  @Test fun siblingSubdomainRejected() {
    assertEquals(WebAuthnOriginPolicy.RejectReason.RP_ID_MISMATCH, rejected("https://auth.awai.network/", "other.awai.network"))
  }

  @Test fun registrableDomainCases() {
    assertEquals("awai.network", WebAuthnOriginPolicy.registrableDomain("auth.awai.network"))
    assertEquals("awai.network", WebAuthnOriginPolicy.registrableDomain("awai.network"))
    assertEquals("example.co.uk", WebAuthnOriginPolicy.registrableDomain("www.example.co.uk"))
    assertEquals(null, WebAuthnOriginPolicy.registrableDomain("network"))
    assertEquals(null, WebAuthnOriginPolicy.registrableDomain("co.uk"))
  }

  @Test fun caseAndTrailingDotNormalized() {
    allowed("https://AUTH.AWAI.NETWORK./", "Auth.Awai.Network.")
  }

  @Test fun portOnPageUrlIgnoredForHostCheck() {
    allowed("https://auth.awai.network:8443/login", "auth.awai.network")
  }
}
