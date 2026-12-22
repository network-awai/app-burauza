package network.awai.burauza.webauthn

/**
 * Fail-closed, origin-pinned policy for the GMS-free WebAuthn bridge (AWAI-4683).
 *
 * The native side is the only authority. The page URL is read from the WebView on the
 * main thread and the RP ID arriving from JavaScript is never trusted on its own: it
 * must be the page host itself or a registrable parent domain of the page host.
 *
 * This file is intentionally free of android.* imports so the whole policy can be
 * unit tested on the JVM. URL parsing here is deliberately strict and small: it only
 * accepts absolute https URLs with a valid host and rejects everything else.
 */
object WebAuthnOriginPolicy {

  enum class RejectReason {
    NOT_HTTPS,
    MISSING_HOST,
    IP_LITERAL_HOST,
    INVALID_HOST,
    USERINFO_PRESENT,
    BARE_PUBLIC_SUFFIX,
    RP_ID_MISMATCH,
    RP_ID_INVALID,
  }

  sealed class Verdict {
    data class Allowed(val scheme: String, val host: String, val rpId: String) : Verdict()
    data class Rejected(val reason: RejectReason) : Verdict()
  }

  /**
   * A short built-in list of common public suffixes. This is not a full Public Suffix
   * List; it exists so obviously-bare suffixes ("network", "com", "co.uk") are rejected
   * even before registrable-domain logic runs. The registrable check below additionally
   * requires at least two labels unless the second-to-last label is a known private
   * suffix shape handled by [registrableDomain].
   */
  private val BARE_SUFFIXES = setOf(
    "com", "org", "net", "edu", "gov", "mil", "int", "io", "co", "ai", "me", "tv", "cc", "info", "biz", "name", "pro", "app", "dev", "xyz", "online", "site", "network", "cloud", "today", "live", "life", "world", "global", "jp", "us", "uk", "co.uk", "org.uk", "ac.uk", "com.au", "co.jp", "ne.jp", "or.jp", "ac.jp",
  )

  private val LABEL = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$")

  fun parseHttpsPage(url: String?): Verdict =
    when (val parsed = parseHttps(url)) {
      is Parsed.Ok -> Verdict.Allowed(parsed.scheme, parsed.host, parsed.host)
      is Parsed.Bad -> Verdict.Rejected(parsed.reason)
    }

  /**
   * Validate [rpId] against the native page [pageUrl]. Returns [Verdict.Allowed]
   * carrying the normalized RP ID, or a rejection carrying the reason.
   */
  fun validateRpId(pageUrl: String?, rpId: String?): Verdict {
    val page = when (val parsed = parseHttps(pageUrl)) {
      is Parsed.Ok -> parsed
      is Parsed.Bad -> return Verdict.Rejected(parsed.reason)
    }
    val candidate = rpId?.trim()?.lowercase()?.trimEnd('.')
      ?: return Verdict.Rejected(RejectReason.RP_ID_INVALID)
    if (!isValidHost(candidate)) return Verdict.Rejected(RejectReason.RP_ID_INVALID)
    if (isIpLiteral(candidate)) return Verdict.Rejected(RejectReason.RP_ID_INVALID)
    if (candidate in BARE_SUFFIXES) return Verdict.Rejected(RejectReason.BARE_PUBLIC_SUFFIX)
    if (registrableDomain(candidate) == null) {
      return Verdict.Rejected(RejectReason.BARE_PUBLIC_SUFFIX)
    }
    val hostRegistrable = registrableDomain(page.host)
      ?: return Verdict.Rejected(RejectReason.INVALID_HOST)
    val isAncestor = page.host == candidate || page.host.endsWith("." + candidate)
    // Allow the exact host, the eTLD+1 itself, and any ancestor label chain that
    // lies inside the same registrable domain as the host. A candidate whose own
    // registrable domain differs (evil.com, notawai.network) is rejected.
    val sameRegistrable = registrableDomain(candidate) == hostRegistrable
    return if (isAncestor && sameRegistrable) {
      // WebAuthn rule: an RP ID is valid when it equals the host or is a registrable
      // parent domain of the host. Ancestor labels inside the registrable domain
      // (for example "auth.awai.network" under "deep.auth.awai.network") are
      // allowed because they are within the same registrable domain; sibling or
      // cross-registrable candidates fail the ancestor test.
      Verdict.Allowed(page.scheme, page.host, candidate)
    } else {
      Verdict.Rejected(RejectReason.RP_ID_MISMATCH)
    }
  }

  /**
   * Registrable domain (eTLD+1) for a host under the built-in suffix list.
   * Returns null when the host is a bare public suffix or has fewer than two labels.
   */
  fun registrableDomain(host: String): String? {
    val labels = host.split('.')
    if (labels.size < 2) return null
    // Longest matching built-in suffix wins (handles co.uk style entries).
    val suffixLabels = (2 downTo 1).firstOrNull { n ->
      labels.size > n && labels.takeLast(n).joinToString(".") in BARE_SUFFIXES
    }
    if (host in BARE_SUFFIXES) return null
    val keep = when {
      suffixLabels != null -> suffixLabels + 1
      else -> 2
    }
    if (labels.size < keep) return null
    return labels.takeLast(keep).joinToString(".")
  }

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
    if (host.startsWith('.') || host.endsWith('.')) return false
    if (host.contains("..")) return false
    return host.split('.').all { LABEL.matches(it) }
  }

  private sealed class Parsed {
    data class Ok(val scheme: String, val host: String) : Parsed()
    data class Bad(val reason: RejectReason) : Parsed()
  }

  private fun parseHttps(url: String?): Parsed {
    if (url.isNullOrBlank()) return Parsed.Bad(RejectReason.MISSING_HOST)
    val trimmed = url.trim()
    val schemeEnd = trimmed.indexOf("://")
    if (schemeEnd <= 0) return Parsed.Bad(RejectReason.NOT_HTTPS)
    val scheme = trimmed.substring(0, schemeEnd).lowercase()
    if (scheme != "https") return Parsed.Bad(RejectReason.NOT_HTTPS)
    val rest = trimmed.substring(schemeEnd + 3)
    if (rest.isEmpty()) return Parsed.Bad(RejectReason.MISSING_HOST)
    // Authority ends at the first path/query/fragment delimiter.
    val authorityEnd = rest.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, authorityEnd)
    if (authority.isEmpty()) return Parsed.Bad(RejectReason.MISSING_HOST)
    if (authority.contains('@')) return Parsed.Bad(RejectReason.USERINFO_PRESENT)
    // Strip a trailing :port for host validation. Bracketed IPv6 is an IP literal.
    val host = if (authority.startsWith('[')) {
      val close = authority.indexOf(']')
      if (close < 0) return Parsed.Bad(RejectReason.INVALID_HOST)
      authority.substring(0, close + 1)
    } else {
      val colon = authority.indexOf(':')
      if (colon >= 0) authority.substring(0, colon) else authority
    }
    val normalized = host.lowercase().trimEnd('.')
    if (normalized.isEmpty()) return Parsed.Bad(RejectReason.MISSING_HOST)
    if (isIpLiteral(normalized)) return Parsed.Bad(RejectReason.IP_LITERAL_HOST)
    if (!isValidHost(normalized)) return Parsed.Bad(RejectReason.INVALID_HOST)
    return Parsed.Ok(scheme, normalized)
  }
}
