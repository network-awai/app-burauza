package network.awai.burauza.webauthn

import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialNoCreateOptionException
import androidx.credentials.exceptions.CreateCredentialUnsupportedException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.domerrors.NotAllowedError
import androidx.credentials.exceptions.domerrors.NotSupportedError
import androidx.credentials.exceptions.domerrors.SecurityError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CancellationException

class WebAuthnErrorsTest {

  @Test fun createCancellationMapsToNotAllowed() {
    assertEquals("NotAllowedError", WebAuthnErrors.forCreate(CreateCredentialCancellationException()))
  }

  @Test fun createNoCreateOptionMapsToNotAllowed() {
    assertEquals("NotAllowedError", WebAuthnErrors.forCreate(CreateCredentialNoCreateOptionException()))
  }

  @Test fun createUnsupportedMapsToNotSupported() {
    assertEquals("NotSupportedError", WebAuthnErrors.forCreate(CreateCredentialUnsupportedException()))
  }

  @Test fun createSecurityMapsToSecurityError() {
    assertEquals("SecurityError", WebAuthnErrors.forCreate(SecurityException("origin")))
    assertEquals("SecurityError", WebAuthnErrors.forCreate(CreatePublicKeyCredentialDomException(SecurityError())))
  }

  @Test fun createProviderDomErrorPassesThrough() {
    assertEquals("NotAllowedError", WebAuthnErrors.forCreate(CreatePublicKeyCredentialDomException(NotAllowedError())))
    assertEquals("NotSupportedError", WebAuthnErrors.forCreate(CreatePublicKeyCredentialDomException(NotSupportedError())))
  }

  @Test fun getCancellationMapsToNotAllowed() {
    assertEquals("NotAllowedError", WebAuthnErrors.forGet(GetCredentialCancellationException()))
  }

  @Test fun getUnsupportedMapsToNotSupported() {
    assertEquals("NotSupportedError", WebAuthnErrors.forGet(GetCredentialUnsupportedException()))
  }

  @Test fun getProviderDomErrorPassesThrough() {
    assertEquals("SecurityError", WebAuthnErrors.forGet(GetPublicKeyCredentialDomException(SecurityError())))
  }

  @Test fun cancellationExceptionMapsToAbort() {
    assertEquals("AbortError", WebAuthnErrors.forCreate(CancellationException("aborted")))
    assertEquals("AbortError", WebAuthnErrors.forGet(CancellationException("aborted")))
  }

  @Test fun unknownFailsClosedToNotAllowed() {
    assertEquals("NotAllowedError", WebAuthnErrors.forCreate(RuntimeException("boom")))
    assertEquals("NotAllowedError", WebAuthnErrors.forGet(RuntimeException("boom")))
  }

  @Test fun noCredentialDetection() {
    assertTrue(WebAuthnErrors.isNoCredential(RuntimeException("android.credentials.NoCredentialException: none")))
  }
}
