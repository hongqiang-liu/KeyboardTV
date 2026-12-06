package com.keyboardtv.ime.lan

/**
 * Operations the LAN bridge can perform on the active input connection.
 * Implementations must be safe to call on the Android main thread.
 */
interface InputSink {
    fun commitText(text: String): Boolean
    fun backspace(count: Int): Boolean
    fun moveCursor(left: Boolean, count: Int): Boolean
    fun enter(): Boolean
    fun clear(): Boolean
    fun hide(): Boolean
    fun editorKind(): String
    fun actionLabel(): String
    fun isPassword(): Boolean
}
