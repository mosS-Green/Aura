package com.aura.aod.xposed

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight, dynamic native AOD view rendered directly inside com.android.systemui.
 * Pure Android SDK (no Compose / AndroidX dependencies).
 *
 * Features:
 * - Full-screen safe-inset layout so top title & bottom controls never clip
 * - Toggleable animated 3-blob ambient aura adopting album-art colors with smooth crossfade
 * - Moving synced lyrics with configurable font size, stroke thickness, and narrower column width
 * - Live ticking progress bar with elapsed / total timestamps
 * - Minimal playback control buttons (prev / play-pause / next) with touch passthrough elsewhere
 * - Automatically pauses animations when paused, hidden, or in Battery Saver
 */
class AuraAodView(
    context: Context,
    private val onPrev: () -> Unit,
    private val onPlayPause: () -> Unit,
    private val onNext: () -> Unit
) : FrameLayout(context) {

    private val handler = Handler(Looper.getMainLooper())
    private val powerManager: PowerManager? = context.getSystemService(PowerManager::class.java)
    private val decelerate = DecelerateInterpolator()

    private val auraBg = AuraAnimatedBackgroundView(context)
    private val contentLayout = LinearLayout(context)

    // Header
    private val headerLayout = LinearLayout(context)
    private val clockView = TextView(context)
    private val dateView = TextView(context)
    private val titleView = TextView(context)
    private val artistView = TextView(context)

    // Lyrics
    private val lyricsContainer = LinearLayout(context)
    private val prevLyricView = TextView(context)
    private val activeLyricView = StrokeTextView(context)
    private val nextLyricView = TextView(context)
    private val redactedView = TextView(context)

    // Bottom progress & controls
    private val bottomLayout = LinearLayout(context)
    private val timeRow = LinearLayout(context)
    private val elapsedView = TextView(context)
    private val totalView = TextView(context)
    private val progressBar = ThinProgressView(context)
    private val controlsRow = LinearLayout(context)
    private val prevButton = MinimalIconButton(context, MinimalIconButton.IconType.PREV)
    private val playPauseButton = MinimalIconButton(context, MinimalIconButton.IconType.PLAY)
    private val nextButton = MinimalIconButton(context, MinimalIconButton.IconType.NEXT)

    private var config = SystemUiConfig()
    private var snapshot: ActiveMediaSnapshot? = null
    private var lyricTimes = LongArray(0)
    private var lyricTexts: Array<String> = emptyArray()
    private var activeLyricIndex = -2
    private var redacted = false

    private var insetTopPx = 0
    private var insetBottomPx = 0
    private var insetLeftPx = 0
    private var insetRightPx = 0

    private var isLoopRunning = false
    private var animPhaseSec = 0f
    private var lastFrameUptimeMs = 0L

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!shouldAnimate()) {
                isLoopRunning = false
                return
            }
            val now = SystemClock.uptimeMillis()
            val dtSec = ((now - lastFrameUptimeMs).coerceIn(1L, 120L)) / 1000f
            lastFrameUptimeMs = now
            animPhaseSec += dtSec

            // Advance animated background aura
            if (shouldShowAura()) {
                auraBg.tick(animPhaseSec, dtSec)
            }

            // Advance progress bar and synced lyrics smoothly
            val snap = snapshot
            if (snap != null && !redacted) {
                val posMs = snap.estimatedPositionMs()
                updateProgressUi(posMs, snap.durationMs)
                if (config.showLyrics && !config.minimalMode && lyricTimes.isNotEmpty()) {
                    updateLyricUi(posMs, animate = true)
                }
            }

            handler.postDelayed(this, 33L) // ~30 fps smooth drift without pegging 120Hz
        }
    }

    init {
        setBackgroundColor(Color.BLACK)
        clipChildren = false
        clipToPadding = false
        isClickable = false
        isFocusable = false

        // 1. Background dynamic aura layer
        addView(
            auraBg,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        // 2. Full-screen content column
        contentLayout.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        addView(
            contentLayout,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        buildHeader()
        buildLyrics()
        buildBottom()

        applySystemInsetsFallback()
        setOnApplyWindowInsetsListener { _, insets ->
            extractAndApplyInsets(insets)
            insets
        }

        applyConfig(config)
    }

    private fun buildHeader() {
        headerLayout.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        clockView.apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = 0.04f
            includeFontPadding = false
        }

        dateView.apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            letterSpacing = 0.22f
            setPadding(0, dp(4), 0, dp(10))
        }

        titleView.apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textSize = 22f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(24), dp(8), dp(24), dp(4))
        }

        artistView.apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textSize = 12f
            letterSpacing = 0.22f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(28), 0, dp(28), 0)
        }

        headerLayout.addView(clockView)
        headerLayout.addView(dateView)
        headerLayout.addView(titleView)
        headerLayout.addView(artistView)
        contentLayout.addView(
            headerLayout,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private fun buildLyrics() {
        lyricsContainer.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
        }

        val secondaryLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        prevLyricView.apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(dp(2).toFloat(), 1.1f)
            setPadding(0, 0, 0, dp(14))
        }

        activeLyricView.apply {
            gravity = Gravity.CENTER
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(dp(3).toFloat(), 1.15f)
        }

        nextLyricView.apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(dp(2).toFloat(), 1.1f)
            setPadding(0, dp(14), 0, 0)
        }

        redactedView.apply {
            gravity = Gravity.CENTER
            text = "NOW PLAYING"
            textSize = 13f
            letterSpacing = 0.28f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            visibility = View.GONE
        }

        lyricsContainer.addView(prevLyricView, secondaryLp)
        lyricsContainer.addView(
            activeLyricView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        lyricsContainer.addView(nextLyricView, secondaryLp)
        lyricsContainer.addView(redactedView)

        val centerLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
        contentLayout.addView(lyricsContainer, centerLp)
    }

    private fun buildBottom() {
        bottomLayout.apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(32), dp(8), dp(32), dp(8))
        }

        timeRow.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        elapsedView.apply {
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.06f
        }
        totalView.apply {
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.06f
            gravity = Gravity.END
        }
        timeRow.addView(elapsedView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        timeRow.addView(totalView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        bottomLayout.addView(
            timeRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        bottomLayout.addView(
            progressBar,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10))
        )

        controlsRow.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        }

        val sideSize = dp(52)
        val mainSize = dp(64)
        prevButton.setOnClickListener { onPrev() }
        playPauseButton.setOnClickListener { onPlayPause() }
        nextButton.setOnClickListener { onNext() }

        controlsRow.addView(prevButton, LinearLayout.LayoutParams(sideSize, sideSize))
        controlsRow.addView(
            playPauseButton,
            LinearLayout.LayoutParams(mainSize, mainSize).apply {
                marginStart = dp(28)
                marginEnd = dp(28)
            }
        )
        controlsRow.addView(nextButton, LinearLayout.LayoutParams(sideSize, sideSize))

        bottomLayout.addView(
            controlsRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        contentLayout.addView(
            bottomLayout,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
    }

    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = false

    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestApplyInsets()
        applySystemInsetsFallback()
        updateContentPadding()
        syncLoopState()
    }

    override fun onDetachedFromWindow() {
        stopLoop()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) {
            updateLyricsColumnWidth(w)
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        syncLoopState()
    }

    fun applyConfig(newConfig: SystemUiConfig) {
        config = newConfig
        val brightness = (config.aodBrightnessPercent / 100f).coerceIn(0.20f, 1.0f)

        // Background aura toggle + parameters
        val showAura = shouldShowAura()
        auraBg.visibility = if (showAura) View.VISIBLE else View.GONE
        auraBg.updateVisualConfig(
            intensity = (config.auraIntensityPercent / 100f) * brightness,
            grainStrength = config.grainPercent / 100f
        )

        // Clock & date
        clockView.visibility = if (config.showClock) View.VISIBLE else View.GONE
        clockView.textSize = 48f
        clockView.setTextColor(whiteAlpha(0.92f * brightness))
        dateView.visibility = if (config.showClock && config.showDate) View.VISIBLE else View.GONE
        dateView.setTextColor(whiteAlpha(0.55f * brightness))

        // Track metadata
        titleView.setTextColor(whiteAlpha(0.95f * brightness))
        artistView.setTextColor(whiteAlpha(0.60f * brightness))

        // Lyrics typography: larger, heavier stroke, slightly narrower column
        val activeSize = config.lyricTextSizeSp.toFloat().coerceIn(16f, 36f)
        val secondarySize = (activeSize * 0.68f).coerceAtLeast(13f)
        activeLyricView.setTextSize(TypedValue.COMPLEX_UNIT_SP, activeSize)
        activeLyricView.applyStrokeLevel(config.lyricStrokeLevel, whiteAlpha(0.96f * brightness))
        prevLyricView.setTextSize(TypedValue.COMPLEX_UNIT_SP, secondarySize)
        prevLyricView.setTextColor(whiteAlpha(0.32f * brightness))
        nextLyricView.setTextSize(TypedValue.COMPLEX_UNIT_SP, secondarySize)
        nextLyricView.setTextColor(whiteAlpha(0.32f * brightness))
        redactedView.setTextColor(whiteAlpha(0.62f * brightness))

        // Progress & controls
        elapsedView.setTextColor(whiteAlpha(0.65f * brightness))
        totalView.setTextColor(whiteAlpha(0.65f * brightness))
        progressBar.setBrightness(brightness)

        val showProgress = !redacted && config.showProgress && (snapshot?.durationMs ?: 0L) > 0L
        timeRow.visibility = if (showProgress) View.VISIBLE else View.GONE
        progressBar.visibility = if (showProgress) View.VISIBLE else View.GONE
        controlsRow.visibility = if (!redacted && config.showControls) View.VISIBLE else View.GONE
        prevButton.setBrightness(brightness)
        playPauseButton.setBrightness(brightness)
        nextButton.setBrightness(brightness)

        updateClockText()
        updateLyricsColumnWidth(width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels)
        updateContentPadding()
        updateVisibilityForRedaction()
        syncLoopState()
    }

    fun updateMedia(
        newSnapshot: ActiveMediaSnapshot,
        isRedacted: Boolean,
        paletteColors: IntArray
    ) {
        val trackChanged = snapshot?.packageName != newSnapshot.packageName ||
            snapshot?.title != newSnapshot.title ||
            snapshot?.artist != newSnapshot.artist

        snapshot = newSnapshot
        redacted = isRedacted

        if (trackChanged) {
            activeLyricIndex = -2
            auraBg.setTargetColors(paletteColors)
        }

        titleView.text = newSnapshot.title
        artistView.text = newSnapshot.artist.uppercase(Locale.getDefault())
        playPauseButton.setIconType(
            if (newSnapshot.isPlaying) MinimalIconButton.IconType.PAUSE
            else MinimalIconButton.IconType.PLAY
        )

        updateClockText()
        updateVisibilityForRedaction()

        if (!isRedacted) {
            val posMs = newSnapshot.estimatedPositionMs()
            updateProgressUi(posMs, newSnapshot.durationMs)
            val showProgress = config.showProgress && newSnapshot.durationMs > 0L
            timeRow.visibility = if (showProgress) View.VISIBLE else View.GONE
            progressBar.visibility = if (showProgress) View.VISIBLE else View.GONE
            if (config.showLyrics && !config.minimalMode && lyricTimes.isNotEmpty()) {
                updateLyricUi(posMs, animate = !trackChanged)
            }
        }
        syncLoopState()
    }

    fun updateLyrics(times: LongArray, texts: Array<String>) {
        lyricTimes = times
        lyricTexts = texts
        activeLyricIndex = -2
        val snap = snapshot
        if (snap != null && !redacted && config.showLyrics && !config.minimalMode) {
            updateLyricUi(snap.estimatedPositionMs(), animate = false)
        }
    }

    fun applyBurnInShift(shiftX: Int, shiftY: Int) {
        contentLayout.translationX = shiftX.toFloat()
        contentLayout.translationY = shiftY.toFloat()
        updateClockText()
    }

    fun refreshStaticTick() {
        updateClockText()
        val snap = snapshot ?: return
        if (!redacted) {
            val posMs = snap.estimatedPositionMs()
            updateProgressUi(posMs, snap.durationMs)
            if (config.showLyrics && !config.minimalMode && lyricTimes.isNotEmpty()) {
                updateLyricUi(posMs, animate = false)
            }
        }
        if (shouldShowAura()) {
            auraBg.invalidate()
        }
    }

    private fun updateVisibilityForRedaction() {
        titleView.visibility = if (redacted) View.GONE else View.VISIBLE
        artistView.visibility = if (redacted) View.GONE else View.VISIBLE
        controlsRow.visibility = if (!redacted && config.showControls) View.VISIBLE else View.GONE

        val showLyricsNow = !redacted && !config.minimalMode && config.showLyrics
        prevLyricView.visibility = if (showLyricsNow) View.VISIBLE else View.GONE
        activeLyricView.visibility = if (showLyricsNow) View.VISIBLE else View.GONE
        nextLyricView.visibility = if (showLyricsNow) View.VISIBLE else View.GONE
        redactedView.visibility = if (redacted) View.VISIBLE else View.GONE
    }

    private fun updateClockText() {
        if (!config.showClock) return
        val pattern = if (config.clock24h) "HH:mm" else "h:mm"
        clockView.text = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
        if (config.showDate) {
            dateView.text = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
                .format(Date()).uppercase(Locale.getDefault())
        }
    }

    private fun updateProgressUi(posMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        val clamped = posMs.coerceIn(0L, durationMs)
        elapsedView.text = formatDuration(clamped)
        totalView.text = formatDuration(durationMs)
        progressBar.setFraction(clamped.toFloat() / durationMs.toFloat())
    }

    private fun updateLyricUi(posMs: Long, animate: Boolean) {
        if (lyricTimes.isEmpty() || lyricTexts.isEmpty()) {
            prevLyricView.text = ""
            activeLyricView.text = ""
            nextLyricView.text = ""
            return
        }

        var idx = -1
        for (i in lyricTimes.indices) {
            if (lyricTimes[i] <= posMs) idx = i else break
        }
        if (idx == activeLyricIndex) return
        activeLyricIndex = idx

        val prevText = if (idx > 0) lyricTexts[idx - 1] else ""
        val currText = if (idx in lyricTexts.indices) lyricTexts[idx] else "•••"
        val nextText = if (idx + 1 in lyricTexts.indices) lyricTexts[idx + 1] else ""

        prevLyricView.text = prevText
        activeLyricView.text = currText
        nextLyricView.text = nextText

        if (animate) {
            val offset = dp(14).toFloat()
            activeLyricView.animate().cancel()
            activeLyricView.translationY = offset
            activeLyricView.alpha = 0.2f
            activeLyricView.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(280L)
                .setInterpolator(decelerate)
                .start()

            prevLyricView.animate().cancel()
            prevLyricView.alpha = 0.15f
            prevLyricView.animate().alpha(1f).setDuration(300L).start()

            nextLyricView.animate().cancel()
            nextLyricView.alpha = 0.15f
            nextLyricView.animate().alpha(1f).setDuration(300L).start()
        } else {
            activeLyricView.translationY = 0f
            activeLyricView.alpha = 1f
        }
    }

    private fun shouldShowAura(): Boolean = config.showBgAura && !config.minimalMode

    private fun shouldAnimate(): Boolean {
        if (!isAttachedToWindow || visibility != View.VISIBLE) return false
        if (!config.dynamicAodMode) return false
        if (powerManager?.isPowerSaveMode == true) return false
        return snapshot?.isPlaying == true
    }

    private fun syncLoopState() {
        if (shouldAnimate()) {
            if (!isLoopRunning) {
                isLoopRunning = true
                lastFrameUptimeMs = SystemClock.uptimeMillis()
                handler.post(frameRunnable)
            }
        } else {
            stopLoop()
        }
    }

    private fun stopLoop() {
        isLoopRunning = false
        handler.removeCallbacks(frameRunnable)
    }

    private fun updateLyricsColumnWidth(totalWidthPx: Int) {
        val safeWidth = (totalWidthPx - insetLeftPx - insetRightPx).coerceAtLeast(dp(220))
        val targetWidth = (safeWidth * (config.lyricWidthPercent / 100f))
            .toInt()
            .coerceIn(dp(180), safeWidth - dp(32))
        val lp = lyricsContainer.layoutParams as? LinearLayout.LayoutParams ?: return
        if (lp.width != targetWidth) {
            lp.width = targetWidth
            lp.gravity = Gravity.CENTER_HORIZONTAL
            lyricsContainer.layoutParams = lp
        }
    }

    private fun applySystemInsetsFallback() {
        val insets = rootWindowInsets
        if (insets != null) {
            extractAndApplyInsets(insets)
        } else {
            val statusBarRes = resources.getIdentifier("status_bar_height", "dimen", "android")
            val navBarRes = resources.getIdentifier("navigation_bar_height", "dimen", "android")
            insetTopPx = if (statusBarRes != 0) resources.getDimensionPixelSize(statusBarRes) else dp(32)
            insetBottomPx = if (navBarRes != 0) resources.getDimensionPixelSize(navBarRes) else dp(24)
            updateContentPadding()
        }
    }

    private fun extractAndApplyInsets(insets: WindowInsets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sys = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            insetTopPx = sys.top
            insetBottomPx = sys.bottom
            insetLeftPx = sys.left
            insetRightPx = sys.right
        } else {
            @Suppress("DEPRECATION")
            run {
                insetTopPx = insets.systemWindowInsetTop
                insetBottomPx = insets.systemWindowInsetBottom
                insetLeftPx = insets.systemWindowInsetLeft
                insetRightPx = insets.systemWindowInsetRight
            }
        }
        updateContentPadding()
    }

    private fun updateContentPadding() {
        val padTop = insetTopPx + dp(config.topOffsetDp)
        val padBottom = insetBottomPx + dp(config.bottomOffsetDp)
        contentLayout.setPadding(insetLeftPx, padTop, insetRightPx, padBottom)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    private fun whiteAlpha(fraction: Float): Int =
        Color.argb((fraction.coerceIn(0f, 1f) * 255f).toInt(), 255, 255, 255)

    private fun formatDuration(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

/**
 * Custom TextView supporting crisp variable stroke thickness (FILL_AND_STROKE)
 * so lyrics stay punchy and legible on dim OLED AOD panels.
 */
private class StrokeTextView(context: Context) : TextView(context) {
    private var strokePx = 0f

    fun applyStrokeLevel(level: Int, textColor: Int) {
        setTextColor(textColor)
        val density = resources.displayMetrics.density
        when (level.coerceIn(0, 4)) {
            0 -> {
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                strokePx = 0f
            }
            1 -> {
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                strokePx = 0.4f * density
            }
            2 -> {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                strokePx = 0.8f * density
            }
            3 -> {
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                strokePx = 1.15f * density
            }
            else -> {
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                strokePx = 1.6f * density
            }
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (strokePx > 0.05f) {
            paint.style = Paint.Style.FILL_AND_STROKE
            paint.strokeWidth = strokePx
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeCap = Paint.Cap.ROUND
        } else {
            paint.style = Paint.Style.FILL
            paint.strokeWidth = 0f
        }
        super.onDraw(canvas)
    }
}

/**
 * Animated 3-blob ambient OLED aura with smooth album-color crossfade,
 * procedural film grain overlay (prevents banding), and pure-black edge vignette.
 */
private class AuraAnimatedBackgroundView(context: Context) : View(context) {
    private var currentColors = intArrayOf(
        Color.parseColor("#A020F0"),
        Color.parseColor("#2A5CFF"),
        Color.parseColor("#FF2E93")
    )
    private var targetColors = currentColors.copyOf()
    private var phase = 0f
    private var intensity = 0.5f
    private var grainStrength = 0.4f

    private var noiseTile: Bitmap? = null
    private var noiseShader: BitmapShader? = null
    private val noiseMatrix = Matrix().apply { setScale(1.7f, 1.7f) }

    private val blobPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }
    private val noisePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
    }
    private val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val layerBounds = RectF()

    fun updateVisualConfig(intensity: Float, grainStrength: Float) {
        this.intensity = intensity.coerceIn(0f, 1f)
        this.grainStrength = grainStrength.coerceIn(0f, 1f)
        invalidate()
    }

    fun setTargetColors(colors: IntArray) {
        if (colors.size >= 3) {
            targetColors = intArrayOf(colors[0], colors[1], colors[2])
        }
        invalidate()
    }

    fun tick(newPhaseSec: Float, dtSec: Float) {
        phase = newPhaseSec
        // Smooth exponential color crossfade (~1.8s)
        val lerp = (dtSec * 1.4f).coerceIn(0f, 1f)
        for (i in 0..2) {
            currentColors[i] = blendColor(currentColors[i], targetColors[i], lerp)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || intensity <= 0.01f) return

        val minDim = min(w, h)
        val cx = w * 0.5f
        val cy = h * 0.48f
        val baseRadius = minDim * 0.44f

        layerBounds.set(
            cx - baseRadius * 1.45f,
            cy - baseRadius * 1.45f,
            cx + baseRadius * 1.45f,
            cy + baseRadius * 1.45f
        )
        val saveCount = canvas.saveLayer(layerBounds, null)

        val ox1 = sin(phase * 0.52f) * baseRadius * 0.34f
        val oy1 = cos(phase * 0.41f) * baseRadius * 0.30f
        val ox2 = cos(phase * 0.46f + 1.4f) * baseRadius * 0.36f
        val oy2 = sin(phase * 0.38f + 0.8f) * baseRadius * 0.32f
        val ox3 = sin(phase * 0.33f + 2.6f) * baseRadius * 0.24f
        val oy3 = cos(phase * 0.49f + 2.1f) * baseRadius * 0.24f

        drawBlob(canvas, cx - baseRadius * 0.18f + ox1, cy - baseRadius * 0.14f + oy1, baseRadius * 0.96f, currentColors[0], 0.78f)
        drawBlob(canvas, cx + baseRadius * 0.20f + ox2, cy + baseRadius * 0.18f + oy2, baseRadius * 0.92f, currentColors[1], 0.68f)
        drawBlob(canvas, cx + ox3, cy + oy3, baseRadius * 0.78f, currentColors[2], 0.56f)

        if (grainStrength > 0.02f) {
            val shader = getOrCreateNoiseShader()
            noisePaint.shader = shader
            noisePaint.alpha = (grainStrength * 74f).toInt().coerceIn(0, 95)
            canvas.drawCircle(cx, cy, baseRadius * 1.25f, noisePaint)
        }

        fadePaint.shader = RadialGradient(
            cx, cy, baseRadius * 1.38f,
            intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
            floatArrayOf(0f, 0.28f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(layerBounds, fadePaint)
        canvas.restoreToCount(saveCount)

        vignettePaint.shader = RadialGradient(
            cx, cy, minDim * 0.78f,
            intArrayOf(Color.TRANSPARENT, Color.argb(120, 0, 0, 0), Color.BLACK),
            floatArrayOf(0.50f, 0.84f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, vignettePaint)
    }

    private fun drawBlob(canvas: Canvas, bx: Float, by: Float, radius: Float, color: Int, baseAlpha: Float) {
        val alpha = (baseAlpha * intensity * 255f).toInt().coerceIn(0, 220)
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        blobPaint.shader = RadialGradient(
            bx, by, radius,
            intArrayOf(Color.argb(alpha, r, g, b), Color.argb((alpha * 0.36f).toInt(), r, g, b), Color.TRANSPARENT),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(bx, by, radius, blobPaint)
    }

    private fun getOrCreateNoiseShader(): BitmapShader {
        noiseShader?.let { return it }
        val size = 128
        val pixels = IntArray(size * size)
        val rng = Random(42)
        for (i in pixels.indices) {
            val luma = rng.nextInt(256)
            pixels[i] = Color.argb(255, luma, luma, luma)
        }
        val tile = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        noiseTile = tile
        return BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).also {
            it.setLocalMatrix(noiseMatrix)
            noiseShader = it
        }
    }

    private fun blendColor(from: Int, to: Int, ratio: Float): Int {
        val inv = 1f - ratio
        return Color.rgb(
            (Color.red(from) * inv + Color.red(to) * ratio).toInt().coerceIn(0, 255),
            (Color.green(from) * inv + Color.green(to) * ratio).toInt().coerceIn(0, 255),
            (Color.blue(from) * inv + Color.blue(to) * ratio).toInt().coerceIn(0, 255)
        )
    }
}

private class ThinProgressView(context: Context) : View(context) {
    private var fraction = 0f
    private var brightness = 0.65f
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun setFraction(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        if (clamped != fraction) {
            fraction = clamped
            invalidate()
        }
    }

    fun setBrightness(value: Float) {
        brightness = value.coerceIn(0.2f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val barH = (3f * resources.displayMetrics.density).coerceAtLeast(3f)
        val top = (h - barH) * 0.5f
        val r = barH * 0.5f

        trackPaint.color = Color.argb((0.18f * brightness * 255f).toInt(), 255, 255, 255)
        fillPaint.color = Color.argb((0.92f * brightness * 255f).toInt(), 255, 255, 255)

        canvas.drawRoundRect(0f, top, w, top + barH, r, r, trackPaint)
        val filledW = (w * fraction).coerceAtLeast(barH)
        canvas.drawRoundRect(0f, top, filledW, top + barH, r, r, fillPaint)
    }
}

private class MinimalIconButton(context: Context, private var iconType: IconType) : View(context) {
    enum class IconType { PREV, PLAY, PAUSE, NEXT }

    private var brightness = 0.65f
    private var pressedState = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    init {
        isClickable = true
        isFocusable = true
        contentDescription = iconType.name
    }

    fun setIconType(type: IconType) {
        if (iconType != type) {
            iconType = type
            contentDescription = type.name
            invalidate()
        }
    }

    fun setBrightness(value: Float) {
        brightness = value.coerceIn(0.2f, 1f)
        invalidate()
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        pressedState = pressed
        scaleX = if (pressed) 0.90f else 1f
        scaleY = if (pressed) 0.90f else 1f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w * 0.5f
        val cy = h * 0.5f
        val s = min(w, h) * 0.24f

        if (iconType == IconType.PLAY || iconType == IconType.PAUSE) {
            circlePaint.style = Paint.Style.FILL
            circlePaint.color = Color.argb(
                ((if (pressedState) 0.22f else 0.10f) * brightness * 255f).toInt(),
                255, 255, 255
            )
            canvas.drawCircle(cx, cy, min(w, h) * 0.45f, circlePaint)
        } else if (pressedState) {
            circlePaint.style = Paint.Style.FILL
            circlePaint.color = Color.argb((0.14f * brightness * 255f).toInt(), 255, 255, 255)
            canvas.drawCircle(cx, cy, min(w, h) * 0.44f, circlePaint)
        }

        val alpha = ((if (iconType == IconType.PLAY || iconType == IconType.PAUSE) 0.95f else 0.72f) * brightness * 255f)
            .toInt().coerceIn(0, 255)
        paint.color = Color.argb(alpha, 255, 255, 255)
        paint.strokeWidth = (2.2f * resources.displayMetrics.density).coerceAtLeast(3f)

        path.reset()
        when (iconType) {
            IconType.PLAY -> {
                paint.style = Paint.Style.FILL
                val ox = s * 0.12f
                path.moveTo(cx - s * 0.55f + ox, cy - s * 0.85f)
                path.lineTo(cx + s * 0.85f + ox, cy)
                path.lineTo(cx - s * 0.55f + ox, cy + s * 0.85f)
                path.close()
                canvas.drawPath(path, paint)
            }
            IconType.PAUSE -> {
                paint.style = Paint.Style.FILL
                val barW = s * 0.36f
                val gap = s * 0.26f
                val r = barW * 0.4f
                canvas.drawRoundRect(cx - gap - barW, cy - s * 0.8f, cx - gap, cy + s * 0.8f, r, r, paint)
                canvas.drawRoundRect(cx + gap, cy - s * 0.8f, cx + gap + barW, cy + s * 0.8f, r, r, paint)
            }
            IconType.PREV -> {
                paint.style = Paint.Style.FILL
                canvas.drawRoundRect(cx - s * 0.85f, cy - s * 0.72f, cx - s * 0.55f, cy + s * 0.72f, 3f, 3f, paint)
                path.moveTo(cx + s * 0.75f, cy - s * 0.72f)
                path.lineTo(cx - s * 0.40f, cy)
                path.lineTo(cx + s * 0.75f, cy + s * 0.72f)
                path.close()
                canvas.drawPath(path, paint)
            }
            IconType.NEXT -> {
                paint.style = Paint.Style.FILL
                canvas.drawRoundRect(cx + s * 0.55f, cy - s * 0.72f, cx + s * 0.85f, cy + s * 0.72f, 3f, 3f, paint)
                path.moveTo(cx - s * 0.75f, cy - s * 0.72f)
                path.lineTo(cx + s * 0.40f, cy)
                path.lineTo(cx - s * 0.75f, cy + s * 0.72f)
                path.close()
                canvas.drawPath(path, paint)
            }
        }
    }
}
