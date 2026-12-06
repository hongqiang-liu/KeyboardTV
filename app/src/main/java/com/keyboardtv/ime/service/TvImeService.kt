package com.keyboardtv.ime.service

import android.inputmethodservice.InputMethodService
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.keyboardtv.ime.R
import com.keyboardtv.ime.keyboard.KeyboardSurface
import com.keyboardtv.ime.keyboard.TvInputController

/**
 * M1 IME service. The input view is a hint bar plus the custom dark TV keyboard.
 * The legacy LeanbackIME views remain in the source tree for now but are unused.
 */
class TvImeService : InputMethodService() {

    private var controller: TvInputController? = null
    private var pendingInfo: EditorInfo? = null

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.tv_bg))
        }

        val hint = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.tv_hint))
            textSize = 15f
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            isFocusable = false
        }

        val hintIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_hint_scan)
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                marginEnd = dp(8)
            }
        }

        val hintRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isFocusable = false
            addView(hintIcon)
            addView(hint)
        }

        val keyboard = KeyboardSurface(this)
        val inputController = TvInputController(this, keyboard, hint)
        controller = inputController
        pendingInfo?.let(inputController::onStartInput)

        root.addView(
            hintRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(40)
            )
        )
        root.addView(
            keyboard,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        keyboard.requestFocus()
        return root
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        pendingInfo = attribute
        controller?.onStartInput(attribute ?: return)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        info?.let { controller?.onStartInput(it) }
        controller?.onStartInputView()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        controller?.onFinishInputView()
        super.onFinishInputView(finishingInput)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isInputViewShown && controller?.handleKeyDown(keyCode, event) == true) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (isInputViewShown && controller?.handleKeyUp(keyCode, event) == true) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onEvaluateFullscreenMode(): Boolean {
        super.onEvaluateFullscreenMode()
        return false
    }

    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        return true
    }

    override fun onShowInputRequested(flags: Int, configChange: Boolean): Boolean = true

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
