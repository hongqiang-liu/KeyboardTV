package com.keyboardtv.ime.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.keyboardtv.ime.R
import com.keyboardtv.ime.update.UpdateInfo
import com.keyboardtv.ime.update.UpdateInstaller
import com.keyboardtv.ime.update.UpdateManager
import java.io.File
import java.util.concurrent.Executors

/**
 * Product home screen: setup status, onboarding, feature overview and a small
 * input playground. No developer-only information is shown.
 */
class GuideActivity : Activity() {

    private lateinit var statusDot: TextView
    private lateinit var statusText: TextView
    private lateinit var primaryAction: Button
    private lateinit var testInput: EditText
    private lateinit var checkUpdateButton: Button
    private lateinit var imm: InputMethodManager

    private val mainHandler = Handler(Looper.getMainLooper())
    private val updateExecutor = Executors.newSingleThreadExecutor()
    private var updateCheckRunning = false
    private var updateDownloadRunning = false
    private var pendingUpdate: UpdateInfo? = null
    private var downloadDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        setContentView(R.layout.activity_guide)

        imm = getSystemService(InputMethodManager::class.java)
        statusDot = findViewById(R.id.statusDot)
        statusText = findViewById(R.id.statusText)
        primaryAction = findViewById(R.id.primaryAction)
        testInput = findViewById(R.id.test_input)
        checkUpdateButton = findViewById(R.id.checkUpdate)

        primaryAction.setOnClickListener { openKeyboardSettings() }
        checkUpdateButton.setOnClickListener { checkForUpdates() }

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
        val pending = pendingUpdate
        if (pending != null && !UpdateInstaller.needsUnknownSourcesPermission(this)) {
            pendingUpdate = null
            downloadAndInstall(pending)
        }
    }

    override fun onDestroy() {
        downloadDialog?.dismiss()
        downloadDialog = null
        updateExecutor.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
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

    private fun checkForUpdates() {
        if (updateCheckRunning || updateDownloadRunning) return
        updateCheckRunning = true
        checkUpdateButton.isEnabled = false
        checkUpdateButton.text = getString(R.string.update_checking)
        val currentVersion = packageVersionName()

        updateExecutor.execute {
            val result = runCatching { UpdateManager.fetchLatestRelease() }
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                updateCheckRunning = false
                checkUpdateButton.isEnabled = true
                checkUpdateButton.text = getString(R.string.home_update_button)
                result.onSuccess { info ->
                    if (UpdateManager.isRemoteNewer(info.versionName, currentVersion)) {
                        showUpdateAvailable(info)
                    } else {
                        Toast.makeText(
                            this,
                            getString(R.string.update_latest, currentVersion),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }.onFailure { error ->
                    Toast.makeText(
                        this,
                        getString(R.string.update_check_failed, error.message ?: ""),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun showUpdateAvailable(info: UpdateInfo) {
        val notes = info.notes.trim().take(600)
        val message = buildString {
            append(getString(R.string.update_dialog_message, info.versionName, packageVersionName()))
            if (notes.isNotEmpty()) {
                append("\n\n")
                append(notes)
            }
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.update_dialog_title)
            .setMessage(message)
            .setPositiveButton(R.string.update_now) { _, _ -> startUpdate(info) }
            .setNegativeButton(R.string.update_later, null)
            .show()
    }

    private fun startUpdate(info: UpdateInfo) {
        if (updateDownloadRunning) return
        if (UpdateInstaller.needsUnknownSourcesPermission(this)) {
            pendingUpdate = info
            openUnknownSourcesSettings()
            return
        }
        downloadAndInstall(info)
    }

    private fun openUnknownSourcesSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:$packageName")
        )
        try {
            startActivity(intent)
            Toast.makeText(this, R.string.update_allow_install, Toast.LENGTH_LONG).show()
        } catch (_: ActivityNotFoundException) {
            pendingUpdate = null
            Toast.makeText(this, R.string.update_allow_install_manual, Toast.LENGTH_LONG).show()
        }
    }

    private fun downloadAndInstall(info: UpdateInfo) {
        if (updateDownloadRunning) return
        updateDownloadRunning = true
        val apkFile = File(File(cacheDir, "update"), "KeyboardTV-update.apk")

        val density = resources.displayMetrics.density
        val padding = (24 * density).toInt()
        val progressBar = ProgressBar(
            this,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            isIndeterminate = info.sizeBytes <= 0L
        }
        val container = FrameLayout(this).apply {
            setPadding(padding, padding, padding, padding)
            addView(
                progressBar,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.update_downloading)
            .setView(container)
            .setCancelable(false)
            .create()
        dialog.show()
        downloadDialog = dialog

        var lastProgressPost = 0L
        updateExecutor.execute {
            val result = runCatching {
                UpdateManager.downloadApk(info.downloadUrl, apkFile) { percent ->
                    val now = SystemClock.uptimeMillis()
                    if (now - lastProgressPost >= 100 || percent == 100) {
                        lastProgressPost = now
                        mainHandler.post {
                            if (!isFinishing && !isDestroyed) {
                                progressBar.isIndeterminate = false
                                progressBar.progress = percent
                            }
                        }
                    }
                }
            }
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                updateDownloadRunning = false
                downloadDialog?.dismiss()
                downloadDialog = null
                result.onSuccess {
                    val verifyError = UpdateInstaller.verifyUpdateApk(this, apkFile)
                    if (verifyError != null) {
                        Toast.makeText(
                            this,
                            getString(R.string.update_failed, verifyError),
                            Toast.LENGTH_LONG
                        ).show()
                        return@onSuccess
                    }
                    try {
                        UpdateInstaller.startInstall(this, apkFile)
                    } catch (e: Exception) {
                        Toast.makeText(
                            this,
                            getString(R.string.update_failed, e.message ?: ""),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }.onFailure { error ->
                    Toast.makeText(
                        this,
                        getString(R.string.update_failed, error.message ?: ""),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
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
