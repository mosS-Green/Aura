package com.aura.aod.xposed

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import com.aura.aod.shared.AuraLog
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import kotlin.math.cos
import kotlin.math.sin

/**
 * Phase 2 AOD view replacement controller.
 *
 * Mounts directly onto NotificationShadeWindowView (full window bounds, avoiding
 * KeyguardRootView clipping that previously cut off top title and bottom controls).
 *
 * Supports:
 * - Dynamic mode: native AuraAodView with animated album-tinted aura, moving synced
 *   lyrics, live progress bar, and minimal playback buttons.
 * - Static mode: minute-tick ImageView fetched from AuraContentProvider.
 */
class DozeHookController(
    private val module: XposedModule,
    private val context: Context,
    private val mainHandler: Handler,
    private val configProvider: () -> SystemUiConfig,
    private val mediaProvider: () -> ActiveMediaSnapshot?,
    private val isMusicActiveProvider: () -> Boolean,
    private val onPrevTrack: () -> Unit,
    private val onTogglePlayPause: () -> Unit,
    private val onNextTrack: () -> Unit
) {
    companion object {
        private const val AURA_VIEW_TAG = "AuraAodOverlayView"

        private val STATE_CONTROLLER_CANDIDATES = listOf(
            "com.android.systemui.statusbar.StatusBarStateControllerImpl"
        )

        // Always prefer NotificationShadeWindowView so we span the full physical screen.
        private val ROOT_VIEW_CANDIDATES = listOf(
            "com.android.systemui.shade.NotificationShadeWindowView",
            "com.android.systemui.statusbar.phone.NotificationShadeWindowView",
            "com.android.systemui.keyguard.ui.view.KeyguardRootView"
        )

        private val BURN_IN_HELPER_CANDIDATES = listOf(
            "com.android.systemui.doze.util.BurnInHelperKt",
            "com.android.systemui.doze.util.BurnInHelper"
        )

        // Elements to hide while Aura custom AOD is active.
        // Deliberately excludes bouncer, PIN/pattern, and UDFPS views.
        private val HIDDEN_VIEW_NAMES = listOf(
            "keyguard_clock_container",
            "lockscreen_clock_view",
            "lockscreen_clock_view_large",
            "keyguard_status_view",
            "keyguard_slice_view",
            "date_smartspace_view",
            "bc_smartspace_view",
            "aod_notification_icon_container",
            "notification_icon_container",
            "nssl_placeholder"
        )
    }

    private val bitmapClient = AodBitmapClient(context)
    private val keyguardManager: KeyguardManager? = context.getSystemService(KeyguardManager::class.java)
    private val hiddenViewSnapshots = LinkedHashMap<Int, SavedViewState>()
    private val hookHandles = ArrayList<XposedInterface.HookHandle>()

    private var rootViewRef: WeakReference<ViewGroup>? = null
    private var auraContainerRef: WeakReference<FrameLayout>? = null
    private var dynamicViewRef: WeakReference<AuraAodView>? = null
    private var staticImageRef: WeakReference<ImageView>? = null
    private var currentBitmap: Bitmap? = null

    private var isDozing = false
    private var dozeAmount = 0f
    private var isShowingAura = false
    private var timeTickRegistered = false
    private var hooksInstalled = false
    private var minuteCounter = 0
    private var lastLyricsTrackKey: String? = null
    private var cachedPaletteColors = SimplePaletteExtractor.extractThreeColors(null)
    private var lastPaletteTrackKey: String? = null

    private var burnInMethod: Method? = null

    private data class SavedViewState(
        val viewRef: WeakReference<View>,
        val visibility: Int,
        val alpha: Float
    )

    private val timeTickReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_TIME_TICK) return
            try {
                if (isDozing && shouldDisplayCustomAod()) {
                    minuteCounter++
                    refreshAuraContent("minute_tick")
                }
            } catch (t: Throwable) {
                AuraLog.w("Error in TIME_TICK handler", t)
            }
        }
    }

    fun installHooks(classLoader: ClassLoader) {
        if (hooksInstalled) return
        hooksInstalled = true
        resolveBurnInHelper(classLoader)
        hookStatusBarStateController(classLoader)
        hookRootViewAttachment(classLoader)
        registerTimeTick()
    }

    fun onMediaOrConfigUpdated() {
        mainHandler.post {
            try {
                val active = shouldDisplayCustomAod()
                dynamicViewRef?.get()?.applyConfig(configProvider())
                if (active && isDozing) {
                    applyAuraVisibility(true, dozeAmount.coerceAtLeast(0.01f))
                    refreshAuraContent("media_or_config")
                } else {
                    applyAuraVisibility(false, dozeAmount)
                }
            } catch (t: Throwable) {
                AuraLog.w("Error updating Phase 2 AOD state", t)
            }
        }
    }

    fun shutdown() {
        mainHandler.post {
            try {
                restoreHiddenViews()
                detachAuraView()
                staticImageRef?.get()?.setImageBitmap(null)
                currentBitmap = null
            } catch (_: Throwable) {
            }
        }
        unregisterTimeTick()
        bitmapClient.shutdown()
        for (handle in hookHandles) {
            try {
                handle.unhook()
            } catch (_: Throwable) {
            }
        }
        hookHandles.clear()
        hooksInstalled = false
    }

    private fun shouldDisplayCustomAod(): Boolean {
        val cfg = configProvider()
        return cfg.masterEnabled && cfg.phase2CustomAod && isMusicActiveProvider() && mediaProvider() != null
    }

    private fun isContentRedacted(cfg: SystemUiConfig): Boolean {
        if (!cfg.hideOnSensitive) return false
        val isSecure = try {
            keyguardManager?.isDeviceLocked == true && keyguardManager?.isKeyguardSecure == true
        } catch (_: Throwable) {
            false
        }
        if (!isSecure) return false
        val allowPrivate = try {
            Settings.Secure.getInt(
                context.contentResolver,
                "lock_screen_allow_private_notifications",
                1
            ) == 1
        } catch (_: Throwable) {
            false
        }
        return !allowPrivate
    }

    private fun resolveBurnInHelper(classLoader: ClassLoader) {
        for (name in BURN_IN_HELPER_CANDIDATES) {
            try {
                val clazz = Class.forName(name, false, classLoader)
                burnInMethod = clazz.getDeclaredMethod(
                    "getBurnInOffset",
                    Int::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType
                ).apply { isAccessible = true }
                AuraLog.i("Resolved SystemUI burn-in helper: $name#getBurnInOffset")
                return
            } catch (_: Throwable) {
            }
        }
        AuraLog.warnOnce("burn_in_helper", "BurnInHelper not found; using built-in low-power sinusoidal pixel shift")
    }

    private fun hookStatusBarStateController(classLoader: ClassLoader) {
        var found = false
        for (className in STATE_CONTROLLER_CANDIDATES) {
            val clazz = try {
                Class.forName(className, false, classLoader)
            } catch (_: Throwable) {
                continue
            }
            found = true

            val listenerInterface = try {
                Class.forName(
                    "com.android.systemui.plugins.statusbar.StatusBarStateController\$StateListener",
                    false,
                    classLoader
                )
            } catch (_: Throwable) {
                null
            }

            if (listenerInterface != null) {
                val hookedAdd = tryHookMethod(clazz, "addCallback", arrayOf(listenerInterface), "sbs_add_cb") { chain ->
                    val controller = chain.thisObject
                    val result = chain.proceed()
                    if (controller != null) {
                        attachStateListenerOnce(controller, listenerInterface)
                    }
                    result
                }
                if (hookedAdd) {
                    AuraLog.i("Hooked $className#addCallback for dynamic doze listener")
                }
            }

            tryHookMethod(clazz, "setIsDozing", arrayOf(Boolean::class.javaPrimitiveType!!), "sbs_set_dozing") { chain ->
                val result = chain.proceed()
                val dozing = (chain.getArg(0) as? Boolean) ?: false
                handleDozingChanged(dozing)
                result
            }

            tryHookMethod(
                clazz,
                "setDozeAmount",
                arrayOf(Float::class.javaPrimitiveType!!, Boolean::class.javaPrimitiveType!!),
                "sbs_set_doze_amt"
            ) { chain ->
                val result = chain.proceed()
                val amount = (chain.getArg(0) as? Float) ?: 0f
                handleDozeAmountChanged(amount)
                result
            }

            break
        }
        if (!found) {
            AuraLog.warnOnce(
                "sbs_missing",
                "StatusBarStateControllerImpl not found; Phase 2 custom AOD disabled (falling back to stock AOD)."
            )
        }
    }

    @Volatile
    private var proxyAttached = false

    private fun attachStateListenerOnce(controller: Any, listenerInterface: Class<*>) {
        if (proxyAttached) return
        proxyAttached = true
        try {
            val proxy = Proxy.newProxyInstance(
                listenerInterface.classLoader,
                arrayOf(listenerInterface)
            ) { _, method, args ->
                try {
                    when (method.name) {
                        "onDozingChanged" -> {
                            val dozing = (args?.getOrNull(0) as? Boolean) ?: false
                            handleDozingChanged(dozing)
                        }
                        "onDozeAmountChanged" -> {
                            val linear = (args?.getOrNull(0) as? Float) ?: 0f
                            handleDozeAmountChanged(linear)
                        }
                    }
                } catch (t: Throwable) {
                    AuraLog.w("StateListener proxy error", t)
                }
                when (method.returnType) {
                    Boolean::class.javaPrimitiveType -> false
                    Int::class.javaPrimitiveType -> 0
                    Float::class.javaPrimitiveType -> 0f
                    else -> null
                }
            }
            val addCallback = controller.javaClass.getMethod("addCallback", listenerInterface)
            addCallback.invoke(controller, proxy)
            AuraLog.i("Attached StatusBarStateController.StateListener proxy")
        } catch (t: Throwable) {
            proxyAttached = false
            AuraLog.warnOnce("sbs_proxy", "Failed to attach StateListener proxy: ${t.message}")
        }
    }

    private fun hookRootViewAttachment(classLoader: ClassLoader) {
        var anyFound = false
        for (className in ROOT_VIEW_CANDIDATES) {
            val clazz = try {
                Class.forName(className, false, classLoader)
            } catch (_: Throwable) {
                continue
            }
            anyFound = true
            val hooked = tryHookMethod(clazz, "onAttachedToWindow", emptyArray(), "root_attach_${clazz.simpleName}") { chain ->
                val result = chain.proceed()
                val view = chain.thisObject as? ViewGroup
                if (view != null) {
                    registerRootView(view, className)
                }
                result
            }
            if (hooked) {
                AuraLog.i("Hooked $className#onAttachedToWindow for Aura AOD container host")
                break
            }
        }
        if (!anyFound) {
            AuraLog.warnOnce(
                "root_view_missing",
                "No candidate SystemUI root view found (checked $ROOT_VIEW_CANDIDATES). Falling back to stock AOD."
            )
        }
    }

    private fun registerRootView(view: ViewGroup, sourceClass: String) {
        mainHandler.post {
            try {
                rootViewRef = WeakReference(view)
                AuraLog.d("Captured SystemUI root view: $sourceClass (${view.width}x${view.height})")
                ensureAuraContainerAttached(view)
            } catch (t: Throwable) {
                AuraLog.w("Failed registering root view", t)
            }
        }
    }

    private fun ensureAuraContainerAttached(root: ViewGroup): FrameLayout? {
        val existing = root.findViewWithTag<FrameLayout>(AURA_VIEW_TAG)
        if (existing != null) {
            auraContainerRef = WeakReference(existing)
            dynamicViewRef = WeakReference(existing.getChildAt(0) as? AuraAodView)
            staticImageRef = WeakReference(existing.getChildAt(1) as? ImageView)
            return existing
        }

        val dynamicView = AuraAodView(
            context = root.context,
            onPrev = onPrevTrack,
            onPlayPause = onTogglePlayPause,
            onNext = onNextTrack
        ).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            applyConfig(configProvider())
        }

        val imageView = ImageView(root.context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
        }

        val container = FrameLayout(root.context).apply {
            tag = AURA_VIEW_TAG
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.FILL
            )
            setBackgroundColor(Color.BLACK)
            clipChildren = false
            clipToPadding = false
            visibility = View.GONE
            alpha = 0f
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            addView(dynamicView)
            addView(imageView)
        }

        root.addView(container)
        auraContainerRef = WeakReference(container)
        dynamicViewRef = WeakReference(dynamicView)
        staticImageRef = WeakReference(imageView)
        return container
    }

    private fun handleDozingChanged(dozing: Boolean) {
        if (isDozing == dozing) return
        isDozing = dozing
        AuraLog.d("onDozingChanged -> $dozing (musicActive=${isMusicActiveProvider()})")

        mainHandler.post {
            try {
                if (dozing && shouldDisplayCustomAod()) {
                    applyAuraVisibility(true, dozeAmount.coerceAtLeast(0.01f))
                    refreshAuraContent("doze_enter")
                } else {
                    applyAuraVisibility(false, 0f)
                }
            } catch (t: Throwable) {
                AuraLog.w("handleDozingChanged error", t)
            }
        }
    }

    private fun handleDozeAmountChanged(amount: Float) {
        dozeAmount = amount.coerceIn(0f, 1f)
        mainHandler.post {
            try {
                if (isShowingAura && shouldDisplayCustomAod()) {
                    auraContainerRef?.get()?.alpha = dozeAmount
                    if (dozeAmount <= 0.01f && !isDozing) {
                        applyAuraVisibility(false, 0f)
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun applyAuraVisibility(show: Boolean, targetAlpha: Float) {
        val root = rootViewRef?.get() ?: return
        val container = ensureAuraContainerAttached(root) ?: return
        val cfg = configProvider()
        val dynamicView = dynamicViewRef?.get()
        val staticView = staticImageRef?.get()

        if (show) {
            if (!isShowingAura) {
                hideStockAodElements(root)
                isShowingAura = true
            }
            if (cfg.dynamicAodMode) {
                dynamicView?.visibility = View.VISIBLE
                staticView?.visibility = View.GONE
            } else {
                dynamicView?.visibility = View.GONE
                staticView?.visibility = View.VISIBLE
            }
            container.visibility = View.VISIBLE
            container.alpha = targetAlpha.coerceIn(0f, 1f)
            container.requestApplyInsets()
            container.bringToFront()
        } else {
            if (isShowingAura) {
                restoreHiddenViews()
                isShowingAura = false
            }
            dynamicView?.visibility = View.GONE
            container.visibility = View.GONE
            container.alpha = 0f
        }
    }

    private fun hideStockAodElements(root: ViewGroup) {
        hiddenViewSnapshots.clear()
        val res = root.resources
        val pkg = root.context.packageName

        for (idName in HIDDEN_VIEW_NAMES) {
            val id = res.getIdentifier(idName, "id", pkg)
            if (id == 0) continue
            val view = root.findViewById<View>(id) ?: continue
            if (view.tag == AURA_VIEW_TAG) continue
            hiddenViewSnapshots[id] = SavedViewState(
                viewRef = WeakReference(view),
                visibility = view.visibility,
                alpha = view.alpha
            )
            view.alpha = 0f
            view.visibility = View.INVISIBLE
        }
        AuraLog.d("Hidden ${hiddenViewSnapshots.size} stock AOD element(s)")
    }

    private fun restoreHiddenViews() {
        for ((_, state) in hiddenViewSnapshots) {
            val view = state.viewRef.get() ?: continue
            try {
                view.visibility = state.visibility
                view.alpha = state.alpha
            } catch (_: Throwable) {
            }
        }
        hiddenViewSnapshots.clear()
    }

    private fun refreshAuraContent(reason: String) {
        val snapshot = mediaProvider() ?: return
        val cfg = configProvider()
        val (shiftX, shiftY) = computeBurnInOffset(cfg.burnInMaxX, cfg.burnInMaxY)

        if (cfg.dynamicAodMode) {
            refreshDynamicView(snapshot, cfg, shiftX, shiftY, reason)
        } else {
            refreshStaticBitmap(snapshot, shiftX, shiftY, reason)
        }
    }

    private fun refreshDynamicView(
        snapshot: ActiveMediaSnapshot,
        cfg: SystemUiConfig,
        shiftX: Int,
        shiftY: Int,
        reason: String
    ) {
        val dynamicView = dynamicViewRef?.get() ?: return
        val trackKey = "${snapshot.packageName}|${snapshot.artist}|${snapshot.title}"
        val redacted = isContentRedacted(cfg)

        if (trackKey != lastPaletteTrackKey || snapshot.albumArtThumb != null) {
            if (trackKey != lastPaletteTrackKey) {
                lastPaletteTrackKey = trackKey
                cachedPaletteColors = SimplePaletteExtractor.extractThreeColors(snapshot.albumArtThumb)
            } else if (snapshot.albumArtThumb != null) {
                cachedPaletteColors = SimplePaletteExtractor.extractThreeColors(snapshot.albumArtThumb)
            }
        }

        dynamicView.applyConfig(cfg)
        dynamicView.updateMedia(snapshot, redacted, cachedPaletteColors)
        dynamicView.applyBurnInShift(shiftX, shiftY)

        if (reason == "minute_tick") {
            dynamicView.refreshStaticTick()
        }

        // Fetch synced lyrics once per track change via UID-verified provider
        if (!redacted && cfg.showLyrics && !cfg.minimalMode && trackKey != lastLyricsTrackKey) {
            lastLyricsTrackKey = trackKey
            dynamicView.updateLyrics(LongArray(0), emptyArray())
            bitmapClient.fetchLyricsAsync(snapshot.artist, snapshot.title) { times, texts ->
                mainHandler.post {
                    if (lastLyricsTrackKey == trackKey) {
                        dynamicViewRef?.get()?.updateLyrics(times, texts)
                    }
                }
            }
        }
    }

    private fun refreshStaticBitmap(
        snapshot: ActiveMediaSnapshot,
        shiftX: Int,
        shiftY: Int,
        reason: String
    ) {
        val dm = context.resources.displayMetrics
        val width = dm.widthPixels.coerceAtMost(1080)
        val height = dm.heightPixels.coerceAtMost(2400)

        AuraLog.d("Requesting static Aura AOD bitmap ($reason, ${width}x$height, shift=$shiftX,$shiftY)")
        bitmapClient.requestRenderAsync(snapshot, width, height, shiftX, shiftY) { bitmap ->
            if (bitmap == null) return@requestRenderAsync
            mainHandler.post {
                try {
                    val imageView = staticImageRef?.get()
                    if (imageView == null || !isDozing || !shouldDisplayCustomAod()) {
                        return@post
                    }
                    val old = currentBitmap
                    currentBitmap = bitmap
                    imageView.setImageBitmap(bitmap)
                    if (old != null && old !== bitmap && !old.isRecycled) {
                        mainHandler.postDelayed({
                            try {
                                if (!old.isRecycled) old.recycle()
                            } catch (_: Throwable) {
                            }
                        }, 500L)
                    }
                } catch (t: Throwable) {
                    AuraLog.w("Failed applying rendered bitmap", t)
                }
            }
        }
    }

    private fun computeBurnInOffset(maxX: Int, maxY: Int): Pair<Int, Int> {
        val method = burnInMethod
        if (method != null) {
            try {
                val x = (method.invoke(null, (maxX * 2).coerceAtLeast(2), true) as? Int) ?: 0
                val y = (method.invoke(null, (maxY * 2).coerceAtLeast(2), false) as? Int) ?: 0
                return x.coerceIn(-maxX, maxX) to y.coerceIn(-maxY, maxY)
            } catch (_: Throwable) {
            }
        }
        val t = minuteCounter * 0.37
        val x = (sin(t) * maxX).toInt()
        val y = (cos(t * 0.73) * maxY).toInt()
        return x to y
    }

    private fun tryHookMethod(
        clazz: Class<*>,
        methodName: String,
        params: Array<Class<*>>,
        hookId: String,
        handler: (XposedInterface.Chain) -> Any?
    ): Boolean = try {
        val method = clazz.getDeclaredMethod(methodName, *params).apply { isAccessible = true }
        val builder = module.hook(method)
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
        if (module.apiVersion >= XposedInterface.API_102) {
            builder.setId(hookId)
        }
        val handle = builder.intercept { chain ->
            try {
                handler(chain)
            } catch (t: Throwable) {
                AuraLog.warnOnce("hook_err_$hookId", "Hook $hookId caught error: ${t.message}")
                chain.proceed()
            }
        }
        hookHandles.add(handle)
        true
    } catch (_: NoSuchMethodException) {
        AuraLog.warnOnce("missing_$hookId", "Method not found: ${clazz.name}#$methodName")
        false
    } catch (t: Throwable) {
        AuraLog.warnOnce("hook_fail_$hookId", "Failed hooking ${clazz.name}#$methodName: ${t.message}")
        false
    }

    private fun detachAuraView() {
        val container = auraContainerRef?.get() ?: return
        val parent = container.parent as? ViewGroup
        parent?.removeView(container)
        auraContainerRef = null
        dynamicViewRef = null
        staticImageRef = null
    }

    private fun registerTimeTick() {
        if (timeTickRegistered) return
        try {
            val filter = IntentFilter(Intent.ACTION_TIME_TICK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(timeTickReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(timeTickReceiver, filter)
            }
            timeTickRegistered = true
        } catch (t: Throwable) {
            AuraLog.w("Failed registering TIME_TICK receiver", t)
        }
    }

    private fun unregisterTimeTick() {
        if (!timeTickRegistered) return
        try {
            context.unregisterReceiver(timeTickReceiver)
        } catch (_: Throwable) {
        }
        timeTickRegistered = false
    }
}
