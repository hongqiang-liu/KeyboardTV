package com.keyboardtv.ime.service

import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.keyboardtv.ime.R
import com.keyboardtv.ime.input.EditorInfoUtils
import com.keyboardtv.ime.keyboard.KeyboardSurface
import com.keyboardtv.ime.keyboard.TvInputController
import com.keyboardtv.ime.lan.InputSink
import com.keyboardtv.ime.lan.LanBridge
import com.keyboardtv.ime.qr.QrPanelView

/**
 * M2 IME service: custom keyboard + QR/LAN bridge.
 */
class TvImeService : InputMethodService(), InputSink, LanBridge.Listener,
    TvInputController.Host {

    private var controller: TvInputController? = null
    private var keyboard: KeyboardSurface? = null
    private var hint: TextView? = null
    private var hintRow: LinearLayout? = null
    private var qrPanel: QrPanelView? = null
    private var content: FrameLayout? = null
    private var qrVisible = false
    private var currentInfo: EditorInfo? = null
    private var pendingInfo: EditorInfo? = null
    private lateinit var lanBridge: LanBridge

    override fun onCreate() {
        super.onCreate()
        lanBridge = LanBridge(this, this, this)
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.tv_bg))
        }

        val hintView = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.tv_hint))
            textSize = 15f
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            isFocusable = false
        }
        hint = hintView

        val hintIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_hint_scan)
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                marginEnd = dp(8)
            }
        }

        val hintRowView = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isFocusable = false
            addView(hintIcon)
            addView(hintView)
        }
        hintRow = hintRowView

        val keyboardView = KeyboardSurface(this)
        keyboard = keyboardView

        val qr = QrPanelView(this).apply {
            visibility = View.GONE
            onBack = { hideQrPanel() }
        }
        qrPanel = qr

        val contentView = FrameLayout(this)
        content = contentView
        contentView.addView(
            keyboardView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        contentView.addView(
            qr,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val inputController = TvInputController(this, keyboardView, hintView, this)
        controller = inputController
        pendingInfo?.let(inputController::onStartInput)

        root.addView(
            hintRowView,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40))
        )
        root.addView(
            contentView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        keyboardView.requestFocus()
        return root
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        pendingInfo = attribute
        currentInfo = attribute
        attribute?.let { controller?.onStartInput(it) }
        if (EditorInfoUtils.isPassword(attribute)) {
            lanBridge.stop()
            if (qrVisible) hideQrPanel()
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (info != null) {
            currentInfo = info
            controller?.onStartInput(info)
        }
        controller?.onStartInputView()
        if (EditorInfoUtils.isPassword(currentInfo)) {
            lanBridge.stop()
        } else {
            lanBridge.start()
        }
        if (qrVisible) updateQrPanel()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        if (qrVisible) hideQrPanel()
        lanBridge.stop()
        controller?.onFinishInputView()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        lanBridge.stop()
        super.onDestroy()
    }

    override fun onShowQr() {
        if (EditorInfoUtils.isPassword(currentInfo)) {
            controller?.refreshHint()
            return
        }
        showQrPanel()
        if (lanBridge.state != LanBridge.State.RUNNING &&
            lanBridge.state != LanBridge.State.STARTING
        ) {
            lanBridge.start()
        }
        updateQrPanel()
    }

    override fun onState(state: LanBridge.State, url: String?, message: String?) {
        if (!qrVisible) return
        val panel = qrPanel ?: return
        when (state) {
            LanBridge.State.RUNNING -> if (url != null) panel.setUrl(url) else panel.showError(message)
            LanBridge.State.STARTING -> panel.showStarting()
            LanBridge.State.NO_NETWORK -> panel.showNoNetwork()
            LanBridge.State.ERROR -> panel.showError(message)
            LanBridge.State.STOPPED -> panel.showStarting()
        }
        panel.setClients(lanBridge.clientCount)
    }

    override fun onClientsChanged(count: Int) {
        if (qrVisible) qrPanel?.setClients(count)
    }

    override fun onTextPreview(text: String) {
        if (qrVisible) qrPanel?.setLastText(text)
    }

    private fun showQrPanel() {
        if (qrVisible) return
        qrVisible = true
        keyboard?.visibility = View.GONE
        qrPanel?.visibility = View.VISIBLE
        hintRow?.visibility = View.GONE
        content?.requestLayout()
        updateQrPanel()
    }

    private fun hideQrPanel() {
        if (!qrVisible) return
        qrVisible = false
        qrPanel?.visibility = View.GONE
        hintRow?.visibility = View.VISIBLE
        keyboard?.visibility = View.VISIBLE
        keyboard?.requestFocus()
        controller?.refreshHint()
        content?.requestLayout()
    }

    private fun updateQrPanel() {
        val panel = qrPanel ?: return
        when (lanBridge.state) {
            LanBridge.State.RUNNING -> lanBridge.url?.let(panel::setUrl) ?: panel.showError(null)
            LanBridge.State.STARTING -> panel.showStarting()
            LanBridge.State.NO_NETWORK -> panel.showNoNetwork()
            LanBridge.State.ERROR -> panel.showError(null)
            LanBridge.State.STOPPED -> panel.showStarting()
        }
        panel.setClients(lanBridge.clientCount)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (qrVisible) {
            return when (keyCode) {
                KeyEvent.KEYCODE_BACK -> {
                    hideQrPanel()
                    true
                }
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN -> true
                else -> false
            }
        }
        if (isInputViewShown && controller?.handleKeyDown(keyCode, event) == true) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (qrVisible &&
            (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)
        ) {
            hideQrPanel()
            return true
        }
        if (qrVisible) return false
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

    // ---- InputSink -------------------------------------------------------

    override fun commitText(text: String): Boolean {
        if (EditorInfoUtils.isPassword(currentInfo)) return false
        val connection = currentInputConnection ?: return false
        connection.commitText(text, 1)
        return true
    }

    override fun backspace(count: Int): Boolean {
        val connection = currentInputConnection ?: return false
        repeat(count.coerceIn(1, 50)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                connection.deleteSurroundingTextInCodePoints(1, 0)
            } else {
                connection.deleteSurroundingText(1, 0)
            }
        }
        return true
    }

    override fun moveCursor(left: Boolean, count: Int): Boolean {
        val connection = currentInputConnection ?: return false
        repeat(count.coerceIn(1, 50)) {
            val before = connection.getTextBeforeCursor(10000, 0)?.length ?: 0
            if (left) {
                if (before > 0) connection.setSelection(before - 1, before - 1)
            } else {
                val after = connection.getTextAfterCursor(10000, 0)?.length ?: 0
                if (after > 0) connection.setSelection(before + 1, before + 1)
            }
        }
        return true
    }

    override fun enter(): Boolean {
        val connection = currentInputConnection ?: return false
        val info = currentInfo
        if (info != null && info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0) {
            connection.commitText("\n", 1)
            return true
        }
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
            ?: EditorInfo.IME_ACTION_NONE
        return if (action == EditorInfo.IME_ACTION_NONE ||
            action == EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            requestHideSelf(0)
            true
        } else {
            connection.performEditorAction(action)
        }
    }

    override fun clear(): Boolean {
        val connection = currentInputConnection ?: return false
        val before = connection.getTextBeforeCursor(10000, 0)?.length ?: 0
        val after = connection.getTextAfterCursor(10000, 0)?.length ?: 0
        connection.deleteSurroundingText(before, after)
        return true
    }

    override fun hide(): Boolean {
        requestHideSelf(0)
        return true
    }

    override fun editorKind(): String = EditorInfoUtils.kind(currentInfo)

    override fun actionLabel(): String = EditorInfoUtils.actionLabel(this, currentInfo)

    override fun isPassword(): Boolean = EditorInfoUtils.isPassword(currentInfo)

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
