package network.awai.burauza.webauthn

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JSON envelope and WebAuthn request-shape tests for the bridge payload.
 * The native CredentialManager call itself needs a device, so these tests pin
 * the wire contract the JS shim and the provider both rely on.
 */
class WebAuthnBridgeJsonTest {

  @Test fun errorEnvelopeShape() {
    val json = JSONObject(WebAuthnBridge.errorJson("wa-1", "SecurityError", "rpId rejected"))
    assertEquals("wa-1", json.getString("id"))
    assertEquals(false, json.getBoolean("ok"))
    assertEquals("SecurityError", json.getString("errorName"))
    assertEquals("rpId rejected", json.getString("errorMessage"))
  }

  @Test fun okEnvelopeWrapsRegistrationJson() {
    val registration = """{"id":"cred-1","rawId":"AAEC","type":"public-key","response":{"clientDataJSON":"e30","attestationObject":"AQID"}}"""
    val json = JSONObject(WebAuthnBridge.okJson("wa-2", JSONObject(registration)))
    assertEquals(true, json.getBoolean("ok"))
    assertEquals("cred-1", json.getJSONObject("result").getString("id"))
  }

  @Test fun createOptionsShapeMatchesPasskeyJs() {
    // Shape produced by the shim for navigator.credentials.create({publicKey})
    // against kotobase-authn /passkey.js: ES256, residentKey required, UV required.
    val publicKey = JSONObject(
      """{"challenge":{"__b64url":"AAECAw"},"rp":{"id":"auth.awai.network","name":"Awai"},"user":{"id":{"__b64url":"AAEC"},"name":"jun","displayName":"Jun"},"pubKeyCredParams":[{"type":"public-key","alg":-7}],"authenticatorSelection":{"residentKey":"required","userVerification":"required"},"timeout":60000}""",
    )
    assertEquals("auth.awai.network", publicKey.getJSONObject("rp").getString("id"))
    assertEquals(-7, publicKey.getJSONArray("pubKeyCredParams").getJSONObject(0).getInt("alg"))
    val selection = publicKey.getJSONObject("authenticatorSelection")
    assertEquals("required", selection.getString("residentKey"))
    assertEquals("required", selection.getString("userVerification"))
    val verdict = WebAuthnOriginPolicy.validateRpId("https://auth.awai.network/login", publicKey.getJSONObject("rp").getString("id"))
    assertTrue(verdict is WebAuthnOriginPolicy.Verdict.Allowed)
  }

  @Test fun getOptionsShapeMatchesPasskeyJs() {
    val publicKey = JSONObject(
      """{"challenge":{"__b64url":"AAECAw"},"rpId":"awai.network","allowCredentials":[{"type":"public-key","id":{"__b64url":"AAEC"},"transports":["internal"]}],"userVerification":"required","timeout":60000}""",
    )
    assertEquals("awai.network", publicKey.getString("rpId"))
    assertEquals("required", publicKey.getString("userVerification"))
    val verdict = WebAuthnOriginPolicy.validateRpId("https://auth.awai.network/link/", publicKey.getString("rpId"))
    assertTrue(verdict is WebAuthnOriginPolicy.Verdict.Allowed)
  }
}
