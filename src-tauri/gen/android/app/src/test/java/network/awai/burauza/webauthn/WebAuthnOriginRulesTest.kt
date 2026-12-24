package network.awai.burauza.webauthn

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WebAuthnOriginRulesTest {

  @Test fun shippedRulesAreValidChromiumRules() {
    assertTrue(WebAuthnOriginRules.ALLOWED_ORIGIN_RULES.isNotEmpty())
    for (rule in WebAuthnOriginRules.ALLOWED_ORIGIN_RULES) {
      assertTrue("invalid Chromium origin rule: $rule", WebAuthnOriginRules.isValidChromiumRule(rule))
    }
  }

  @Test fun crashingRuleIsInvalid() {
    // AWAI-4685: SystemWebView threw "allowedOriginRules https://* is invalid".
    assertFalse(WebAuthnOriginRules.isValidChromiumRule("https://*"))
    assertFalse(WebAuthnOriginRules.isValidChromiumRule("http://*"))
  }

  @Test fun validRules() {
    listOf(
      "*",
      "https://awai.network",
      "https://*.awai.network",
      "https://auth.awai.network:8443",
      "http://[::1]:8080",
      "custom-scheme://",
    ).forEach { assertTrue(it, WebAuthnOriginRules.isValidChromiumRule(it)) }
  }

  @Test fun invalidRules() {
    listOf(
      "",
      "https://",
      "https:/",
      "*.awai.network",
      "https://a.*.network",
      "https://*awai.network",
      "https://awai.network/",
      "https://awai.network/path",
      "https://user@awai.network",
      "https://awai.network:0",
      "https://awai.network:99999",
      "https://awai.network:",
    ).forEach { assertFalse(it, WebAuthnOriginRules.isValidChromiumRule(it)) }
  }

  @Test fun sourceOriginHttpsOnly() {
    assertTrue(WebAuthnOriginRules.isAllowedSourceOrigin("https://auth.awai.network"))
    assertTrue(WebAuthnOriginRules.isAllowedSourceOrigin("https://auth.awai.network:8443"))
    listOf(
      null,
      "",
      "null",
      "http://auth.awai.network",
      "file://",
      "about:blank",
      "data:text/html,x",
      "tauri://localhost",
      "https://",
      "https://user@auth.awai.network",
    ).forEach { assertFalse("$it", WebAuthnOriginRules.isAllowedSourceOrigin(it)) }
  }

  @Test fun everyOriginRuleInSourcesIsValid() {
    // AWAI-4685: every allowedOriginRules literal handed to addDocumentStartJavaScript or
    // addWebMessageListener (ours and the wry-generated ones) must satisfy OriginMatcher.
    val root = File("src/main/java")
    assertTrue("run from :app module dir", root.isDirectory)
    val call = Regex("""(addDocumentStartJavaScript|addWebMessageListener)\s*\(([^{]*?)setOf\(([^)]*)\)""", RegexOption.DOT_MATCHES_ALL)
    val literal = Regex(""""([^"]*)"""")
    root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
      call.findAll(file.readText()).forEach { match ->
        literal.findAll(match.groupValues[3]).forEach { rule ->
          assertTrue("${file.name}: invalid origin rule ${rule.groupValues[1]}", WebAuthnOriginRules.isValidChromiumRule(rule.groupValues[1]))
        }
      }
    }
    val text = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.joinToString("\n") { it.readText() }
    assertFalse("the crashing rule is back", text.contains("setOf(\"https://*\")"))
    assertTrue("WebAuthn call sites must use ALLOWED_ORIGIN_RULES", text.split("WebAuthnOriginRules.ALLOWED_ORIGIN_RULES").size - 1 >= 2)
  }
}
