package network.awai.burauza

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EscapeKeyTest {
  private val shift = 0x1
  private val numLock = 0x200000

  @Test fun anUnusedEscEndsHere() {
    assertTrue(EscapeKey.endsHere(EscapeKey.CODE, 0))
    // Android makes Back of these too.
    assertTrue(EscapeKey.endsHere(EscapeKey.CODE, shift))
    assertTrue(EscapeKey.endsHere(EscapeKey.CODE, numLock))
  }

  @Test fun theKeysOfAndroidGoOn() {
    for (held in listOf(EscapeKey.ALT, EscapeKey.CTRL, EscapeKey.SYSTEM, EscapeKey.SYSTEM or shift))
      assertFalse(EscapeKey.endsHere(EscapeKey.CODE, held))
  }

  @Test fun otherKeysGoOn() {
    val back = 4; val left = 21; val enter = 66
    for (key in listOf(back, left, enter)) assertFalse(EscapeKey.endsHere(key, 0))
  }
}
