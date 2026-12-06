package com.keyboardtv.ime.qr

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.keyboardtv.ime.R

/**
 * Full-width QR panel shown instead of the keyboard when the user selects the
 * left-side QR entry. D-pad OK/Back returns to the keyboard (handled by the
 * service); tapping the panel also closes it.
 */
class QrPanelView(context: Context) : LinearLayout(context) {

    var onBack: (() -> Unit)? = null

    private val title = TextView(context)
    private val qrImage = ImageView(context)
    private val urlText = TextView(context)
    private val statusText = TextView(context)
    private val lastText = TextView(context)
    private val backHint = TextView(context)
    private var currentUrl: String? = null

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setBackgroundColor(context.getColor(R.color.tv_bg))
        setPadding(dp(20), dp(14), dp(20), dp(14))
        isClickable = true
        setOnClickListener { onBack?.invoke() }

        title.text = context.getString(R.string.qr_title)
        title.setTextColor(context.getColor(R.color.tv_text))
        title.textSize = 24f
        title.typeface = Typeface.DEFAULT_BOLD
        title.gravity = Gravity.CENTER
        addView(title, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        qrImage.layoutParams = LayoutParams(dp(220), dp(220)).apply {
            topMargin = dp(10)
        }
        qrImage.setBackgroundColor(Color.WHITE)
        qrImage.setPadding(dp(12), dp(12), dp(12), dp(12))
        qrImage.scaleType = ImageView.ScaleType.FIT_CENTER
        qrImage.contentDescription = context.getString(R.string.qr_title)
        qrImage.visibility = View.INVISIBLE
        addView(qrImage)

        urlText.setTextColor(context.getColor(R.color.tv_muted))
        urlText.textSize = 13f
        urlText.typeface = Typeface.MONOSPACE
        urlText.gravity = Gravity.CENTER
        urlText.maxLines = 2
        urlText.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        }
        addView(urlText)

        statusText.setTextColor(context.getColor(R.color.tv_hint))
        statusText.textSize = 16f
        statusText.gravity = Gravity.CENTER
        statusText.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        }
        addView(statusText)

        lastText.setTextColor(context.getColor(R.color.tv_muted))
        lastText.textSize = 13f
        lastText.gravity = Gravity.CENTER
        lastText.maxLines = 2
        lastText.visibility = View.GONE
        lastText.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        }
        addView(lastText)

        backHint.setTextColor(context.getColor(R.color.tv_muted))
        backHint.textSize = 13f
        backHint.gravity = Gravity.CENTER
        backHint.text = context.getString(R.string.qr_back_hint)
        backHint.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        }
        addView(backHint)

        showStarting()
    }

    fun showStarting() {
        qrImage.visibility = View.INVISIBLE
        currentUrl = null
        urlText.text = ""
        statusText.setTextColor(context.getColor(R.color.tv_hint))
        statusText.text = context.getString(R.string.qr_starting)
    }

    fun setUrl(url: String) {
        if (url == currentUrl) return
        currentUrl = url
        urlText.text = url
        val bitmap = QrCodeGenerator.generate(url)
        if (bitmap != null) {
            qrImage.setImageBitmap(bitmap)
            qrImage.visibility = View.VISIBLE
            statusText.setTextColor(context.getColor(R.color.tv_hint))
            statusText.text = context.getString(R.string.qr_waiting)
        } else {
            qrImage.visibility = View.INVISIBLE
            statusText.setTextColor(context.getColor(R.color.tv_error))
            statusText.text = context.getString(R.string.qr_error)
        }
    }

    fun setClients(count: Int) {
        if (currentUrl == null) return
        if (count <= 0) {
            statusText.setTextColor(context.getColor(R.color.tv_hint))
            statusText.text = context.getString(R.string.qr_waiting)
        } else {
            statusText.setTextColor(context.getColor(R.color.tv_ok))
            statusText.text = context.getString(R.string.qr_connected, count)
        }
    }

    fun showNoNetwork() {
        qrImage.visibility = View.INVISIBLE
        currentUrl = null
        urlText.text = ""
        statusText.setTextColor(context.getColor(R.color.tv_error))
        statusText.text = context.getString(R.string.qr_no_network)
    }

    fun showError(message: String?) {
        qrImage.visibility = View.INVISIBLE
        currentUrl = null
        urlText.text = ""
        statusText.setTextColor(context.getColor(R.color.tv_error))
        statusText.text = message ?: context.getString(R.string.qr_error)
    }

    fun showPassword() {
        qrImage.visibility = View.INVISIBLE
        currentUrl = null
        urlText.text = ""
        statusText.setTextColor(context.getColor(R.color.tv_error))
        statusText.text = context.getString(R.string.qr_password)
    }

    fun setLastText(text: String) {
        if (text.isBlank()) {
            lastText.visibility = View.GONE
            return
        }
        lastText.visibility = View.VISIBLE
        val preview = if (text.length > 80) text.take(80) + "…" else text
        lastText.text = context.getString(R.string.qr_last_prefix, preview)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
