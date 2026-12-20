package com.aura.aod.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.random.Random

/**
 * Pure-black, low-APL OLED renderer faithful to the Aura Music AOD concept:
 * - Centered tight ambient aura made of 3 heavily blended radial gradients
 * - Subtle cached procedural grain noise texture
 * - Strong radial vignette guaranteeing #000000 edges
 * - Thin editorial typography: optional clock, track title, wide-tracked artist,
 *   static snapshot synced lyrics, and ultra-thin progress bar.
 *
 * ZERO continuous animation — rendered statically on track change & minute tick.
 */
object AuraBitmapRenderer {

    private var cachedNoiseTile: Bitmap? = null

    fun render(request: AuraRenderRequest): Bitmap {
        val width = request.width.coerceIn(320, 1080)
        val height = request.height.coerceIn(480, 2400)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Pure OLED black foundation
        canvas.drawColor(Color.BLACK)

        val opts = request.options
        val brightness = (opts.brightnessPercent / 100f).coerceIn(0.15f, 1.0f)
        val auraIntensity = (opts.auraIntensityPercent / 100f).coerceIn(0f, 1.0f)
        val grainStrength = (opts.grainPercent / 100f).coerceIn(0f, 1.0f)
        val minDim = min(width, height).toFloat()

        // Apply subtle burn-in pixel shift to the entire content layer
        canvas.save()
        canvas.translate(request.burnInX.toFloat(), request.burnInY.toFloat())

        // 1. Centered tight grainy ambient aura
        if (!opts.minimalMode && auraIntensity > 0.01f) {
            drawAmbientAura(
                canvas = canvas,
                width = width.toFloat(),
                height = height.toFloat(),
                minDim = minDim,
                colors = request.auraColors,
                intensity = auraIntensity * brightness,
                grainStrength = grainStrength
            )
        }

        // 2. Top section: optional clock + track metadata
        val scale = minDim / 390f
        drawHeader(canvas, width.toFloat(), height.toFloat(), scale, request, brightness)

        // 3. Middle section: static synced lyric snapshot (omitted if redacted/minimal)
        if (!request.redacted && !opts.minimalMode && opts.showLyrics && request.lyrics.isNotEmpty()) {
            drawLyrics(canvas, width.toFloat(), height.toFloat(), scale, request, brightness)
        } else if (request.redacted) {
            drawRedactedBadge(canvas, width.toFloat(), height.toFloat(), scale, brightness)
        }

        // 4. Bottom section: ultra-thin progress bar + playback indicator
        if (!request.redacted && opts.showProgress && request.durationMs > 0L) {
            drawProgressBar(canvas, width.toFloat(), height.toFloat(), scale, request, brightness)
        } else if (request.redacted) {
            drawMinimalStateLabel(canvas, width.toFloat(), height.toFloat(), scale, request.isPlaying, brightness)
        }

        canvas.restore()

        // Final global OLED vignette to guarantee pure black screen edges
        drawEdgeVignette(canvas, width.toFloat(), height.toFloat(), minDim)

        return bitmap
    }

    private fun drawAmbientAura(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        colors: IntArray,
        intensity: Float,
        grainStrength: Float
    ) {
        val cx = width * 0.5f
        val cy = height * 0.49f
        val auraRadius = minDim * 0.36f

        val layerBounds = RectF(cx - auraRadius * 1.35f, cy - auraRadius * 1.35f, cx + auraRadius * 1.35f, cy + auraRadius * 1.35f)
        val saveCount = canvas.saveLayer(layerBounds, null)

        val c0 = colors.getOrElse(0) { Color.parseColor("#A020F0") }
        val c1 = colors.getOrElse(1) { Color.parseColor("#0044FF") }
        val c2 = colors.getOrElse(2) { Color.parseColor("#FF00A8") }

        val blobSpecs = listOf(
            Triple(cx - auraRadius * 0.24f, cy - auraRadius * 0.20f, c0 to 0.72f),
            Triple(cx + auraRadius * 0.24f, cy + auraRadius * 0.22f, c1 to 0.62f),
            Triple(cx + auraRadius * 0.04f, cy - auraRadius * 0.02f, c2 to 0.50f)
        )

        val blobPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        }

