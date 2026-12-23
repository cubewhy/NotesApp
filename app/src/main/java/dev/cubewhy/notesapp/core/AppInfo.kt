package dev.cubewhy.notesapp.core

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

object AppInfo {
    const val GITHUB_URL = "https://github.com/cubewhy/NotesApp"
    const val GITHUB_LATEST_RELEASE_API =
        "https://api.github.com/repos/cubewhy/NotesApp/releases/latest"

    fun versionName(context: Context): String {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }
}
