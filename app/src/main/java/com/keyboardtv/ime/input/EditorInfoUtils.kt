package com.keyboardtv.ime.input

import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.keyboardtv.ime.R

/**
 * Shared EditorInfo classification used by the keyboard and the LAN bridge.
 */
object EditorInfoUtils {

    fun isPassword(info: EditorInfo?): Boolean {
        val inputType = info?.inputType ?: return false
        if ((inputType and InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT) return false
        return when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> true
            else -> false
        }
    }

    fun isNumeric(info: EditorInfo?): Boolean {
        val inputType = info?.inputType ?: return false
        return when (inputType and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_NUMBER,
            InputType.TYPE_CLASS_PHONE,
            InputType.TYPE_CLASS_DATETIME -> true
            else -> false
        }
    }

    fun kind(info: EditorInfo?): String {
        if (info == null) return "text"
        if (isPassword(info)) return "password"
        if (isNumeric(info)) return "number"
        val inputType = info.inputType
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if ((inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT) {
            when (variation) {
                InputType.TYPE_TEXT_VARIATION_URI,
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> return "url"
            }
            if (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0) return "multiline"
        }
        return "text"
    }

    fun actionLabel(context: Context, info: EditorInfo?): String {
        val explicit = info?.actionLabel?.toString()?.trim()
        if (!explicit.isNullOrEmpty()) return explicit
        return when (info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)) {
            EditorInfo.IME_ACTION_GO -> context.getString(R.string.label_go_key)
            EditorInfo.IME_ACTION_SEARCH -> context.getString(R.string.label_search_key)
            EditorInfo.IME_ACTION_SEND -> context.getString(R.string.label_send_key)
            EditorInfo.IME_ACTION_NEXT -> context.getString(R.string.label_next_key)
            else -> context.getString(R.string.key_start)
        }
    }
}
