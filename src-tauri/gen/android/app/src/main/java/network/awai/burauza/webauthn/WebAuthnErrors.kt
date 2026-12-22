package network.awai.burauza.webauthn

import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialNoCreateOptionException
import androidx.credentials.exceptions.CreateCredentialUnsupportedException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException
import java.util.concurrent.CancellationException

/**
 * Maps AndroidX CredentialManager failures to standard WebAuthn DOMException names
 * (AWAI-4683). The JavaScript shim turns the returned name into a real DOMException.
 *
 * Mapping required by the task:
 * - Cancellation (create/get)            -> NotAllowedError
 * - NoCreateOption / NoCredential        -> NotAllowedError
 * - SecurityException / origin mismatch  -> SecurityError
 * - Unsupported (create/get)             -> NotSupportedError
 * - Provider-supplied DOM errors         -> the provider's own DOM error name
 * - Anything else                        -> NotAllowedError (fail closed, never leak)
 */
object WebAuthnErrors {

  const val NOT_ALLOWED = "NotAllowedError"
  const val SECURITY = "SecurityError"
  const val NOT_SUPPORTED = "NotSupportedError"
  const val ABORT = "AbortError"
  const val INVALID_STATE = "InvalidStateError"
  const val CONSTRAINT = "ConstraintError"
  const val UNKNOWN = "UnknownError"

  fun forCreate(error: Throwable): String = when (error) {
    is CreatePublicKeyCredentialDomException -> normalizeDomName(error.domError.type, NOT_ALLOWED)
    is CreateCredentialCancellationException -> NOT_ALLOWED
    is CreateCredentialNoCreateOptionException -> NOT_ALLOWED
    is CreateCredentialUnsupportedException -> NOT_SUPPORTED
    is CancellationException -> ABORT
    is SecurityException -> SECURITY
    is CreateCredentialException -> NOT_ALLOWED
    else -> NOT_ALLOWED
  }

  fun forGet(error: Throwable): String = when (error) {
    is GetPublicKeyCredentialDomException -> normalizeDomName(error.domError.type, NOT_ALLOWED)
    is GetCredentialCancellationException -> NOT_ALLOWED
    is GetCredentialUnsupportedException -> NOT_SUPPORTED
    is CancellationException -> ABORT
    is SecurityException -> SECURITY
    is GetCredentialException -> NOT_ALLOWED
    else -> NOT_ALLOWED
  }

  /**
   * No credential exists for the supplied allowCredentials list. AndroidX surfaces
   * this through the provider as a DOM error or as NoCredential on older stacks;
   * the bridge normalizes the common provider texts to NotAllowedError as well.
   */
  fun isNoCredential(error: Throwable): Boolean =
    error.javaClass.simpleName.contains("NoCredential") ||
      (error.message ?: "").contains("NoCredential", ignoreCase = true)

  /**
   * AndroidX DomError.type values look like "androidx.credentials.TYPE_SECURITY_ERROR".
   * Normalize them to standard WebAuthn DOMException names ("SecurityError").
   */
  fun normalizeDomName(raw: String, fallback: String): String {
    val simple = raw.substringAfterLast('.').removePrefix("TYPE_")
    if (simple.isBlank()) return fallback
    return simple.lowercase().split('_').joinToString("") { part ->
      part.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }.ifBlank { fallback }
  }

}
