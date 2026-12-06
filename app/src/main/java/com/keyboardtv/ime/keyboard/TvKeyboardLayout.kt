package com.keyboardtv.ime.keyboard

import android.content.Context
import com.keyboardtv.ime.R
import java.util.Locale

/**
 * Builds the key list for the TV layout:
 *
 *   [ QR ] [ 1 2 3 ]   [ a b c d e f g ]   [ shift | hide ]
 *          [ 4 5 6 ]   [ h i j k l m n ]   [ 中/英 | ⌫     ]
 *          [ 7 8 9 ]   [ o p q r s t u ]   [ 123.! | 开始  ]
 *          [.com 0 @]  [ v w x y z ← → ]   [ 空格  |       ]
 */
object TvKeyboardLayout {

    fun build(
        context: Context,
        mode: KeyboardMode,
        shift: Boolean,
        actionLabel: String
    ): List<TvKey> {
        val keys = mutableListOf<TvKey>()

        // Left QR panel spans all four rows.
        keys += TvKey(
            id = "qr",
            label = "",
            action = KeyAction.QR,
            block = KeyBlock.QR,
            rowSpan = 4
        )

        // 3 x 4 numeric block.
        val numberRows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf(".com", "0", "@")
        )
        numberRows.forEachIndexed { row, labels ->
            labels.forEachIndexed { col, label ->
                val id = when (label) {
                    ".com" -> "num_dotcom"
                    "@" -> "num_at"
                    else -> "num_$label"
                }
                keys += TvKey(
                    id = id,
                    label = label,
                    action = KeyAction.CHAR,
                    output = label,
                    block = KeyBlock.NUMBER,
                    row = row,
                    col = col
                )
            }
        }

        // 7 x 4 letter/symbol block.
        if (mode == KeyboardMode.LETTERS) {
            val rows = listOf("abcdefg", "hijklmn", "opqrstu", "vwxyz")
            rows.forEachIndexed { row, chars ->
                chars.forEachIndexed { col, ch ->
                    val base = ch.toString()
                    val label = if (shift) base.uppercase(Locale.ROOT) else base
                    keys += TvKey(
                        id = "letter_$base",
                        label = label,
                        action = KeyAction.CHAR,
                        output = label,
                        block = KeyBlock.LETTER,
                        row = row,
                        col = col
                    )
                }
            }
        } else {
            val rows = listOf(
                listOf("!", "@", "#", "$", "%", "^", "&"),
                listOf("*", "(", ")", "_", "+", "{", "}"),
                listOf("[", "]", ":", ";", "'", "\"", "\\"),
                listOf("/", "?", "<", ">", "~")
            )
            rows.forEachIndexed { row, labels ->
                labels.forEachIndexed { col, label ->
                    keys += TvKey(
                        id = "sym_${row}_$col",
                        label = label,
                        action = KeyAction.CHAR,
                        output = label,
                        block = KeyBlock.LETTER,
                        row = row,
                        col = col
                    )
                }
            }
        }
        keys += TvKey(
            id = "arrow_left",
            label = "←",
            action = KeyAction.LEFT,
            block = KeyBlock.LETTER,
            row = 3,
            col = 5
        )
        keys += TvKey(
            id = "arrow_right",
            label = "→",
            action = KeyAction.RIGHT,
            block = KeyBlock.LETTER,
            row = 3,
            col = 6
        )

        // Right 2 x 4 function block. "Action" is two rows tall.
        keys += TvKey(
            id = "func_shift",
            label = "⇧",
            action = KeyAction.SHIFT,
            secondary = if (shift) "A" else "a",
            block = KeyBlock.FUNCTION,
            row = 0,
            col = 0
        )
        keys += TvKey(
            id = "func_hide",
            label = "",
            action = KeyAction.HIDE,
            block = KeyBlock.FUNCTION,
            row = 0,
            col = 1
        )
        keys += TvKey(
            id = "func_lang",
            label = context.getString(R.string.key_lang),
            action = KeyAction.LANG,
            block = KeyBlock.FUNCTION,
            row = 1,
            col = 0
        )
        keys += TvKey(
            id = "func_backspace",
            label = "",
            action = KeyAction.BACKSPACE,
            block = KeyBlock.FUNCTION,
            row = 1,
            col = 1
        )
        keys += TvKey(
            id = "func_mode",
            label = context.getString(
                if (mode == KeyboardMode.LETTERS) R.string.key_mode_symbols
                else R.string.key_mode_letters
            ),
            action = KeyAction.MODE,
            block = KeyBlock.FUNCTION,
            row = 2,
            col = 0
        )
        keys += TvKey(
            id = "func_action",
            label = actionLabel.ifBlank { context.getString(R.string.key_start) },
            action = KeyAction.ACTION,
            block = KeyBlock.FUNCTION,
            row = 2,
            col = 1,
            rowSpan = 2
        )
        keys += TvKey(
            id = "func_space",
            label = context.getString(R.string.key_space),
            action = KeyAction.SPACE,
            block = KeyBlock.FUNCTION,
            row = 3,
            col = 0
        )

        return keys
    }
}
