package com.keyboardtv.ime.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast
import com.keyboardtv.ime.R

/**
 * Receives PackageInstaller session status. On Android versions that hand back
 * a confirmation intent (STATUS_PENDING_USER_ACTION), launches the system
 * installer UI so the user can approve the update with the remote.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != UpdateInstaller.ACTION_INSTALL_RESULT) return
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        context.startActivity(confirm)
                    } catch (_: Exception) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.update_installer_unavailable),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.update_installed),
                    Toast.LENGTH_LONG
                ).show()
            }
            else -> {
                val reason = message?.takeIf { it.isNotBlank() } ?: "unknown error"
                Toast.makeText(
                    context,
                    context.getString(R.string.update_install_failed, reason),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
