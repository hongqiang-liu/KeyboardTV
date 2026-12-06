package com.keyboardtv.ime.keyboard

import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import com.keyboardtv.ime.R

/**
 * Connects the TV keyboard surface to InputConnection and D-pad key events.
 */
class TvInputController(
    private val service: InputMethodService,
    private val view: KeyboardSurface,
    private val hintView: TextView
) : KeyboardSurface.Listener {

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
        view.setActionLabel(actionLabel(info))
        updateDefaultHint()
    }

    fun onStartInputView() {
        view.requestFocus()
        view.focusInitial(if (isNumeric()) "num_5" else "letter_k")
        updateDefaultHint()
    }

    fun onFinishInputView() {
        handler.removeCallbacks(resetHint)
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
            KeyAction.QR -> showHint(
                if (isPassword()) R.string.hint_password else R.string.hint_qr
            )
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

    private fun actionLabel(info: EditorInfo): String {
        val explicit = info.actionLabel?.toString()?.trim()
        if (!explicit.isNullOrEmpty()) return explicit
        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> service.getString(R.string.label_go_key)
            EditorInfo.IME_ACTION_SEARCH -> service.getString(R.string.label_search_key)
            EditorInfo.IME_ACTION_SEND -> service.getString(R.string.label_send_key)
            EditorInfo.IME_ACTION_NEXT -> service.getString(R.string.label_next_key)
            else -> service.getString(R.string.key_start)
        }
    }

    private fun isNumeric(): Boolean {
        val inputType = editorInfo?.inputType ?: return false
        return when (inputType and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_NUMBER,
            InputType.TYPE_CLASS_PHONE,
            InputType.TYPE_CLASS_DATETIME -> true
            else -> false
        }
    }

    private fun isPassword(): Boolean {
        val inputType = editorInfo?.inputType ?: return false
        if ((inputType and InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT) return false
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
    }

    private fun updateDefaultHint() {
        hintView.text = service.getString(
            if (isPassword()) R.string.hint_password else R.string.hint_default
        )
    }

    private fun showHint(resId: Int) {
        handler.removeCallbacks(resetHint)
        hintView.text = service.getString(resId)
        handler.postDelayed(resetHint, 2500)
    }
}
