package com.aura.aod.data

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import com.aura.aod.shared.AuraConfigContract as C
import io.github.libxposed.service.HotReloadResult
import io.github.libxposed.service.XposedService

data class DeviceDiagnostics(
    val deviceModel: String,
    val androidVersion: String,
    val apiLevel: Int,
    val aodConfigAvailable: Boolean,
    val currentDozeAlwaysOn: Int,
    val lockscreenAllowPrivate: Boolean
)

object SystemDiagnostics {
    fun collect(context: Context): DeviceDiagnostics {
        val aodAvailable = try {
            val resId = context.resources.getIdentifier(
                "config_dozeAlwaysOnDisplayAvailable",
                "bool",
                "android"
            )
            if (resId != 0) context.resources.getBoolean(resId) else false
        } catch (_: Throwable) {
            false
        }

        val currentDoze = try {
            Settings.Secure.getInt(context.contentResolver, "doze_always_on", 0)
        } catch (_: Throwable) {
            -1
        }

        val allowPrivate = try {
            Settings.Secure.getInt(
                context.contentResolver,
                "lock_screen_allow_private_notifications",
                1
            ) == 1
        } catch (_: Throwable) {
            false
        }

        return DeviceDiagnostics(
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = Build.VERSION.RELEASE ?: "?",
            apiLevel = Build.VERSION.SDK_INT,
            aodConfigAvailable = aodAvailable,
            currentDozeAlwaysOn = currentDoze,
            lockscreenAllowPrivate = allowPrivate
        )
    }

    fun requestSystemUiScope(onResult: (ok: Boolean, message: String) -> Unit) {
        val svc = AuraApp.xposedService ?: run {
            onResult(false, "Vector/Xposed service not connected")
            return
        }
        try {
            svc.requestScope(
                listOf(C.TARGET_SYSTEMUI_PACKAGE),
                object : XposedService.OnScopeEventListener {
                    override fun onScopeRequestApproved(approved: List<String>) {
                        AuraApp.refreshVectorStatus()
                        onResult(true, "Scope approved: ${approved.joinToString()}")
                    }

                    override fun onScopeRequestFailed(message: String) {
                        onResult(false, "Scope request failed: $message")
                    }
                }
            )
        } catch (t: Throwable) {
            onResult(false, t.message ?: "Scope request error")
        }
    }

    fun triggerHotReload(onResult: (String) -> Unit) {
        val svc = AuraApp.xposedService ?: run {
            onResult("Vector/Xposed service not connected")
            return
        }
        if (svc.apiVersion < XposedService.API_102) {
            onResult("Hot reload requires API 102+ (restart SystemUI instead)")
            return
        }
        try {
            val targets = svc.runningTargets.filter { it.processName == C.TARGET_SYSTEMUI_PACKAGE }
            if (targets.isEmpty()) {
                onResult("SystemUI target not reported as running; try restarting SystemUI")
                return
            }
            val data = Bundle().apply { putString("source", "AuraAOD_UI") }
            for (target in targets) {
                svc.hotReloadModule(target, data) { proc, res ->
                    val statusMsg = when (res.status) {
                        HotReloadResult.Status.SUCCEEDED -> "Hot reloaded ${proc.processName}"
                        HotReloadResult.Status.FAILED -> "Hot reload failed: ${res.message}"
                        HotReloadResult.Status.UNSUPPORTED -> "Hot reload unsupported on ${proc.processName}"
                        HotReloadResult.Status.IN_PROGRESS -> "Hot reload already in progress"
                        HotReloadResult.Status.PROCESS_DIED -> "${proc.processName} died during reload"
                    }
                    onResult(statusMsg)
                }
            }
        } catch (t: Throwable) {
            onResult("Hot reload error: ${t.message}")
        }
    }

    const val CMD_RELOAD_SYSTEMUI = "su -c 'killall com.android.systemui'"
    const val CMD_LOGCAT = "adb logcat -s AuraAOD"
    const val CMD_VERIFY_POWER = "adb shell dumpsys power | grep -E 'mWakefulness|Display Power'"
    const val CMD_FALLBACK_AOD_ON = "su -c 'settings put secure doze_always_on 1'"
    const val CMD_FALLBACK_AOD_OFF = "su -c 'settings put secure doze_always_on 0'"
}
