package com.aura.aod.render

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
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.random.Random

/**
 * Pure-black, low-APL OLED static bitmap renderer (used when Dynamic Mode is OFF).
 * Mirrors the layout, typography, stroke, narrower lyric width, bg-aura toggle,
 * and minimal playback controls of the dynamic AuraAodView.
 */
object AuraBitmapRenderer {

    private var cachedNoiseTile: Bitmap? = null

    fun render(request: AuraRenderRequest): Bitmap {
        val width = request.width.coerceIn(320, 1080)
        val height = request.height.coerceIn(480, 2400)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        canvas.drawColor(Color.BLACK)

        val opts = request.options
        val brightness = (opts.brightnessPercent / 100f).coerceIn(0.20f, 1.0f)
        val auraIntensity = (opts.auraIntensityPercent / 100f).coerceIn(0f, 1f)
        val grainStrength = (opts.grainPercent / 100f).coerceIn(0f, 1f)
        val minDim = min(width, height).toFloat()
        val scale = minDim / 390f

        canvas.save()
        canvas.translate(request.burnInX.toFloat(), request.burnInY.toFloat())

        if (opts.showBgAura && !opts.minimalMode && auraIntensity > 0.01f) {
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

        drawHeader(canvas, width.toFloat(), height.toFloat(), scale, request, brightness)

        if (!request.redacted && !opts.minimalMode && opts.showLyrics && request.lyrics.isNotEmpty()) {
            drawLyrics(canvas, width.toFloat(), height.toFloat(), scale, request, brightness)
        } else if (request.redacted) {
            drawRedactedBadge(canvas, width.toFloat(), height.toFloat(), scale, brightness)
        }

        if (!request.redacted && opts.showProgress && request.durationMs > 0L) {
            drawProgressBar(canvas, width.toFloat(), height.toFloat(), scale, request, brightness)
        }

        if (!request.redacted && opts.showControls) {
            drawControls(canvas, width.toFloat(), height.toFloat(), scale, request.isPlaying, brightness)
        }

        canvas.restore()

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
        val cy = height * 0.48f
        val auraRadius = minDim * 0.42f

        val layerBounds = RectF(cx - auraRadius * 1.4f, cy - auraRadius * 1.4f, cx + auraRadius * 1.4f, cy + auraRadius * 1.4f)
        val saveCount = canvas.saveLayer(layerBounds, null)

        val c0 = colors.getOrElse(0) { Color.parseColor("#A020F0") }
        val c1 = colors.getOrElse(1) { Color.parseColor("#2A5CFF") }
        val c2 = colors.getOrElse(2) { Color.parseColor("#FF2E93") }

        val blobSpecs = listOf(
            Triple(cx - auraRadius * 0.22f, cy - auraRadius * 0.18f, c0 to 0.76f),
            Triple(cx + auraRadius * 0.22f, cy + auraRadius * 0.20f, c1 to 0.66f),
            Triple(cx + auraRadius * 0.04f, cy - auraRadius * 0.02f, c2 to 0.54f)
        )

        val blobPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        }

        for ((bx, by, colorAndAlpha) in blobSpecs) {
            val (color, baseAlpha) = colorAndAlpha
            val alpha = (baseAlpha * intensity * 255f).toInt().coerceIn(0, 215)
            val centerColor = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
            val radius = auraRadius * 0.96f
            blobPaint.shader = RadialGradient(
                bx,
                by,
                radius,
                intArrayOf(
                    centerColor,
                    Color.argb((alpha * 0.36f).toInt(), Color.red(color), Color.green(color), Color.blue(color)),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.54f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(bx, by, radius, blobPaint)
        }

        if (grainStrength > 0.02f) {
            val tile = getOrCreateNoiseTile()
            val shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            val matrix = Matrix().apply { setScale(1.6f, 1.6f) }
            shader.setLocalMatrix(matrix)
            val noisePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                this.shader = shader
                alpha = (grainStrength * 74f).toInt().coerceIn(0, 95)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
            }
            canvas.drawCircle(cx, cy, auraRadius * 1.25f, noisePaint)
        }

        val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = RadialGradient(
                cx,
                cy,
                auraRadius * 1.35f,
                intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
                floatArrayOf(0f, 0.28f, 1f),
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
        val horizontalPadding = width * 0.09f
        val maxTextWidth = (width - horizontalPadding * 2f).coerceAtLeast(100f)
        var y = (height * 0.11f) + (opts.topOffsetDp * scale * 0.35f)

        if (opts.showClock) {
            val pattern = if (opts.clock24h) "HH:mm" else "h:mm"
            val clockText = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
            val clockPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = whiteWithAlpha(0.92f * brightness)
                textSize = 46f * scale
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                letterSpacing = 0.04f
            }
            canvas.drawText(clockText, width * 0.5f, y, clockPaint)
            y += 20f * scale

            if (opts.showDate) {
                val dateText = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
                    .format(Date()).uppercase(Locale.getDefault())
                val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = whiteWithAlpha(0.50f * brightness)
                    textSize = 11.5f * scale
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                    letterSpacing = 0.22f
                }
                canvas.drawText(dateText, width * 0.5f, y, datePaint)
                y += 28f * scale
            } else {
                y += 16f * scale
            }
        }

        if (!request.redacted) {
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = whiteWithAlpha(0.95f * brightness)
                textSize = 23f * scale
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                letterSpacing = -0.01f
            }
            val safeTitle = TextUtils.ellipsize(request.title, titlePaint, maxTextWidth, TextUtils.TruncateAt.END).toString()
            canvas.drawText(safeTitle, width * 0.5f, y, titlePaint)
            y += 22f * scale

            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = whiteWithAlpha(0.58f * brightness)
                textSize = 12f * scale
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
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
        val opts = request.options
        val lyrics = request.lyrics
        val pos = request.positionMs
        val activeIndex = lyrics.indexOfLast { it.timeMs <= pos }
        if (activeIndex < 0) return

        val colWidth = (width * (opts.lyricWidthPercent / 100f)).toInt().coerceAtLeast(140)
        val leftX = (width - colWidth) * 0.5f
        val centerY = height * 0.49f

        val activeSize = opts.lyricTextSizeSp * scale
        val secondarySize = (activeSize * 0.68f).coerceAtLeast(12f * scale)
        val strokeWidth = when (opts.lyricStrokeLevel.coerceIn(0, 4)) {
            0 -> 0f
            1 -> 0.4f * scale
            2 -> 0.8f * scale
            3 -> 1.15f * scale
            else -> 1.6f * scale
        }

        val activePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.96f * brightness)
            textSize = activeSize
            typeface = Typeface.create(
                if (opts.lyricStrokeLevel >= 2) "sans-serif-medium" else "sans-serif",
                if (opts.lyricStrokeLevel >= 3) Typeface.BOLD else Typeface.NORMAL
            )
            if (strokeWidth > 0.05f) {
                style = Paint.Style.FILL_AND_STROKE
                this.strokeWidth = strokeWidth
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
        }

