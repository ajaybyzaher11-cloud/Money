package com.example.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.MainActivity
import java.io.File

/**
 * Automatically relaunches Money with the newest version right after an in-place APK update completes,
 * and cleans up the downloaded installer APK from cache.
 */
class UpdateReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        // Clean up temporary downloaded APK file
        runCatching {
            val cachedApk = File(context.cacheDir, "updates/Money-latest.apk")
            if (cachedApk.exists()) cachedApk.delete()
        }

        // Relaunch the app immediately into the newest version
        runCatching {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            context.startActivity(launchIntent)
        }
    }
}
