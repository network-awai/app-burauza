package network.awai.burauza

/**
 * Esc that nobody used (AWAI-5178).
 *
 * Android turns an unused Esc into Back. On a web page that would leave the page and lose what was typed into it, so an
 * unused Esc ends here. With Alt, Ctrl or the system key it is a key of Android's own and goes on.
 *
 * No android.* imports, so the rule is tested on the JVM.
 */
object EscapeKey {
  const val CODE = 111 // KeyEvent.KEYCODE_ESCAPE
  const val ALT = 0x2 // KeyEvent.META_ALT_ON
  const val CTRL = 0x1000 // KeyEvent.META_CTRL_ON
  const val SYSTEM = 0x10000 // KeyEvent.META_META_ON

  fun endsHere(keyCode: Int, metaState: Int) = keyCode == CODE && metaState and (ALT or CTRL or SYSTEM) == 0
}
