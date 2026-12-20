package com.aura.aod.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.aura.aod.shared.AuraConfigContract as C

data class AppEntry(
    val packageName: String,
    val label: String,
    val isMediaCandidate: Boolean,
    val isInstalled: Boolean
)

/**
 * Discovers installed media players and launcher apps without needing QUERY_ALL_PACKAGES
 * (uses explicit <queries> declarations in AndroidManifest.xml).
 */
object InstalledAppsRepo {

    fun loadApps(context: Context, currentAllowlist: Set<String>): List<AppEntry> {
        val pm = context.packageManager
        val mediaPackages = LinkedHashSet<String>()
        val launcherPackages = LinkedHashMap<String, String>()

        val mediaIntents = listOf(
            Intent("android.media.browse.MediaBrowserService"),
            Intent(Intent.ACTION_MEDIA_BUTTON)
        )
        for (intent in mediaIntents) {
            val matches = queryIntentServicesOrReceivers(pm, intent)
            mediaPackages.addAll(matches)
        }

        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val launcherInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        for (info in launcherInfos) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == C.MODULE_PACKAGE) continue
            val label = info.loadLabel(pm)?.toString()?.ifBlank { pkg } ?: pkg
            launcherPackages[pkg] = label
        }

        val allPackages = LinkedHashSet<String>().apply {
            addAll(mediaPackages)
            addAll(currentAllowlist)
            addAll(launcherPackages.keys)
        }

        return allPackages.map { pkg ->
            val installedLabel = launcherPackages[pkg] ?: lookupLabel(pm, pkg)
            val isInstalled = installedLabel != null
            AppEntry(
                packageName = pkg,
                label = installedLabel ?: pkg,
                isMediaCandidate = pkg in mediaPackages || pkg in C.DEFAULT_ALLOWED_PACKAGES,
                isInstalled = isInstalled
            )
        }.sortedWith(
            compareByDescending<AppEntry> { it.packageName in currentAllowlist }
                .thenByDescending { it.isMediaCandidate && it.isInstalled }
                .thenByDescending { it.isInstalled }
                .thenBy { it.label.lowercase() }
        )
    }

    private fun queryIntentServicesOrReceivers(pm: PackageManager, intent: Intent): Set<String> {
        val result = LinkedHashSet<String>()
        val services = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentServices(intent, 0)
        }
        services.mapNotNullTo(result) { it.serviceInfo?.packageName }

        val receivers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryBroadcastReceivers(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryBroadcastReceivers(intent, 0)
        }
        receivers.mapNotNullTo(result) { it.activityInfo?.packageName }
        return result
    }

    private fun lookupLabel(pm: PackageManager, pkg: String): String? = try {
        val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
        pm.getApplicationLabel(appInfo).toString()
    } catch (_: Throwable) {
        null
    }
}
