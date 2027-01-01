package network.awai.burauza

import android.annotation.SuppressLint
import android.graphics.Typeface
import android.net.http.SslError
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat

/** Takes the place of a page that could not be opened, and says what happened (AWAI-5135). */
@SuppressLint("ViewConstructor")
class PageMessage(private val activity: AppCompatActivity, retry: () -> Unit) : ScrollView(activity) {
  private val title = TextView(activity).apply { textSize = 22f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
  private val text = TextView(activity).apply { textSize = 16f; setLineSpacing(0f, 1.3f) }
  private val detail = TextView(activity).apply { textSize = 14f }
  private val again = Button(activity).apply { setText(R.string.failed_retry); isAllCaps = false; textSize = 14f; setOnClickListener { retry() } }

  init {
    isFillViewport = true
    val column = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(24), dp(20), dp(24)) }
    ViewCompat.setAccessibilityHeading(title, true)
    ViewCompat.setAccessibilityLiveRegion(title, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE)
    for (view in listOf(title, text, detail)) column.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) })
    again.minHeight = dp(52)
    again.setPadding(dp(24), dp(12), dp(24), dp(12))
    column.addView(again, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
    addView(column, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    colours()
  }

  fun show(failure: PageAddress.Failure) {
    val site = AddressText.of(failure.url).site
    val (heading, sentence) = when (failure.cause) {
      PageAddress.Cause.CERTIFICATE -> R.string.failed_certificate to R.string.failed_certificate_text
      PageAddress.Cause.NO_SITE -> R.string.failed_no_site to R.string.failed_no_site_text
      PageAddress.Cause.OFFLINE -> R.string.failed_offline to R.string.failed_offline_text
      PageAddress.Cause.NO_ANSWER -> R.string.failed_no_answer to R.string.failed_no_answer_text
      PageAddress.Cause.UNENCRYPTED -> R.string.failed_unencrypted to R.string.failed_unencrypted_text
      PageAddress.Cause.OTHER -> R.string.failed_other to R.string.failed_other_text
    }
    title.setText(heading)
    text.text = activity.getString(sentence, site)
    detail.text = when {
      failure.cause != PageAddress.Cause.CERTIFICATE -> failure.error
      failure.detail == SslError.SSL_EXPIRED || failure.detail == SslError.SSL_NOTYETVALID || failure.detail == SslError.SSL_DATE_INVALID -> activity.getString(R.string.failed_certificate_date)
      failure.detail == SslError.SSL_IDMISMATCH -> activity.getString(R.string.failed_certificate_name)
      failure.detail == SslError.SSL_UNTRUSTED -> activity.getString(R.string.failed_certificate_issuer)
      else -> failure.error
    }
    detail.visibility = if (detail.text.isEmpty()) GONE else VISIBLE
    visibility = VISIBLE
    scrollTo(0, 0)
    again.requestFocus()
  }

  fun colours() {
    setBackgroundColor(colour(R.color.awai_background))
    title.setTextColor(colour(R.color.awai_text))
    text.setTextColor(colour(R.color.awai_text))
    detail.setTextColor(colour(R.color.awai_muted))
    again.setTextColor(colour(R.color.awai_primary))
    again.background = pressable(activity, colour(R.color.awai_surface), dp(26).toFloat())
  }

  private fun colour(id: Int) = ContextCompat.getColor(activity, id)
  private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}