        for ((bx, by, colorAndAlpha) in blobSpecs) {
            val (color, baseAlpha) = colorAndAlpha
            val alpha = (baseAlpha * intensity * 255f).toInt().coerceIn(0, 210)
            val centerColor = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
            val radius = auraRadius * 0.92f
            blobPaint.shader = RadialGradient(
                bx,
                by,
                radius,
                intArrayOf(centerColor, Color.argb((alpha * 0.35f).toInt(), Color.red(color), Color.green(color), Color.blue(color)), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(bx, by, radius, blobPaint)
        }

        // Procedural film grain layer masked into the aura (prevents gradient banding!)
        if (grainStrength > 0.02f) {
            val tile = getOrCreateNoiseTile()
            val shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            val matrix = Matrix().apply { setScale(1.6f, 1.6f) }
            shader.setLocalMatrix(matrix)
            val noisePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                this.shader = shader
                alpha = (grainStrength * 70f).toInt().coerceIn(0, 90)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
            }
            canvas.drawCircle(cx, cy, auraRadius * 1.15f, noisePaint)
        }

        // Soft inner circular fade so blobs melt smoothly into #000000
        val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = RadialGradient(
                cx,
                cy,
                auraRadius * 1.25f,
                intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
                floatArrayOf(0f, 0.25f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(layerBounds, fadePaint)
        canvas.restoreToCount(saveCount)
    }

    private fun drawHeader(
        canvas: Canvas,
        width: Float,
        height: Float,
        scale: Float,
        request: AuraRenderRequest,
        brightness: Float
    ) {
        val opts = request.options
        val horizontalPadding = width * 0.10f
        val maxTextWidth = (width - horizontalPadding * 2f).coerceAtLeast(100f)
        var y = height * 0.13f

        if (opts.showClock) {
            val pattern = if (opts.clock24h) "HH:mm" else "h:mm"
            val clockText = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
            val clockPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = whiteWithAlpha(0.86f * brightness)
                textSize = 46f * scale
                textAlign = Paint.Align.CENTER
                typeface = thinTypeface()
                letterSpacing = 0.04f
            }
            canvas.drawText(clockText, width * 0.5f, y, clockPaint)
            y += 22f * scale

            if (opts.showDate) {
                val dateText = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date()).uppercase(Locale.getDefault())
                val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = whiteWithAlpha(0.42f * brightness)
                    textSize = 11f * scale
                    textAlign = Paint.Align.CENTER
                    typeface = lightTypeface()
                    letterSpacing = 0.22f
                }
                canvas.drawText(dateText, width * 0.5f, y, datePaint)
                y += 30f * scale
            } else {
                y += 16f * scale
            }
        }

