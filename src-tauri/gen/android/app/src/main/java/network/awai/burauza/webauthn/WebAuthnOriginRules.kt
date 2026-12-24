package network.awai.burauza.webauthn

/**
 * Chromium `allowedOriginRules` for the WebAuthn shim and bridge (AWAI-4685).
 *
 * AndroidX `WebViewCompat.addDocumentStartJavaScript` and
 * `WebViewCompat.addWebMessageListener` hand these strings to Chromium's
 * `OriginMatcher`, which throws `IllegalArgumentException` for an invalid rule.
 * The bare https wildcard (scheme "https", then "://", then a lone star) is
 * invalid: an http/https rule needs a hostname, optionally prefixed with a
 * star-dot label. Passing it crashed Burauza on every cold launch.
 *
 * No valid rule matches every https host, so the injection rule is `"*"` and
 * the https-only, main-frame-only scope is enforced twice: by the early guard
 * in [WebAuthnShim.SHIM_JS] and natively by [isAllowedSourceOrigin] in
 * [WebAuthnBridge]. RP ID checks stay in [WebAuthnOriginPolicy].
 *
 * Free of android.* imports so the rules can be checked on the JVM.
 */
object WebAuthnOriginRules {

  /** Rules passed to addDocumentStartJavaScript and addWebMessageListener. */
  val ALLOWED_ORIGIN_RULES: Set<String> = setOf("*")

  private val SCHEME = Regex("^[a-z][a-z0-9+.-]*$")
  private val LABEL = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$")

  /**
   * Mirrors Chromium `OriginMatcher::AddRuleFromString` (components/js_injection):
   * `"*"`, or `SCHEME "://" [HOSTNAME_PATTERN [":" PORT]]`, where http/https
   * require a hostname, a hostname wildcard is only a leading `"*."`, IPv6
   * literals are bracketed and paths, queries, fragments and userinfo are
   * rejected. Stricter than Chromium where Chromium would accept odd hosts,
   * never looser.
   */
  fun isValidChromiumRule(rule: String): Boolean {
    if (rule == "*") return true
    val sep = rule.indexOf("://")
    if (sep <= 0) return false
    val scheme = rule.substring(0, sep)
    if (!SCHEME.matches(scheme)) return false
    val rest = rule.substring(sep + 3)
    val isHttp = scheme == "http" || scheme == "https"
    if (rest.isEmpty()) return !isHttp
    if (rest.any { it == '/' || it == '?' || it == '#' || it == '@' }) return false
    val (host, port) = splitHostPort(rest) ?: return false
    if (port != null) {
      val n = port.toIntOrNull() ?: return false
      if (port.isEmpty() || n !in 1..65535) return false
    }
    if (host.startsWith("[")) return host.endsWith("]") && host.length > 2
    val bare = if (host.startsWith("*.")) host.substring(2) else host
    if (bare.isEmpty() || bare.contains('*')) return false
    return bare.split('.').all { LABEL.matches(it) }
  }

  /**
   * Native gate for bridge messages: only an https origin with a host, as
   * reported by Chromium's `sourceOrigin`, may reach CredentialManager.
   */
  fun isAllowedSourceOrigin(origin: String?): Boolean {
    if (origin == null) return false
    val o = origin.trim().lowercase()
    if (!o.startsWith("https://")) return false
    val rest = o.removePrefix("https://").trimEnd('/')
    if (rest.isEmpty() || rest.any { it == '/' || it == '@' || it == '?' || it == '#' }) return false
    val (host, _) = splitHostPort(rest) ?: return false
    return host.isNotEmpty()
  }

  private fun splitHostPort(value: String): Pair<String, String?>? {
    if (value.startsWith("[")) {
      val close = value.indexOf(']')
      if (close < 0) return null
      val host = value.substring(0, close + 1)
      val tail = value.substring(close + 1)
      return when {
        tail.isEmpty() -> host to null
        tail.startsWith(":") -> host to tail.substring(1)
        else -> null
      }
    }
    val colon = value.lastIndexOf(':')
    return if (colon < 0) value to null else value.substring(0, colon) to value.substring(colon + 1)
  }
}
