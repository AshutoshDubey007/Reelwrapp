package com.reelwrapped.app.data.local

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

/**
 * Installation-scoped local completion marker for the first-launch "Lost in the Scrollverse"
 * cinematic introduction.
 *
 * Stored strictly inside [Context.getNoBackupFilesDir] and bound to the current package's
 * [PackageInfo.firstInstallTime]:
 * - Excluded by Android OS from Auto Backup and Device-to-Device transfer without disabling
 *   backups for unrelated user data.
 * - Independent of Google / Supabase authentication and cloud-synchronized preferences.
 * - Cleared automatically on app uninstall and Settings -> Clear Data.
 * - Preserved across normal restarts, force stops, sign-out/sign-in, and APK updates.
 */
class InstallIntroStore(
    private val context: Context,
    private val installTimingProvider: InstallTimingProvider = PackageManagerInstallTimingProvider(context)
) {
    interface InstallTimingProvider {
        fun getInstallTimes(): InstallTimes
    }

    data class InstallTimes(
        val firstInstallTimeMs: Long,
        val lastUpdateTimeMs: Long
    ) {
        val isUpdatedInstall: Boolean
            get() = lastUpdateTimeMs > firstInstallTimeMs && firstInstallTimeMs > 0L
    }

    private class PackageManagerInstallTimingProvider(
        private val context: Context
    ) : InstallTimingProvider {
        override fun getInstallTimes(): InstallTimes {
            val info: PackageInfo? = runCatching {
                val pm = context.packageManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(context.packageName, 0)
                }
            }.getOrNull()
            return InstallTimes(
                firstInstallTimeMs = info?.firstInstallTime ?: 0L,
                lastUpdateTimeMs = info?.lastUpdateTime ?: 0L
            )
        }
    }

    private val markerFile: File
        get() = File(context.noBackupFilesDir, MARKER_FILE_NAME)

    @Synchronized
    fun hasCompletedForCurrentInstall(legacyDataStoreCompleted: Boolean = false): Boolean {
        val times = installTimingProvider.getInstallTimes()
        val file = markerFile
        if (file.exists()) {
            val recordedInstallMs = runCatching {
                file.readText().trim().substringBefore(':').toLongOrNull()
            }.getOrNull()
            if (recordedInstallMs != null && recordedInstallMs == times.firstInstallTimeMs) {
                return true
            }
            // Marker came from a different installation timestamp -> ignore and clear stale file.
            runCatching { file.delete() }
            return false
        }

        // Preserve completion across an app update from an older build that used DataStore,
        // while never trusting legacy DataStore on a fresh install / reinstall where
        // firstInstallTimeMs == lastUpdateTimeMs.
        if (legacyDataStoreCompleted && times.isUpdatedInstall) {
            writeMarker(times.firstInstallTimeMs)
            return true
        }
        return false
    }

    @Synchronized
    fun markCompletedForCurrentInstall() {
        val times = installTimingProvider.getInstallTimes()
        writeMarker(times.firstInstallTimeMs)
    }

    @Synchronized
    fun clear() {
        runCatching { markerFile.delete() }
    }

    private fun writeMarker(firstInstallTimeMs: Long) {
        runCatching {
            val dir = markerFile.parentFile
            if (dir != null && !dir.exists()) {
                dir.mkdirs()
            }
            markerFile.writeText("$firstInstallTimeMs:v1")
        }
    }

    companion object {
        const val MARKER_FILE_NAME = "wrappiz_intro_install_marker.v1"
    }
}