        val faintPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.32f * brightness)
            textSize = secondarySize
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }

        val activeLayout = StaticLayout.Builder
            .obtain(lyrics[activeIndex].text, 0, lyrics[activeIndex].text.length, activePaint, colWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(2f * scale, 1.12f)
            .setMaxLines(4)
            .build()

        val activeTop = centerY - activeLayout.height * 0.5f
        canvas.save()
        canvas.translate(leftX, activeTop)
        activeLayout.draw(canvas)
        canvas.restore()

        if (activeIndex > 0) {
            val prevText = lyrics[activeIndex - 1].text
            val prevLayout = StaticLayout.Builder
                .obtain(prevText, 0, prevText.length, faintPaint, colWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate(leftX, activeTop - prevLayout.height - 14f * scale)
            prevLayout.draw(canvas)
            canvas.restore()
        }

        if (activeIndex < lyrics.lastIndex) {
            val nextText = lyrics[activeIndex + 1].text
            val nextLayout = StaticLayout.Builder
                .obtain(nextText, 0, nextText.length, faintPaint, colWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate(leftX, activeTop + activeLayout.height + 14f * scale)
            nextLayout.draw(canvas)
            canvas.restore()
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
            color = whiteWithAlpha(0.62f * brightness)
            textSize = 13f * scale
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = 0.28f
        }
        canvas.drawText("NOW PLAYING", width * 0.5f, height * 0.50f, paint)
    }

    private fun drawProgressBar(
        canvas: Canvas,
        width: Float,
        height: Float,
        scale: Float,
        request: AuraRenderRequest,
        brightness: Float
    ) {
        val barWidth = width * 0.72f
        val barLeft = (width - barWidth) * 0.5f
        val bottomPad = request.options.bottomOffsetDp * scale * 0.35f
        val barTop = height * 0.80f - bottomPad
        val barHeight = (3f * scale).coerceAtLeast(2.5f)
        val fraction = (request.positionMs.toFloat() / request.durationMs.coerceAtLeast(1L).toFloat())
            .coerceIn(0f, 1f)

        val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.62f * brightness)
            textSize = 11.5f * scale
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.06f
        }
        timePaint.textAlign = Paint.Align.LEFT
        canvas.drawText(formatDuration(request.positionMs), barLeft, barTop - 10f * scale, timePaint)

        timePaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(formatDuration(request.durationMs), barLeft + barWidth, barTop - 10f * scale, timePaint)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.18f * brightness)
        }
        val radius = barHeight * 0.5f
        canvas.drawRoundRect(barLeft, barTop, barLeft + barWidth, barTop + barHeight, radius, radius, trackPaint)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.92f * brightness)
        }
        val filledWidth = (barWidth * fraction).coerceAtLeast(barHeight)
        canvas.drawRoundRect(barLeft, barTop, barLeft + filledWidth, barTop + barHeight, radius, radius, fillPaint)
    }

    private fun drawControls(
        canvas: Canvas,
        width: Float,
        height: Float,
        scale: Float,
        isPlaying: Boolean,
        brightness: Float
    ) {
        val bottomPad = 0f
        val cy = height * 0.88f - bottomPad
        val cx = width * 0.5f
        val gap = 68f * scale
        val mainR = 26f * scale

        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.12f * brightness)
        }
        canvas.drawCircle(cx, cy, mainR, circlePaint)

        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.92f * brightness)
            style = Paint.Style.FILL
        }

        // Play / Pause center
        val s = 11f * scale
        if (isPlaying) {
            val barW = s * 0.36f
            val g = s * 0.28f
            canvas.drawRoundRect(cx - g - barW, cy - s * 0.8f, cx - g, cy + s * 0.8f, 2f, 2f, iconPaint)
            canvas.drawRoundRect(cx + g, cy - s * 0.8f, cx + g + barW, cy + s * 0.8f, 2f, 2f, iconPaint)
        } else {
            val p = Path().apply {
                moveTo(cx - s * 0.5f, cy - s * 0.85f)
                lineTo(cx + s * 0.85f, cy)
                lineTo(cx - s * 0.5f, cy + s * 0.85f)
                close()
            }
            canvas.drawPath(p, iconPaint)
        }

        // Prev
        val sidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = whiteWithAlpha(0.68f * brightness)
            style = Paint.Style.FILL
        }
        val px = cx - gap
        val ss = 9f * scale
        canvas.drawRoundRect(px - ss * 0.85f, cy - ss * 0.72f, px - ss * 0.55f, cy + ss * 0.72f, 2f, 2f, sidePaint)
        val prevPath = Path().apply {
            moveTo(px + ss * 0.75f, cy - ss * 0.72f)
            lineTo(px - ss * 0.40f, cy)
            lineTo(px + ss * 0.75f, cy + ss * 0.72f)
            close()
        }
        canvas.drawPath(prevPath, sidePaint)

        // Next
        val nx = cx + gap
        canvas.drawRoundRect(nx + ss * 0.55f, cy - ss * 0.72f, nx + ss * 0.85f, cy + ss * 0.72f, 2f, 2f, sidePaint)
        val nextPath = Path().apply {
            moveTo(nx - ss * 0.75f, cy - ss * 0.72f)
            lineTo(nx + ss * 0.40f, cy)
            lineTo(nx - ss * 0.75f, cy + ss * 0.72f)
            close()
        }
        canvas.drawPath(nextPath, sidePaint)
    }

    private fun drawEdgeVignette(canvas: Canvas, width: Float, height: Float, minDim: Float) {
        val cx = width * 0.5f
        val cy = height * 0.5f
        val radius = minDim * 0.78f
        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                radius,
                intArrayOf(Color.TRANSPARENT, Color.argb(115, 0, 0, 0), Color.BLACK),
                floatArrayOf(0.50f, 0.84f, 1f),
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
}
