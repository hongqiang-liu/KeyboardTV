package com.keyboardtv.ime.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

/**
 * Installs a downloaded update APK through a PackageInstaller session.
 * The system shows its own confirmation dialog; no silent install is attempted.
 */
object UpdateInstaller {

    const val ACTION_INSTALL_RESULT = "com.keyboardtv.ime.action.INSTALL_RESULT"

    /** True when the user must first allow installing unknown apps in system Settings. */
    fun needsUnknownSourcesPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return !context.packageManager.canRequestPackageInstalls()
    }

    /** Returns null when the APK is this app and newer than the installed version. */
    fun verifyUpdateApk(context: Context, apkFile: File): String? {
        if (!apkFile.exists() || apkFile.length() == 0L) return "Update file is missing"
        val archiveInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
        } catch (_: Exception) {
            null
        } ?: return "Downloaded file is not a valid APK"

        if (archiveInfo.packageName != context.packageName) {
            return "Update package does not match this app"
        }
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        val currentVersionCode = installedVersionCode(context)
        if (archiveVersionCode <= currentVersionCode) {
            return "Downloaded package is not newer than the installed version"
        }
        return null
    }

    @Throws(Exception::class)
    fun startInstall(context: Context, apkFile: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        ).apply {
            setSize(apkFile.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setInstallReason(PackageManager.INSTALL_REASON_USER)
            }
        }
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        try {
            session.openWrite("base.apk", 0, apkFile.length()).use { output ->
                apkFile.inputStream().use { input -> input.copyTo(output) }
                session.fsync(output)
            }
            session.commit(buildStatusPendingIntent(context).intentSender)
        } catch (e: Exception) {
            session.abandon()
            throw e
        } finally {
            session.close()
        }
    }

    private fun buildStatusPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, InstallResultReceiver::class.java).apply {
            action = ACTION_INSTALL_RESULT
            setPackage(context.packageName)
        }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags = flags or PendingIntent.FLAG_MUTABLE
        }
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    private fun installedVersionCode(context: Context): Long {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                ).longVersionCode
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0).versionCode.toLong()
            }
        } catch (_: PackageManager.NameNotFoundException) {
            0L
        }
    }
}
