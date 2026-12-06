package com.keyboardtv.ime.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.keyboardtv.ime.R

/**
 * Product home screen: setup status, onboarding, feature overview and a small
 * input playground. No developer-only information is shown.
 */
class GuideActivity : Activity() {

    private lateinit var statusDot: TextView
    private lateinit var statusText: TextView
    private lateinit var primaryAction: Button
    private lateinit var testInput: EditText
    private lateinit var imm: InputMethodManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        setContentView(R.layout.activity_guide)

        imm = getSystemService(InputMethodManager::class.java)
        statusDot = findViewById(R.id.statusDot)
        statusText = findViewById(R.id.statusText)
        primaryAction = findViewById(R.id.primaryAction)
        testInput = findViewById(R.id.test_input)

        primaryAction.setOnClickListener { openKeyboardSettings() }

        findViewById<TextView>(R.id.versionText).text = getString(
            R.string.home_version,
            packageVersionName()
        )

        findViewById<Button>(R.id.show_keyboard).setOnClickListener {
            testInput.requestFocus()
            testInput.postDelayed({ showIme(testInput) }, 120)
        }

        refreshStatus()
        primaryAction.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val enabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val currentId = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        )
        val current = currentId?.startsWith(packageName) == true

        when {
            current -> {
                statusDot.setTextColor(getColor(R.color.tv_ok))
                statusText.setTextColor(getColor(R.color.tv_ok))
                statusText.setText(R.string.home_status_current)
                primaryAction.setText(R.string.home_primary_settings_short)
            }
            enabled -> {
                statusDot.setTextColor(getColor(R.color.tv_warn))
                statusText.setTextColor(getColor(R.color.tv_warn))
                statusText.setText(R.string.home_status_enabled)
                primaryAction.setText(R.string.home_primary_settings)
            }
            else -> {
                statusDot.setTextColor(getColor(R.color.tv_error))
                statusText.setTextColor(getColor(R.color.tv_error))
                statusText.setText(R.string.home_status_disabled)
                primaryAction.setText(R.string.home_primary_enable)
            }
        }
    }

    private fun openKeyboardSettings() {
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

    private fun showIme(view: EditText) {
        val shown = imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        if (!shown) {
            @Suppress("DEPRECATION")
            imm.showSoftInput(view, InputMethodManager.SHOW_FORCED)
        }
    }

    private fun packageVersionName(): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                ).versionName ?: ""
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0).versionName ?: ""
            }
        } catch (_: PackageManager.NameNotFoundException) {
            ""
        }
    }
}
