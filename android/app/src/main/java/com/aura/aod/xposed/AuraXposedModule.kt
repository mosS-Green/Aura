package com.aura.aod.xposed

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.aura.aod.shared.AuraConfigContract as C
import com.aura.aod.shared.AuraLog
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.HotReloadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam

/**
 * Single modern LibXposed API 101/102 module entry point.
 * Scoped strictly to com.android.systemui — never hooks system_server.
 */
class AuraXposedModule : XposedModule() {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var currentConfig = SystemUiConfig()

    private var remotePrefs: SharedPreferences? = null
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var dozeSettingManager: DozeSettingManager? = null
    private var mediaController: MediaLifecycleController? = null
    private var dozeHookController: DozeHookController? = null
    private var appHookHandle: XposedInterface.HookHandle? = null

    @Volatile
    private var initialized = false

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        AuraLog.i(
            "AuraXposedModule loaded in ${param.processName} " +
                "(framework=$frameworkName v$frameworkVersion, api=$apiVersion)"
        )
        if (param.isSystemServer || param.processName != C.TARGET_SYSTEMUI_PACKAGE) {
            AuraLog.i("Ignoring non-SystemUI process: ${param.processName}")
            if (apiVersion >= XposedInterface.API_102) {
                try {
                    detach()
                } catch (_: Throwable) {
                }
            }
        }
    }

    override fun onPackageReady(param: PackageReadyParam) {
        if (!param.isFirstPackage) return
        if (param.packageName != C.TARGET_SYSTEMUI_PACKAGE) return
        if (param.applicationInfo.processName != C.TARGET_SYSTEMUI_PACKAGE) return

        try {
            loadRemotePreferences()
            hookApplicationCreate(param.classLoader)
            AuraLog.i("Prepared hooks for ${param.packageName} (masterEnabled=${currentConfig.masterEnabled})")
        } catch (t: Throwable) {
            AuraLog.e("Fatal error in onPackageReady (SystemUI unaffected)", t)
        }
    }

    override fun onHotReloading(param: HotReloadingParam): Boolean {
        AuraLog.i("Hot reload starting: tearing down old Aura AOD generation")
        teardown(restoreSetting = false)
        return true
    }

    override fun onHotReloaded(param: HotReloadedParam) {
        AuraLog.i("Hot reloaded into ${param.processName}; cleaning old hooks and re-attaching")
        for (handle in param.oldHookHandles) {
            try {
                handle.unhook()
            } catch (_: Throwable) {
            }
        }
        AuraLog.clearOnceCache()
        try {
            loadRemotePreferences()
            val app = resolveCurrentApplication()
            if (app != null) {
                initializeControllers(app, app.classLoader)
            } else {
                AuraLog.warnOnce("hot_reload_no_app", "Could not resolve Application after hot reload; restart SystemUI if hooks do not fire")
            }
        } catch (t: Throwable) {
            AuraLog.e("Failed re-initializing after hot reload", t)
        }
    }

    private fun loadRemotePreferences() {
        val prefs = try {
            getRemotePreferences(C.PREFS_GROUP)
        } catch (t: Throwable) {
            AuraLog.warnOnce("remote_prefs", "Remote preferences unavailable: ${t.message}")
            return
        }
        remotePrefs = prefs
        currentConfig = SystemUiConfig.from(prefs)

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            try {
                currentConfig = SystemUiConfig.from(sp)
                AuraLog.d("Remote config changed ($key) -> master=${currentConfig.masterEnabled}, phase2=${currentConfig.phase2CustomAod}")
                mainHandler.post {
                    mediaController?.onConfigChanged()
                    dozeHookController?.onMediaOrConfigUpdated()
                }
            } catch (t: Throwable) {
                AuraLog.w("Error handling remote preference change", t)
            }
        }
        prefListener = listener
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    private fun hookApplicationCreate(classLoader: ClassLoader) {
        val onCreate = Application::class.java.getDeclaredMethod("onCreate")
        val builder = hook(onCreate)
            .setPriority(XposedInterface.PRIORITY_LOWEST)
            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
        if (apiVersion >= XposedInterface.API_102) {
            builder.setId("systemui_app_on_create")
        }
        appHookHandle = builder.intercept { chain ->
            val result = chain.proceed()
            try {
                val app = chain.thisObject as? Application
                if (app != null && app.packageName == C.TARGET_SYSTEMUI_PACKAGE) {
                    initializeControllers(app, classLoader)
                }
            } catch (t: Throwable) {
                AuraLog.e("Error initializing Aura controllers in Application.onCreate", t)
            }
            result
        }
    }

    private fun initializeControllers(context: Context, classLoader: ClassLoader) {
        if (initialized) return
        initialized = true

        val dozeMgr = DozeSettingManager(context, mainHandler)
        dozeSettingManager = dozeMgr

        AuraLog.i(
            "SystemUI initialized | config_dozeAlwaysOnDisplayAvailable=${dozeMgr.isAodAvailableByConfig()} " +
                "| current doze_always_on=${dozeMgr.readDozeAlwaysOn()}"
        )

        if (!currentConfig.masterEnabled) {
            dozeMgr.restoreAnyOrphanedBackup("module_disabled_on_boot")
        }

        val phase2 = DozeHookController(
            module = this,
            context = context,
            mainHandler = mainHandler,
            configProvider = { currentConfig },
            mediaProvider = { mediaController?.getCurrentSnapshot() },
            isMusicActiveProvider = { mediaController?.isMusicActive() == true },
            onPrevTrack = { mediaController?.skipToPrevious() },
            onTogglePlayPause = { mediaController?.togglePlayPause() },
            onNextTrack = { mediaController?.skipToNext() }
        )
        dozeHookController = phase2
        phase2.installHooks(classLoader)

        val phase1 = MediaLifecycleController(
            context = context,
            mainHandler = mainHandler,
            dozeSettingManager = dozeMgr,
            configProvider = { currentConfig },
            onStateChanged = { _, _ -> phase2.onMediaOrConfigUpdated() }
        )
        mediaController = phase1
        phase1.start()
    }

    private fun teardown(restoreSetting: Boolean) {
        mediaController?.stop(restoreSetting = restoreSetting, reason = "module_teardown")
        mediaController = null

        dozeHookController?.shutdown()
        dozeHookController = null

        dozeSettingManager = null

        prefListener?.let { listener ->
            try {
                remotePrefs?.unregisterOnSharedPreferenceChangeListener(listener)
            } catch (_: Throwable) {
            }
        }
        prefListener = null
        remotePrefs = null

        appHookHandle?.let {
            try {
                it.unhook()
            } catch (_: Throwable) {
            }
        }
        appHookHandle = null
        initialized = false
    }

    private fun resolveCurrentApplication(): Application? = try {
        val activityThread = Class.forName("android.app.ActivityThread")
        val method = activityThread.getMethod("currentApplication")
        method.invoke(null) as? Application
    } catch (_: Throwable) {
        null
    }
}
