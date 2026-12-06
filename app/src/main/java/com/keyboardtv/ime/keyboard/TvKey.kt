package com.keyboardtv.ime.keyboard

import android.graphics.RectF

enum class KeyAction {
    CHAR, SHIFT, BACKSPACE, MODE, LANG, HIDE, ACTION, SPACE, LEFT, RIGHT, QR
}

enum class KeyBlock {
    QR, NUMBER, LETTER, FUNCTION
}

enum class KeyboardMode {
    LETTERS, SYMBOLS
}

/**
 * One visual key. The rect is assigned by [KeyboardSurface] on measure.
 */
data class TvKey(
    val id: String,
    val label: String,
    val action: KeyAction = KeyAction.CHAR,
    val output: String = label,
    val secondary: String? = null,
    val block: KeyBlock = KeyBlock.LETTER,
    val row: Int = 0,
    val col: Int = 0,
    val rowSpan: Int = 1,
    val colSpan: Int = 1
) {
    val rect: RectF = RectF()
    var displayLabel: String = label
}
