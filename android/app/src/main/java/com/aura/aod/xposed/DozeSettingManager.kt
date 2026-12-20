package com.aura.aod.xposed

import android.app.ActivityManager
import android.content.ContentResolver
import android.content.Context
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import android.os.UserHandle
import android.provider.Settings
import com.aura.aod.shared.AuraConfigContract as C
import com.aura.aod.shared.AuraLog

/**
 * Manages Settings.Secure.doze_always_on for the CURRENT user only.
 * Persists the user's original value before overriding so disabling the module,
 * turning off the kill switch, or stopping music restores the exact prior state.
 *
 * Intentionally does NOT override battery saver, low battery, AOD schedules,
 * pocket detection, or ROM "only when charging" policies.
 */
class DozeSettingManager(
    private val context: Context,
    private val mainHandler: Handler
) {
    companion object {
        private const val SETTING_DOZE_ALWAYS_ON = "doze_always_on"
        private const val KEY_HAS_BACKUP = "has_backup_user_"
        private const val KEY_ORIGINAL_VALUE = "original_value_user_"
        private const val GO_TO_SLEEP_REASON_APPLICATION = 0
        private const val WAKE_REASON_APPLICATION = 2
    }

    private val backupPrefs by lazy {
        val storageContext = try {
            context.createDeviceProtectedStorageContext()
        } catch (_: Throwable) {
            context
        }
        try {
            storageContext.getSharedPreferences(C.BACKUP_PREFS_NAME, Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            context.getSharedPreferences(C.BACKUP_PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    @Volatile
    private var lastAppliedState: Boolean? = null

    private var wakeSleepRunnable: Runnable? = null

    fun currentUserId(): Int = try {
        val method = ActivityManager::class.java.getMethod("getCurrentUser")
        (method.invoke(null) as? Int) ?: reflectMyUserId()
    } catch (_: Throwable) {
        reflectMyUserId()
    }

    private fun reflectMyUserId(): Int = try {
        val myUserId = UserHandle::class.java.getMethod("myUserId")
        (myUserId.invoke(null) as? Int) ?: 0
    } catch (_: Throwable) {
        0
    }

    fun readDozeAlwaysOn(userId: Int = currentUserId()): Int = try {
        val method = Settings.Secure::class.java.getMethod(
            "getIntForUser",
            ContentResolver::class.java,
            String::class.java,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType
        )
        (method.invoke(null, context.contentResolver, SETTING_DOZE_ALWAYS_ON, 0, userId) as? Int) ?: 0
    } catch (_: Throwable) {
        Settings.Secure.getInt(context.contentResolver, SETTING_DOZE_ALWAYS_ON, 0)
    }

    private fun writeDozeAlwaysOn(value: Int, userId: Int): Boolean = try {
        val method = Settings.Secure::class.java.getMethod(
            "putIntForUser",
            ContentResolver::class.java,
            String::class.java,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType
        )
        (method.invoke(null, context.contentResolver, SETTING_DOZE_ALWAYS_ON, value, userId) as? Boolean) ?: true
    } catch (t: Throwable) {
        AuraLog.warnOnce("putIntForUser", "putIntForUser unavailable, falling back to Settings.Secure.putInt: ${t.message}")
        try {
            Settings.Secure.putInt(context.contentResolver, SETTING_DOZE_ALWAYS_ON, value)
        } catch (inner: Throwable) {
            AuraLog.e("Failed to write $SETTING_DOZE_ALWAYS_ON=$value", inner)
            false
        }
    }

    /**
     * Activates doze_always_on = 1 for the current user after backing up their original value.
     */
    fun activateForMusic(allowWakeSleepCycle: Boolean) {
        val userId = currentUserId()
        backupOriginalIfNeeded(userId)

        val currentVal = readDozeAlwaysOn(userId)
        if (currentVal != 1) {
            val success = writeDozeAlwaysOn(1, userId)
            AuraLog.i("doze_always_on -> 1 (user=$userId, ok=$success)")
            if (success) {
                logLiveWakefulnessProbe(allowWakeSleepCycle)
            }
        } else {
            AuraLog.d("doze_always_on already 1 for user=$userId")
        }
        lastAppliedState = true
    }

    /**
     * Restores the user's original doze_always_on value (typically 0).
     */
    fun restoreOriginal(userId: Int = currentUserId(), reason: String) {
        cancelWakeSleepCycle()
        val hasBackup = backupPrefs.getBoolean("$KEY_HAS_BACKUP$userId", false)
        if (!hasBackup) {
            lastAppliedState = false
            return
        }

        val originalValue = backupPrefs.getInt("$KEY_ORIGINAL_VALUE$userId", 0)
        val currentVal = readDozeAlwaysOn(userId)
        if (currentVal != originalValue) {
            val success = writeDozeAlwaysOn(originalValue, userId)
            AuraLog.i("doze_always_on restored -> $originalValue (user=$userId, reason=$reason, ok=$success)")
        } else {
            AuraLog.d("doze_always_on already at original $originalValue (user=$userId, reason=$reason)")
        }

        backupPrefs.edit()
            .remove("$KEY_HAS_BACKUP$userId")
            .remove("$KEY_ORIGINAL_VALUE$userId")
            .apply()
        lastAppliedState = false
    }

    /**
     * If SystemUI restarted while we had an active backup and module is now disabled,
     * restore immediately.
     */
    fun restoreAnyOrphanedBackup(reason: String) {
        val allKeys = backupPrefs.all.keys.filter { it.startsWith(KEY_HAS_BACKUP) }
        for (key in allKeys) {
            val userId = key.removePrefix(KEY_HAS_BACKUP).toIntOrNull() ?: continue
            if (backupPrefs.getBoolean(key, false)) {
                restoreOriginal(userId, reason)
            }
        }
    }

    fun isAodAvailableByConfig(): Boolean = try {
        val resId = context.resources.getIdentifier(
            "config_dozeAlwaysOnDisplayAvailable",
            "bool",
            "android"
        )
        if (resId != 0) context.resources.getBoolean(resId) else false
    } catch (_: Throwable) {
        false
    }

    fun isCurrentlyManaging(): Boolean = lastAppliedState == true

    private fun backupOriginalIfNeeded(userId: Int) {
        val keyHas = "$KEY_HAS_BACKUP$userId"
        if (backupPrefs.getBoolean(keyHas, false)) return

        val original = readDozeAlwaysOn(userId)
        backupPrefs.edit()
            .putBoolean(keyHas, true)
            .putInt("$KEY_ORIGINAL_VALUE$userId", original)
            .apply()
        AuraLog.i("Backed up original doze_always_on=$original for user=$userId")
    }

    /**
     * Logs whether changing doze_always_on while screen is already off transitions
     * wakefulness to Dozing immediately, and optionally performs a user-enabled
     * wake-then-sleep cycle via PowerManager.
     */
    private fun logLiveWakefulnessProbe(allowWakeSleepCycle: Boolean) {
        val pm = context.getSystemService(PowerManager::class.java) ?: return
        val wasInteractive = pm.isInteractive
        if (wasInteractive) return

        mainHandler.postDelayed({
            try {
                val wakefulness = readWakefulnessString(pm)
                AuraLog.i("Live probe 1.5s after doze_always_on=1 while screen off: wakefulness=$wakefulness")
                if (allowWakeSleepCycle && wakefulness.equals("Asleep", ignoreCase = true)) {
                    performWakeSleepCycle(pm)
                }
            } catch (t: Throwable) {
                AuraLog.w("Wakefulness probe failed", t)
            }
        }, 1500L)
    }

    private fun readWakefulnessString(pm: PowerManager): String = try {
        val method = PowerManager::class.java.getMethod("getWakefulness")
        val value = method.invoke(pm)
        when (value) {
            0 -> "Asleep"
            1 -> "Awake"
            2 -> "Dreaming"
            3 -> "Dozing"
            else -> value?.toString() ?: "unknown"
        }
    } catch (_: Throwable) {
        if (pm.isInteractive) "Awake" else "NotInteractive"
    }

    private fun performWakeSleepCycle(pm: PowerManager) {
        cancelWakeSleepCycle()
        try {
            val now = SystemClock.uptimeMillis()
            val wakeUp = PowerManager::class.java.getMethod(
                "wakeUp",
                Long::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            )
            wakeUp.invoke(pm, now, WAKE_REASON_APPLICATION, "AuraAOD:doze_cycle")
            AuraLog.i("Optional wake-then-sleep cycle: wakeUp dispatched")

            val sleepTask = Runnable {
                try {
                    val goToSleep = PowerManager::class.java.getMethod(
                        "goToSleep",
                        Long::class.javaPrimitiveType,
                        Int::class.javaPrimitiveType,
                        Int::class.javaPrimitiveType
                    )
                    goToSleep.invoke(pm, SystemClock.uptimeMillis(), GO_TO_SLEEP_REASON_APPLICATION, 0)
                    AuraLog.i("Optional wake-then-sleep cycle: goToSleep dispatched")
                } catch (t: Throwable) {
                    AuraLog.warnOnce("goToSleep", "PowerManager.goToSleep failed: ${t.message}")
                }
            }
            wakeSleepRunnable = sleepTask
            mainHandler.postDelayed(sleepTask, 350L)
        } catch (t: Throwable) {
            AuraLog.warnOnce("wakeUp", "PowerManager.wakeUp failed: ${t.message}")
        }
    }

    private fun cancelWakeSleepCycle() {
        wakeSleepRunnable?.let { mainHandler.removeCallbacks(it) }
        wakeSleepRunnable = null
    }
}
