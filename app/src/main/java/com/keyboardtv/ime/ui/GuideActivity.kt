package com.keyboardtv.ime.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import com.keyboardtv.ime.R

/**
 * Small D-pad friendly page that explains how to enable the IME.
 *
 * It also contains a test EditText so the keyboard can be exercised without
 * leaving the app.
 */
class GuideActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_guide)

        findViewById<Button>(R.id.open_settings).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(
                    this,
                    R.string.guide_settings_unavailable,
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        val testInput = findViewById<EditText>(R.id.test_input)
        val imm = getSystemService(InputMethodManager::class.java)

        // The button click keeps focus on the button for a moment; return
        // focus to the field before asking for the keyboard.
        findViewById<Button>(R.id.show_keyboard).setOnClickListener {
            testInput.postDelayed({
                testInput.requestFocus()
                testInput.postDelayed({ showIme(testInput, imm) }, 120)
            }, 80)
        }

        // Give the remote something useful to land on. Post it so the
        // window has focus before we steal it from the scroll content.
        testInput.post {
            testInput.requestFocus()
            testInput.postDelayed({ showIme(testInput, imm) }, 350)
        }
    }

    private fun showIme(view: EditText, imm: InputMethodManager) {
        val shown = imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        if (!shown) {
            // Some TV builds suppress implicit requests when a hardware
            // keyboard is present; force it for the in-app test field.
            @Suppress("DEPRECATION")
            imm.showSoftInput(view, InputMethodManager.SHOW_FORCED)
        }
    }
}
