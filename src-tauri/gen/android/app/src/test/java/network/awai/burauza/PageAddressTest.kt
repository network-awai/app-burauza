package network.awai.burauza

import network.awai.burauza.PageAddress.Cause
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageAddressTest {
  private val a = "https://a.example.com/"
  private val b = "https://b.example.net/"
  private fun opened(url: String) = PageAddress().apply { start(url); arrived(url) }

  @Test fun aPageThatIsLoadingIsNotTheAddressOfTheOneOnTheScreen() {
    val address = PageAddress().apply { start(a) }
    assertNull(address.shown)
    address.arrived(a)
    assertEquals(a, address.shown)
    address.start(b)
    assertEquals(a, address.shown)
    address.goes("https://c.example.org/")
    assertEquals(a, address.shown)
    address.arrived("https://c.example.org/")
    assertEquals("https://c.example.org/", address.shown)
    assertNull(address.loading)
  }

  @Test fun aPageMayChangeItsOwnAddressWhileAnotherIsLoading() {
    val address = opened(a).apply { start(b); arrived(a + "pushed") }
    assertEquals(a + "pushed", address.shown)
    assertEquals(b, address.loading)
    assertTrue(address.certificateRefused(b, 3))
  }

  @Test fun aPageThatNeverComesLeavesTheAddressAlone() {
    val address = opened(a).apply { start(b); ended() }
    assertEquals(a, address.shown)
    assertNull(address.loading)
  }

  @Test fun aFailureIsNamedUntilThePersonGoesOn() {
    val address = opened(a).apply { start(b); failed(b, Cause.NO_SITE) }
    assertEquals(b, address.shown)
    assertFalse(address.failure!!.replaced)
    address.arrived(b) // WebView's own error page takes the place of the page
    assertTrue(address.failure!!.replaced)
    assertEquals(b, address.shown)
    address.start(b)
    assertNull(address.failure)
    address.arrived(b)
    assertNull(address.failure)
  }

  @Test fun aRefusedCertificateLeavesThePageBeforeIt() {
    val address = opened(a).apply { start(b) }
    assertFalse("a part of the page that is open", address.certificateRefused("https://pictures.example.org/1.png", 3))
    assertTrue(address.certificateRefused(b + "index", 3))
    assertEquals(Cause.CERTIFICATE, address.failure!!.cause)
    assertEquals(b, address.shown)
    address.dismissFailure()
    assertEquals(a, address.shown)
    assertFalse("nothing is loading", address.certificateRefused(b, 3))
  }

  @Test fun onlyTheAddressOfThePageOnTheScreenIsConfirmed() {
    val address = opened(a)
    assertEquals(a + "pushed", address.confirmed(a + "pushed"))
    address.start(b)
    assertNull("a is on the screen", address.confirmed(b))
    assertEquals(a, address.confirmed(a))
    address.arrived(b)
    assertEquals(b, address.confirmed(b))
    assertNull("a has gone", address.confirmed(a))
    assertNull("another scheme", address.confirmed(b.replace("https", "http")))
    assertNull(address.confirmed(null))
    address.start(a); address.failed(a, Cause.CERTIFICATE)
    assertNull("a message covers the page", address.confirmed(b))
    address.closed()
    assertNull(address.confirmed(b))
  }

  @Test fun closingForgetsEverything() {
    val address = opened(a).apply { start(b); failed(b, Cause.OTHER); closed() }
    assertNull(address.shown); assertNull(address.loading); assertNull(address.failure)
  }

  @Test fun causes() {
    assertEquals(Cause.NO_SITE, PageAddress.cause("net::ERR_NAME_NOT_RESOLVED"))
    assertEquals(Cause.OFFLINE, PageAddress.cause("net::ERR_INTERNET_DISCONNECTED"))
    assertEquals(Cause.NO_ANSWER, PageAddress.cause("net::ERR_CONNECTION_TIMED_OUT"))
    assertEquals(Cause.UNENCRYPTED, PageAddress.cause("net::ERR_CLEARTEXT_NOT_PERMITTED"))
    assertEquals(Cause.CERTIFICATE, PageAddress.cause("net::ERR_SSL_PROTOCOL_ERROR"))
    assertEquals(Cause.OTHER, PageAddress.cause("net::ERR_FAILED"))
    assertEquals(Cause.OTHER, PageAddress.cause(""))
  }
}
