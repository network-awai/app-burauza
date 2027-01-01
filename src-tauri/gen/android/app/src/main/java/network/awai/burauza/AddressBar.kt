package network.awai.burauza

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged

/**
 * The row at the top of the window: back, reload, address, close (AWAI-5135).
 *
 * It is made of native views beside both WebViews, so a page can neither draw over it nor read it. Without a page only
 * the field is there. While nobody types, the field shows [AddressText]; with the focus it holds the whole address.
 */
@SuppressLint("ViewConstructor")
class AddressBar(private val activity: AppCompatActivity, private val actions: Actions) : LinearLayout(activity) {
  interface Actions {
    fun typed(url: String)
    fun refused(reason: AddressInput.Reason)
    /** The person changes the text or leaves the field: an earlier reason is no longer about it. */
    fun edited()
    /** Puts the focus on what is shown below the row. */
    fun leave()
    fun back()
    fun reload()
    fun close()
  }

  private var url: String? = null
  private val line = LinearLayout(activity)
  private val back = button(R.drawable.row_back, R.string.row_back) { actions.back() }
  private val reload = button(R.drawable.row_reload, R.string.row_reload) { actions.reload() }
  private val close = button(R.drawable.row_close, R.string.row_close) { actions.close() }
  private val box = LinearLayout(activity)
  private val unencrypted = TextView(activity)
  private val field = Field()
  private val progress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal)

  init {
    orientation = VERTICAL
    layoutDirection = LAYOUT_DIRECTION_LTR
    line.gravity = Gravity.CENTER_VERTICAL
    line.setPadding(dp(4), dp(4), dp(4), dp(2))
    unencrypted.setText(R.string.row_unencrypted)
    unencrypted.textSize = 12f
    unencrypted.maxLines = 1
    unencrypted.setPadding(dp(8), dp(2), dp(8), dp(2))
    box.gravity = Gravity.CENTER_VERTICAL
    box.setPadding(dp(8), 0, dp(4), 0)
    box.addView(unencrypted, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    box.addView(field, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
    for (view in listOf(back, reload)) line.addView(view, LayoutParams(dp(48), dp(48)))
    line.addView(box, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
    line.addView(close, LayoutParams(dp(48), dp(48)))
    addView(line, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    progress.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    addView(progress, LayoutParams(LayoutParams.MATCH_PARENT, dp(2)))
    colours()
    show(null, false)
    progress(100)
  }

  /** [address] is that of the open page, never of one that is still loading. */
  fun show(address: String?, pageOpen: Boolean) {
    url = address
    for (button in listOf(back, reload, close)) button.visibility = if (pageOpen) VISIBLE else GONE
    unencrypted.visibility = if (address != null && AddressText.of(address).unencrypted) VISIBLE else GONE
    if (!field.isFocused) field.showAddress()
  }

  fun progress(percent: Int) {
    progress.progress = percent
    progress.visibility = if (percent < 100) VISIBLE else INVISIBLE
  }

  /** The person wants to type: the whole address is selected. */
  fun edit() {
    if (field.isFocused) field.selectAll() else field.requestFocus()
  }

  val editing get() = field.isFocused

  fun hideKeyboard() {
    activity.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
  }

  private fun submit() {
    when (val result = AddressInput.read(field.text.toString())) {
      is AddressInput.Result.Open -> { hideKeyboard(); actions.typed(result.url) }
      is AddressInput.Result.Refused -> actions.refused(result.reason)
      AddressInput.Result.Empty -> Unit
    }
  }

  /** The system's light or dark setting. The activity stays when it changes, so the colours are set again. */
  fun colours() {
    setBackgroundColor(colour(R.color.awai_background))
    for (button in listOf(back, reload, close)) {
      button.imageTintList = ColorStateList.valueOf(colour(R.color.awai_text))
      button.background = pressable(activity, null, dp(24).toFloat())
    }
    box.background = GradientDrawable().apply {
      cornerRadius = dp(24).toFloat()
      setColor(colour(R.color.awai_surface))
      setStroke(dp(if (field.isFocused) 2 else 1), colour(if (field.isFocused) R.color.awai_primary else R.color.awai_muted))
    }
    unencrypted.setTextColor(colour(R.color.awai_error))
    unencrypted.background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(colour(R.color.awai_error_container)) }
    field.setTextColor(colour(R.color.awai_text))
    field.setHintTextColor(colour(R.color.awai_muted))
    progress.progressTintList = ColorStateList.valueOf(colour(R.color.awai_primary))
    if (!field.isFocused) field.showAddress()
  }

  private fun button(icon: Int, name: Int, action: () -> Unit) = ImageButton(activity).apply {
    setImageResource(icon)
    contentDescription = activity.getString(name)
    TooltipCompat.setTooltipText(this, contentDescription)
    setOnClickListener { action() }
  }

  private fun colour(id: Int) = ContextCompat.getColor(activity, id)
  private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

  private inner class Field : AppCompatEditText(activity) {
    init {
      id = R.id.row_address
      background = null
      setPadding(dp(8), 0, dp(8), 0)
      textSize = 16f
      typeface = Typeface.DEFAULT
      setHint(R.string.row_hint)
      // An address, and not for the keyboard to learn or for an autofill service to read.
      inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
      imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
      if (android.os.Build.VERSION.SDK_INT >= 26) importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
      isSaveEnabled = false
      setSingleLine()
      minimumHeight = dp(48) // setSingleLine puts a number of lines in the place of minHeight
      setSelectAllOnFocus(true)
      textDirection = TEXT_DIRECTION_LTR
      textAlignment = TEXT_ALIGNMENT_VIEW_START
      doAfterTextChanged { if (isFocused) actions.edited() }
      setOnEditorActionListener { _, action, event ->
        val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER || event?.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        if (action == EditorInfo.IME_ACTION_GO || (enter && event?.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0)) submit()
        true
      }
    }

    fun showAddress() {
      val address = url
      if (address == null) { setText(""); return }
      val (text, site) = AddressText.of(address).fit((width - paddingLeft - paddingRight).toFloat()) { paint.measureText(it) }
      setText(SpannableString(text).apply {
        if (site < text.length) setSpan(ForegroundColorSpan(colour(R.color.awai_muted)), site, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
      })
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previous: Rect?) {
      if (focused) setText(url.orEmpty())
      super.onFocusChanged(focused, direction, previous)
      if (!focused) { showAddress(); scrollTo(0, 0); actions.edited() }
      colours()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
      super.onSizeChanged(w, h, oldw, oldh)
      if (w != oldw) post { if (!isFocused) showAddress() }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
      if (keyCode != KeyEvent.KEYCODE_ESCAPE) return super.onKeyDown(keyCode, event)
      hideKeyboard()
      actions.leave()
      return true
    }
  }
}

/** A background that answers to touch, mouse and keyboard focus. */
internal fun pressable(activity: AppCompatActivity, fill: Int?, radius: Float): RippleDrawable {
  val shape = GradientDrawable().apply { cornerRadius = radius; setColor(fill ?: android.graphics.Color.TRANSPARENT) }
  val mask = GradientDrawable().apply { cornerRadius = radius; setColor(android.graphics.Color.WHITE) }
  val tint = ContextCompat.getColor(activity, R.color.awai_primary) and 0x00FFFFFF or 0x40000000
  return RippleDrawable(ColorStateList.valueOf(tint), shape, mask)
}
