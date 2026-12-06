package com.keyboardtv.ime.keyboard

import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import com.keyboardtv.ime.R
import com.keyboardtv.ime.input.EditorInfoUtils

/**
 * Connects the TV keyboard surface to InputConnection and D-pad key events.
 */
class TvInputController(
    private val service: InputMethodService,
    private val view: KeyboardSurface,
    private val hintView: TextView,
    private val host: Host
) : KeyboardSurface.Listener {

    interface Host {
        fun onShowQr()
    }

    private val handler = Handler(Looper.getMainLooper())
    private var editorInfo: EditorInfo? = null
    private var mode = KeyboardMode.LETTERS
    private var shift = false

    private val resetHint = Runnable { updateDefaultHint() }

    init {
        view.listener = this
        updateDefaultHint()
    }

    fun onStartInput(info: EditorInfo) {
        editorInfo = info
        mode = KeyboardMode.LETTERS
        shift = false
        view.setMode(mode)
        view.setShift(false)
        view.setActionLabel(EditorInfoUtils.actionLabel(service, info))
        updateDefaultHint()
    }

    fun onStartInputView() {
        view.requestFocus()
        view.focusInitial(if (EditorInfoUtils.isNumeric(editorInfo)) "num_5" else "letter_k")
        updateDefaultHint()
    }

    fun onFinishInputView() {
        handler.removeCallbacks(resetHint)
    }

    fun refreshHint() {
        updateDefaultHint()
    }

    fun handleKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> return view.moveFocus(KeyboardSurface.Direction.LEFT)
            KeyEvent.KEYCODE_DPAD_RIGHT -> return view.moveFocus(KeyboardSurface.Direction.RIGHT)
            KeyEvent.KEYCODE_DPAD_UP -> return view.moveFocus(KeyboardSurface.Direction.UP)
            KeyEvent.KEYCODE_DPAD_DOWN -> return view.moveFocus(KeyboardSurface.Direction.DOWN)
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER -> return true // commit on key up
            KeyEvent.KEYCODE_DEL -> {
                delete()
                return true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (mode != KeyboardMode.LETTERS) {
                    setMode(KeyboardMode.LETTERS)
                    return true
                }
                return false
            }
        }
        return false
    }

    fun handleKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        ) {
            return view.commitFocused()
        }
        return false
    }

    override fun onKey(key: TvKey) {
        when (key.action) {
            KeyAction.CHAR -> {
                val isLetter = key.output.length == 1 && key.output[0].isLetter()
                commit(key.output)
                if (shift && isLetter) {
                    setShift(false)
                }
            }
            KeyAction.SHIFT -> setShift(!shift)
            KeyAction.BACKSPACE -> delete()
            KeyAction.MODE -> setMode(
                if (mode == KeyboardMode.LETTERS) KeyboardMode.SYMBOLS
                else KeyboardMode.LETTERS
            )
            KeyAction.LANG -> showHint(R.string.hint_lang)
            KeyAction.HIDE -> service.requestHideSelf(0)
            KeyAction.ACTION -> performEditorAction()
            KeyAction.SPACE -> commit(" ")
            KeyAction.LEFT -> moveCursor(left = true)
            KeyAction.RIGHT -> moveCursor(left = false)
            KeyAction.QR -> {
                if (EditorInfoUtils.isPassword(editorInfo)) {
                    showHint(R.string.hint_password)
                } else {
                    host.onShowQr()
                }
            }
        }
    }

    private fun setMode(newMode: KeyboardMode) {
        mode = newMode
        if (shift) {
            shift = false
            view.setShift(false)
        }
        view.setMode(newMode)
    }

    private fun setShift(enabled: Boolean) {
        shift = enabled
        view.setShift(enabled)
    }

    private fun commit(text: String) {
        service.currentInputConnection?.commitText(text, 1)
    }

    private fun delete() {
        val connection = service.currentInputConnection ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            connection.deleteSurroundingTextInCodePoints(1, 0)
        } else {
            connection.deleteSurroundingText(1, 0)
        }
    }

    private fun moveCursor(left: Boolean) {
        val connection = service.currentInputConnection ?: return
        val before = connection.getTextBeforeCursor(10000, 0)?.length ?: 0
        if (left) {
            if (before > 0) connection.setSelection(before - 1, before - 1)
        } else {
            val after = connection.getTextAfterCursor(10000, 0)?.length ?: 0
            if (after > 0) connection.setSelection(before + 1, before + 1)
        }
    }

    private fun performEditorAction() {
        val info = editorInfo
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
            ?: EditorInfo.IME_ACTION_NONE
        if (action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED) {
            service.requestHideSelf(0)
        } else {
            service.currentInputConnection?.performEditorAction(action)
        }
    }

    private fun updateDefaultHint() {
        hintView.text = service.getString(
            if (EditorInfoUtils.isPassword(editorInfo)) R.string.hint_password
            else R.string.hint_default
        )
    }

    private fun showHint(resId: Int) {
        handler.removeCallbacks(resetHint)
        hintView.text = service.getString(resId)
        handler.postDelayed(resetHint, 2500)
    }
}
