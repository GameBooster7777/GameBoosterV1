package com.boost.game

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

object BoosterEngine {

    fun isRootAvailable(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor()
            output.contains("uid=0")
        } catch (_: Exception) {
            false
        }
    }

    fun getFreeRamMb(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.availMem / (1024 * 1024)
    }

    fun getTotalRamMb(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.totalMem / (1024 * 1024)
    }

    fun getInstalledApps(context: Context, protectedPackages: Set<String>): List<AppItem> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        return resolveList
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .mapNotNull { pkg ->
                try {
                    val appInfo = pm.getApplicationInfo(pkg, 0)
                    val label = pm.getApplicationLabel(appInfo).toString()
                    val icon = pm.getApplicationIcon(appInfo)
                    AppItem(
                        packageName = pkg,
                        label = label,
                        icon = icon,
                        isProtected = protectedPackages.contains(pkg)
                    )
                } catch (_: Exception) {
                    null
                }
            }
            .sortedBy { it.label.lowercase() }
    }

    fun setDoNotDisturb(context: Context, enable: Boolean): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !nm.isNotificationPolicyAccessGranted) {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val filter = if (enable) {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }
        nm.setInterruptionFilter(filter)
        return true
    }

    fun boostBackground(
        context: Context,
        allApps: List<AppItem>,
        protectedPackages: Set<String>,
        forceKillWithRoot: Boolean
    ): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        var killedCount = 0

        for (app in allApps) {
            if (protectedPackages.contains(app.packageName) || app.isSelected) continue
            try {
                @Suppress("DEPRECATION")
                am.killBackgroundProcesses(app.packageName)
                killedCount++
            } catch (_: Exception) {
            }
        }

        if (forceKillWithRoot && isRootAvailable()) {
            val targets = allApps
                .filter { !protectedPackages.contains(it.packageName) && !it.isSelected }
                .map { it.packageName }

            if (targets.isNotEmpty()) {
                try {
                    val cmd = targets.joinToString("; ") { "am force-stop $it" }
                    val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
                    proc.waitFor()
                } catch (_: Exception) {
                }
            }
        }
        return killedCount
    }

    fun launchApp(context: Context, packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return true
    }
}