        if (!request.redacted) {
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = whiteWithAlpha(0.92f * brightness)
                textSize = 23f * scale
                textAlign = Paint.Align.CENTER
                typeface = lightTypeface()
                letterSpacing = -0.01f
            }
            val safeTitle = TextUtils.ellipsize(request.title, titlePaint, maxTextWidth, TextUtils.TruncateAt.END).toString()
            canvas.drawText(safeTitle, width * 0.5f, y, titlePaint)
            y += 22f * scale

            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = whiteWithAlpha(0.48f * brightness)
                textSize = 11.5f * scale
                textAlign = Paint.Align.CENTER
                typeface = thinTypeface()
                letterSpacing = 0.20f
            }
            val safeArtist = TextUtils.ellipsize(
                request.artist.uppercase(Locale.getDefault()),
                artistPaint,
                maxTextWidth,
                TextUtils.TruncateAt.END
            ).toString()
            canvas.drawText(safeArtist, width * 0.5f, y, artistPaint)
        }
    }

    private fun drawLyrics(
        canvas: Canvas,
        width: Float,
        height: Float,
        scale: Float,
        request: AuraRenderRequest,
        brightness: Float
    ) {
        val lyrics = request.lyrics
        val pos = request.positionMs
        val activeIndex = lyrics.indexOfLast { it.timeMs <= pos }
        if (activeIndex < 0) return

        val maxWidth = width * 0.78f
        val centerY = height * 0.50f

        val faintPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.22f * brightness)
            textSize = 13.5f * scale
            textAlign = Paint.Align.CENTER
            typeface = thinTypeface()
        }

        val activePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.88f * brightness)
            textSize = 17.5f * scale
            textAlign = Paint.Align.CENTER
            typeface = lightTypeface()
        }

        if (activeIndex > 0) {
            val prev = TextUtils.ellipsize(lyrics[activeIndex - 1].text, faintPaint, maxWidth, TextUtils.TruncateAt.END).toString()
            canvas.drawText(prev, width * 0.5f, centerY - 30f * scale, faintPaint)
        }

        val active = TextUtils.ellipsize(lyrics[activeIndex].text, activePaint, maxWidth, TextUtils.TruncateAt.END).toString()
        canvas.drawText(active, width * 0.5f, centerY, activePaint)

        if (activeIndex < lyrics.lastIndex) {
            val next = TextUtils.ellipsize(lyrics[activeIndex + 1].text, faintPaint, maxWidth, TextUtils.TruncateAt.END).toString()
            canvas.drawText(next, width * 0.5f, centerY + 30f * scale, faintPaint)
        }
    }

    private fun drawRedactedBadge(
        canvas: Canvas,
        width: Float,
        height: Float,
        scale: Float,
        brightness: Float
    ) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.55f * brightness)
            textSize = 12f * scale
            textAlign = Paint.Align.CENTER
            typeface = thinTypeface()
            letterSpacing = 0.24f
        }
        canvas.drawText("NOW PLAYING", width * 0.5f, height * 0.50f, paint)
    }

    private fun drawMinimalStateLabel(
        canvas: Canvas,
        width: Float,
        height: Float,
        scale: Float,
        isPlaying: Boolean,
        brightness: Float
    ) {
        val label = if (isPlaying) "PLAYING" else "PAUSED"
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.38f * brightness)
            textSize = 10f * scale
            textAlign = Paint.Align.CENTER
            typeface = thinTypeface()
            letterSpacing = 0.28f
        }
        canvas.drawText(label, width * 0.5f, height * 0.84f, paint)
    }

    private fun drawProgressBar(
        canvas: Canvas,
        width: Float,
        height: Float,
        scale: Float,
        request: AuraRenderRequest,
        brightness: Float
    ) {
        val barWidth = width * 0.64f
        val barLeft = (width - barWidth) * 0.5f
        val barTop = height * 0.83f
        val barHeight = (2.2f * scale).coerceAtLeast(2f)
        val fraction = (request.positionMs.toFloat() / request.durationMs.coerceAtLeast(1L).toFloat())
            .coerceIn(0f, 1f)

        // Timestamps above progress bar
        val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.42f * brightness)
            textSize = 10f * scale
            typeface = thinTypeface()
            letterSpacing = 0.08f
        }
        timePaint.textAlign = Paint.Align.LEFT
        canvas.drawText(formatDuration(request.positionMs), barLeft, barTop - 10f * scale, timePaint)

        timePaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(formatDuration(request.durationMs), barLeft + barWidth, barTop - 10f * scale, timePaint)

        // Background track
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.14f * brightness)
        }
        val radius = barHeight * 0.5f
        canvas.drawRoundRect(barLeft, barTop, barLeft + barWidth, barTop + barHeight, radius, radius, trackPaint)

        // Filled progress
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.80f * brightness)
        }
        val filledWidth = (barWidth * fraction).coerceAtLeast(barHeight)
        canvas.drawRoundRect(barLeft, barTop, barLeft + filledWidth, barTop + barHeight, radius, radius, fillPaint)

        // Subtle status caption below bar
        val statusText = if (request.isPlaying) "AMBIENT" else "PAUSED"
        val statusPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.28f * brightness)
            textSize = 9.5f * scale
            textAlign = Paint.Align.CENTER
            typeface = thinTypeface()
            letterSpacing = 0.28f
        }
        canvas.drawText(statusText, width * 0.5f, barTop + 26f * scale, statusPaint)
    }

    private fun drawEdgeVignette(canvas: Canvas, width: Float, height: Float, minDim: Float) {
        val cx = width * 0.5f
        val cy = height * 0.5f
        val radius = minDim * 0.72f
        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(Color.TRANSPARENT, Color.argb(110, 0, 0, 0), Color.BLACK),
                floatArrayOf(0.55f, 0.85f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width, height, vignettePaint)
    }

    private fun getOrCreateNoiseTile(): Bitmap {
        cachedNoiseTile?.let { if (!it.isRecycled) return it }
        val size = 128
        val pixels = IntArray(size * size)
        val rng = Random(42)
        for (i in pixels.indices) {
            val luma = rng.nextInt(256)
            pixels[i] = Color.argb(255, luma, luma, luma)
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).also {
            cachedNoiseTile = it
        }
    }

    private fun formatDuration(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }

    private fun whiteWithAlpha(fraction: Float): Int =
        Color.argb((fraction.coerceIn(0f, 1f) * 255f).toInt(), 255, 255, 255)

    private fun thinTypeface(): Typeface =
        Typeface.create("sans-serif-thin", Typeface.NORMAL)

    private fun lightTypeface(): Typeface =
        Typeface.create("sans-serif-light", Typeface.NORMAL)
}
