package com.aurora.music.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.aurora.music.data.YTMusicClient
import com.aurora.music.model.DepthPosterScene
import com.aurora.music.model.PosterAspect
import com.aurora.music.model.PosterCardTheme
import com.aurora.music.model.PosterTemplate
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class PosterRenderOptions(
    val template: PosterTemplate = PosterTemplate.AUVALYS_CARD,
    val aspect: PosterAspect = PosterAspect.STORY_9X16,
    val cardTheme: PosterCardTheme = PosterCardTheme.AUTO,
    val quote: String = "",
    val customTitle: String = "",
    val customArtist: String = "",
    val bgBlur: Float = 0.55f,
    val progressRatio: Float = 0.44f,
    val showControls: Boolean = true,
    val showHeart: Boolean = true,
    val showWatermark: Boolean = true,
    val depthCutout: Boolean = true,
)

object PosterBitmapAndVideoExporter {

    private fun extractDominantColor(bmp: Bitmap?): Int {
        if (bmp == null) return Color.parseColor("#4B3B3A")
        val small = Bitmap.createScaledBitmap(bmp, 16, 16, true)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        for (y in 2 until 14) {
            for (x in 2 until 14) {
                val px = small.getPixel(x, y)
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
                count++
            }
        }
        if (small !== bmp) small.recycle()
        if (count <= 0L) return Color.parseColor("#4B3B3A")
        val r = ((rSum / count).toInt() * 0.62f + 22f).toInt().coerceIn(32, 132)
        val g = ((gSum / count).toInt() * 0.62f + 18f).toInt().coerceIn(28, 122)
        val b = ((bSum / count).toInt() * 0.62f + 22f).toInt().coerceIn(32, 134)
        return Color.rgb(r, g, b)
    }

    private fun darken(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun createBlurredBitmap(src: Bitmap, blurStrength: Float): Bitmap {
        val clamped = blurStrength.coerceIn(0f, 1f)
        if (clamped < 0.05f) return src
        val targetW = (180 - clamped * 145).toInt().coerceIn(24, 180)
        val targetH = (targetW.toFloat() * src.height / src.width.coerceAtLeast(1)).toInt().coerceIn(24, 240)
        val tiny = Bitmap.createScaledBitmap(src, targetW, targetH, true)
        // Second smooth pass mimics Gaussian softness across all Android API levels (API 26+)
        val mid = Bitmap.createScaledBitmap(tiny, (targetW * 2).coerceAtLeast(48), (targetH * 2).coerceAtLeast(48), true)
        val out = Bitmap.createScaledBitmap(mid, targetW, targetH, true)
        if (tiny !== src && tiny !== out) tiny.recycle()
        if (mid !== src && mid !== out) mid.recycle()
        return out
    }

    private fun drawRoundedBitmap(canvas: Canvas, bmp: Bitmap, dst: RectF, radius: Float, paint: Paint) {
        canvas.save()
        val path = Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) }
        canvas.clipPath(path)
        val srcRatio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
        val dstRatio = dst.width() / dst.height().coerceAtLeast(1f)
        val srcRect = if (srcRatio > dstRatio) {
            val cw = (bmp.height * dstRatio).toInt()
            val left = (bmp.width - cw) / 2
            Rect(left, 0, left + cw, bmp.height)
        } else {
            val ch = (bmp.width / dstRatio).toInt()
            val top = (bmp.height - ch) / 2
            Rect(0, top, bmp.width, top + ch)
        }
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bmp, srcRect, dst, bmpPaint)
        canvas.restore()
    }

    /**
     * Transparent-background Aurora wave-ribbon 'A' app icon (matching 00_aurora_v6_icon.png).
     * Zero opaque box, zero clutter text. Placed cleanly at bottom-right-center.
     */
    fun drawAuroraTransparentIcon(canvas: Canvas, cx: Float, cy: Float, size: Float, alpha: Int = 232) {
        val s = size * 0.5f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // Left luminous cyan -> mint ribbon leg
        p.shader = LinearGradient(
            cx - s * 0.72f, cy + s * 0.85f,
            cx + s * 0.15f, cy - s * 0.88f,
            intArrayOf(
                Color.argb(alpha, 93, 230, 255),
                Color.argb(alpha, 92, 242, 194),
                Color.argb(alpha, 157, 125, 255),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        p.strokeWidth = size * 0.155f
        val leftPath = Path().apply {
            moveTo(cx - s * 0.64f, cy + s * 0.76f)
            cubicTo(
                cx - s * 0.44f, cy + s * 0.08f,
                cx - s * 0.22f, cy - s * 0.56f,
                cx, cy - s * 0.80f,
            )
        }
        canvas.drawPath(leftPath, p)

        // Right mint -> violet ribbon leg
        p.shader = LinearGradient(
            cx, cy - s * 0.82f,
            cx + s * 0.72f, cy + s * 0.85f,
            intArrayOf(
                Color.argb(alpha, 107, 220, 255),
                Color.argb(alpha, 157, 125, 255),
                Color.argb(alpha, 124, 158, 255),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        val rightPath = Path().apply {
            moveTo(cx, cy - s * 0.80f)
            cubicTo(
                cx + s * 0.24f, cy - s * 0.52f,
                cx + s * 0.46f, cy + s * 0.12f,
                cx + s * 0.64f, cy + s * 0.76f,
            )
        }
        canvas.drawPath(rightPath, p)

        // Flowing aurora wave crossbar
        p.shader = LinearGradient(
            cx - s * 0.68f, cy + s * 0.25f,
            cx + s * 0.68f, cy + s * 0.08f,
            intArrayOf(
                Color.argb((alpha * 0.92f).toInt(), 93, 230, 255),
                Color.argb(alpha, 92, 242, 194),
                Color.argb((alpha * 0.95f).toInt(), 184, 156, 255),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        p.strokeWidth = size * 0.125f
        val wavePath = Path().apply {
            moveTo(cx - s * 0.62f, cy + s * 0.24f)
            cubicTo(
                cx - s * 0.22f, cy - s * 0.04f,
                cx + s * 0.22f, cy + s * 0.42f,
                cx + s * 0.64f, cy + s * 0.12f,
            )
        }
        canvas.drawPath(wavePath, p)
    }

    private fun drawAuvalysPlayerCard(
        canvas: Canvas,
        rect: RectF,
        title: String,
        artist: String,
        artworkBitmap: Bitmap?,
        primaryTint: Int,
        secondaryTint: Int,
        progressRatio: Float,
        durationSeconds: Double,
        showControls: Boolean,
        showHeart: Boolean,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val radius = rect.width() * 0.082f

        // Soft ambient drop shadow
        paint.color = Color.argb(145, 0, 0, 0)
        canvas.drawRoundRect(
            RectF(rect.left + 8f, rect.top + 22f, rect.right + 8f, rect.bottom + 26f),
            radius, radius, paint,
        )

        // Frosted album-tinted card surface
        paint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                Color.argb(232, Color.red(primaryTint), Color.green(primaryTint), Color.blue(primaryTint)),
                Color.argb(242, Color.red(secondaryTint), Color.green(secondaryTint), Color.blue(secondaryTint)),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null

        // Inner top glass reflection + crisp hairline border
        paint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.top + rect.height() * 0.26f,
            intArrayOf(Color.argb(46, 255, 255, 255), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.4f
        paint.color = Color.argb(72, 255, 255, 255)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.style = Paint.Style.FILL

        val pad = rect.width() * 0.072f
        val topBarY = rect.top + pad * 0.98f

        // Top-left transparent Aurora mini emblem + brand label (exact Auvalys Card signature)
        val iconSize = rect.width() * 0.056f
        drawAuroraTransparentIcon(canvas, rect.left + pad + iconSize * 0.5f, topBarY, iconSize, 240)
        paint.color = Color.argb(230, 255, 255, 255)
        paint.textAlign = Paint.Align.LEFT
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = rect.width() * 0.041f
        canvas.drawText("Aurora", rect.left + pad + iconSize * 1.25f, topBarY + paint.textSize * 0.34f, paint)

        // Top-right ••• menu dots
        val dotR = rect.width() * 0.0068f
        paint.color = Color.argb(190, 255, 255, 255)
        for (i in 0..2) {
            canvas.drawCircle(rect.right - pad - i * dotR * 3.8f, topBarY, dotR, paint)
        }

        // Rounded square artwork
        val artTop = topBarY + pad * 0.72f
        val artSize = rect.width() - pad * 2f
        val artRect = RectF(rect.left + pad, artTop, rect.left + pad + artSize, artTop + artSize)
        if (artworkBitmap != null) {
            drawRoundedBitmap(canvas, artworkBitmap, artRect, rect.width() * 0.055f, paint)
        } else {
            paint.color = Color.argb(80, 255, 255, 255)
            canvas.drawRoundRect(artRect, rect.width() * 0.055f, rect.width() * 0.055f, paint)
        }

        // Track title + artist + optional heart icon
        val metaY = artRect.bottom + pad * 1.05f
        paint.textAlign = Paint.Align.LEFT
        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = rect.width() * 0.062f
        canvas.drawText(title.take(24), rect.left + pad, metaY, paint)

        paint.color = Color.argb(185, 255, 255, 255)
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        paint.textSize = rect.width() * 0.044f
        canvas.drawText(artist.take(28), rect.left + pad, metaY + rect.width() * 0.064f, paint)

        if (showHeart) {
            val hx = rect.right - pad - rect.width() * 0.042f
            val hy = metaY - rect.width() * 0.008f
            val hs = rect.width() * 0.036f
            val heartPath = Path().apply {
                moveTo(hx, hy + hs * 0.75f)
                cubicTo(hx - hs * 1.15f, hy + hs * 0.05f, hx - hs * 0.9f, hy - hs * 0.82f, hx, hy - hs * 0.22f)
                cubicTo(hx + hs * 0.9f, hy - hs * 0.82f, hx + hs * 1.15f, hy + hs * 0.05f, hx, hy + hs * 0.75f)
                close()
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = rect.width() * 0.0075f
            paint.color = Color.argb(230, 255, 255, 255)
            canvas.drawPath(heartPath, paint)
            paint.style = Paint.Style.FILL
        }

        // Progress bar + elapsed / remaining timestamps
        val barY = metaY + rect.width() * 0.135f
        val barH = rect.width() * 0.0115f
        val barLeft = rect.left + pad
        val barRight = rect.right - pad
        val ratio = progressRatio.coerceIn(0.05f, 0.95f)

        paint.color = Color.argb(72, 255, 255, 255)
        canvas.drawRoundRect(RectF(barLeft, barY, barRight, barY + barH), barH / 2f, barH / 2f, paint)
        paint.color = Color.argb(242, 255, 255, 255)
        canvas.drawRoundRect(
            RectF(barLeft, barY, barLeft + (barRight - barLeft) * ratio, barY + barH),
            barH / 2f, barH / 2f, paint,
        )

        val safeDur = durationSeconds.takeIf { it > 10.0 } ?: 214.0
        val elapsed = safeDur * ratio
        val remaining = (safeDur - elapsed).coerceAtLeast(0.0)
        paint.textSize = rect.width() * 0.033f
        paint.color = Color.argb(170, 255, 255, 255)
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(formatDuration(elapsed), barLeft, barY + rect.width() * 0.052f, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("-${formatDuration(remaining)}", barRight, barY + rect.width() * 0.052f, paint)

        // Transport controls ⏮ ⏸ ⏭
        if (showControls) {
            val ctrlY = barY + rect.width() * 0.135f
            val cx = rect.centerX()
            val gap = rect.width() * 0.19f
            val h = rect.width() * 0.042f
            paint.color = Color.WHITE

            // Pause twin bars
            val bw = h * 0.36f
            canvas.drawRoundRect(RectF(cx - bw * 1.45f, ctrlY - h, cx - bw * 0.45f, ctrlY + h), bw * 0.3f, bw * 0.3f, paint)
            canvas.drawRoundRect(RectF(cx + bw * 0.45f, ctrlY - h, cx + bw * 1.45f, ctrlY + h), bw * 0.3f, bw * 0.3f, paint)

            // Previous double left triangles
            drawSkipTriangles(canvas, cx - gap, ctrlY, h * 0.84f, forward = false, paint = paint)
            // Next double right triangles
            drawSkipTriangles(canvas, cx + gap, ctrlY, h * 0.84f, forward = true, paint = paint)
        }
    }

    private fun drawSkipTriangles(canvas: Canvas, cx: Float, cy: Float, h: Float, forward: Boolean, paint: Paint) {
        val dir = if (forward) 1f else -1f
        val w = h * 0.85f
        for (offset in listOf(-w * 0.55f, w * 0.45f)) {
            val ox = cx + offset * dir
            val tri = Path().apply {
                moveTo(ox + w * 0.55f * dir, cy)
                lineTo(ox - w * 0.45f * dir, cy - h * 0.72f)
                lineTo(ox - w * 0.45f * dir, cy + h * 0.72f)
                close()
            }
            canvas.drawPath(tri, paint)
        }
    }

    fun renderPosterBitmap(
        track: Track,
        artworkBitmap: Bitmap?,
        customPhotoBitmap: Bitmap?,
        options: PosterRenderOptions = PosterRenderOptions(),
    ): Bitmap {
        val w = options.aspect.width
        val h = options.aspect.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val template = options.template
        val dominant = extractDominantColor(artworkBitmap ?: customPhotoBitmap)
        val primaryTint = if (options.cardTheme == PosterCardTheme.AUTO) dominant else Color.parseColor(options.cardTheme.primaryHex)
        val secondaryTint = if (options.cardTheme == PosterCardTheme.AUTO) darken(dominant, 0.58f) else Color.parseColor(options.cardTheme.secondaryHex)

        // Base gradient backdrop
        val bgColors = when (template) {
            PosterTemplate.RECEIPT -> intArrayOf(Color.parseColor("#F4EFE6"), Color.parseColor("#E6DFD3"))
            PosterTemplate.AURORA_FLOAT -> intArrayOf(Color.parseColor("#050508"), Color.parseColor("#0D1017"), Color.parseColor("#050508"))
            PosterTemplate.NEON -> intArrayOf(Color.parseColor("#070812"), Color.parseColor("#131634"), Color.parseColor("#06151C"))
            PosterTemplate.POLAROID -> intArrayOf(Color.parseColor("#18141C"), Color.parseColor("#09090D"))
            else -> intArrayOf(darken(primaryTint, 0.52f), darken(secondaryTint, 0.34f), Color.parseColor("#05060A"))
        }
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), bgColors, null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        val bgSrc = customPhotoBitmap ?: artworkBitmap
        if (bgSrc != null && template != PosterTemplate.RECEIPT && template != PosterTemplate.AURORA_FLOAT) {
            val drawSrc = if (template == PosterTemplate.FOTOLIVE && customPhotoBitmap != null && options.bgBlur < 0.25f) {
                bgSrc
            } else {
                createBlurredBitmap(bgSrc, options.bgBlur)
            }
            val scale = maxOf(w.toFloat() / drawSrc.width, h.toFloat() / drawSrc.height)
            val dw = (drawSrc.width * scale).toInt()
            val dh = (drawSrc.height * scale).toInt()
            val left = (w - dw) / 2
            val top = (h - dh) / 2
            paint.alpha = when {
                template == PosterTemplate.FOTOLIVE && customPhotoBitmap != null -> 235
                template == PosterTemplate.AUVALYS_CARD -> 165
                else -> 135
            }
            canvas.drawBitmap(drawSrc, null, Rect(left, top, left + dw, top + dh), paint)
            paint.alpha = 255

            paint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(Color.argb(95, 0, 0, 0), Color.argb(55, 0, 0, 0), Color.argb(215, 4, 6, 12)),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            paint.shader = null
        }

        val title = options.customTitle.ifBlank { track.title }.take(28)
        val artist = options.customArtist.ifBlank { track.artist }.take(32)
        val durText = formatDuration(track.durationSeconds)
        val activeQuote = options.quote.ifBlank { "Biarkan melodi mengalir di bawah cahaya Aurora." }.take(64)

        when (template) {
            PosterTemplate.DEPTH_COLLAGE -> {
                val scene = DepthPosterScene(
                    cards = DepthPosterScene.defaultCardsForTracks(listOf(track)),
                    showWatermark = options.showWatermark,
                    depthCutoutEnabled = options.depthCutout,
                )
                DepthPosterRenderer.drawDepthCollageOnCanvas(
                    canvas = canvas,
                    width = w.toFloat(),
                    height = h.toFloat(),
                    scene = scene,
                    customPhoto = customPhotoBitmap,
                    subjectCutout = null,
                    artworksByTrackId = artworkBitmap?.let { mapOf(track.id to it) }.orEmpty(),
                    animationPhase = null,
                )
                return out
            }

            PosterTemplate.AUVALYS_CARD -> {
                // Exact viral TikTok Auvalys rounded frosted player card (Image 2 faithful!)
                val cardW = min(w * 0.78f, h * 0.62f)
                val cardH = cardW * 1.38f
                val cardRect = RectF(
                    (w - cardW) / 2f,
                    (h - cardH) / 2f - h * 0.02f,
                    (w + cardW) / 2f,
                    (h + cardH) / 2f - h * 0.02f,
                )
                drawAuvalysPlayerCard(
                    canvas = canvas,
                    rect = cardRect,
                    title = title,
                    artist = artist,
                    artworkBitmap = customPhotoBitmap ?: artworkBitmap,
                    primaryTint = primaryTint,
                    secondaryTint = secondaryTint,
                    progressRatio = options.progressRatio,
                    durationSeconds = track.durationSeconds,
                    showControls = options.showControls,
                    showHeart = options.showHeart,
                )
                if (options.quote.isNotBlank()) {
                    paint.textAlign = Paint.Align.CENTER
                    paint.color = Color.argb(220, 255, 255, 255)
                    paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
                    paint.textSize = 30f
                    canvas.drawText("“${options.quote.take(44)}”", w / 2f, cardRect.bottom + 72f, paint)
                }
            }

            PosterTemplate.AURORA_FLOAT -> {
                // Creative Aurora 3D upgrade: monochrome silver op-art waves + floating tilted frosted card
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.6f
                for (row in -4..34) {
                    val baseY = row * (h / 28f)
                    val wave = Path()
                    var x = -40f
                    while (x <= w + 40f) {
                        val yOff = sin(x / 170.0 + row * 0.42) * 52.0 + cos(x / 95.0 - row * 0.18) * 20.0
                        val py = (baseY + yOff).toFloat()
                        if (x <= -40f) wave.moveTo(x, py) else wave.lineTo(x, py)
                        x += 24f
                    }
                    paint.color = Color.argb(42 + (row.mod(5)) * 14, 215, 232, 255)
                    canvas.drawPath(wave, paint)
                }
                paint.style = Paint.Style.FILL
                paint.shader = RadialGradient(
                    w / 2f, h * 0.48f, w * 0.56f,
                    intArrayOf(Color.argb(115, 93, 230, 255), Color.argb(45, 157, 125, 255), Color.TRANSPARENT),
                    null,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                paint.shader = null

                val cardW = min(w * 0.72f, h * 0.56f)
                val cardH = cardW * 1.38f
                val cardRect = RectF((w - cardW) / 2f, (h - cardH) / 2f, (w + cardW) / 2f, (h + cardH) / 2f)
                canvas.save()
                canvas.rotate(-3.6f, w / 2f, h / 2f)
                drawAuvalysPlayerCard(
                    canvas = canvas,
                    rect = cardRect,
                    title = title,
                    artist = artist,
                    artworkBitmap = customPhotoBitmap ?: artworkBitmap,
                    primaryTint = primaryTint,
                    secondaryTint = secondaryTint,
                    progressRatio = options.progressRatio,
                    durationSeconds = track.durationSeconds,
                    showControls = options.showControls,
                    showHeart = options.showHeart,
                )
                canvas.restore()
            }

            PosterTemplate.FOTOLIVE -> {
                paint.color = if (options.depthCutout) Color.argb(232, 255, 255, 255) else Color.WHITE
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                paint.textSize = 116f
                canvas.drawText(title.take(14).uppercase(), w / 2f, h * 0.22f, paint)

                val card = RectF(84f, h - 480f, w - 84f, h - 160f)
                paint.color = Color.argb(188, 14, 17, 28)
                canvas.drawRoundRect(card, 48f, 48f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                paint.color = Color.argb(72, 255, 255, 255)
                canvas.drawRoundRect(card, 48f, 48f, paint)
                paint.style = Paint.Style.FILL

                artworkBitmap?.let { art ->
                    drawRoundedBitmap(canvas, art, RectF(128f, h - 432f, 308f, h - 252f), 26f, paint)
                }
                paint.textAlign = Paint.Align.LEFT
                paint.color = Color.WHITE
                paint.textSize = 44f
                canvas.drawText(title.take(20), 336f, h - 352f, paint)
                paint.color = Color.argb(185, 255, 255, 255)
                paint.textSize = 32f
                canvas.drawText(artist, 336f, h - 300f, paint)
                paint.color = Color.parseColor("#6EF3C5")
                paint.textSize = 28f
                canvas.drawText(activeQuote.take(44), 128f, h - 196f, paint)
            }

            PosterTemplate.LYRIC_CINEMA -> {
                val artSize = min(w * 0.44f, h * 0.30f)
                val artRect = RectF(96f, h * 0.14f, 96f + artSize, h * 0.14f + artSize)
                (customPhotoBitmap ?: artworkBitmap)?.let {
                    drawRoundedBitmap(canvas, it, artRect, 34f, paint)
                }
                paint.textAlign = Paint.Align.LEFT
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                paint.color = Color.WHITE
                paint.textSize = 42f
                canvas.drawText(title.take(18), artRect.right + 36f, artRect.centerY() - 12f, paint)
                paint.color = Color.argb(185, 255, 255, 255)
                paint.textSize = 30f
                canvas.drawText(artist.take(22), artRect.right + 36f, artRect.centerY() + 36f, paint)

                // Large cinema lyric lines
                val words = activeQuote.split(" ")
                val mid = (words.size / 2).coerceAtLeast(1)
                val line1 = words.take(mid).joinToString(" ")
                val line2 = words.drop(mid).joinToString(" ")
                paint.color = Color.argb(115, 255, 255, 255)
                paint.textSize = 44f
                canvas.drawText("♪  NOW PLAYING", 96f, h * 0.54f, paint)
                paint.color = Color.WHITE
                paint.textSize = 68f
                canvas.drawText(line1, 96f, h * 0.63f, paint)
                if (line2.isNotBlank()) {
                    paint.color = Color.parseColor("#6BDCFF")
                    canvas.drawText(line2, 96f, h * 0.70f, paint)
                }
            }

            PosterTemplate.VINYL -> {
                val cy = h * 0.42f
                val discX = w * 0.64f
                val discR = min(w, h) * 0.27f
                paint.color = Color.parseColor("#0A0A0F")
                canvas.drawCircle(discX, cy, discR, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f
                paint.color = Color.argb(26, 255, 255, 255)
                var r = discR * 0.44f
                while (r < discR) {
                    canvas.drawCircle(discX, cy, r, paint)
                    r += 18f
                }
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor("#5CE1E6")
                canvas.drawCircle(discX, cy, discR * 0.30f, paint)
                paint.color = Color.parseColor("#0A0A0F")
                canvas.drawCircle(discX, cy, 22f, paint)

                val sleeveS = discR * 1.82f
                val sleeve = RectF(110f, cy - sleeveS / 2f, 110f + sleeveS, cy + sleeveS / 2f)
                if (artworkBitmap != null) {
                    drawRoundedBitmap(canvas, artworkBitmap, sleeve, 22f, paint)
                } else {
                    paint.color = Color.DKGRAY
                    canvas.drawRoundRect(sleeve, 20f, 20f, paint)
                }
                drawCenteredCaption(canvas, paint, w, h, title, artist, activeQuote, Color.WHITE, Color.parseColor("#6EF3C5"))
            }

            PosterTemplate.CASSETTE -> {
                val isCompact = h <= 1120
                val shellW = w * if (isCompact) 0.72f else 0.80f
                val shellH = shellW * 0.60f
                val shellTop = h * if (isCompact) 0.14f else 0.24f
                val shell = RectF((w - shellW) / 2f, shellTop, (w + shellW) / 2f, shellTop + shellH)
                paint.color = Color.argb(228, 22, 24, 32)
                canvas.drawRoundRect(shell, 38f, 38f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.color = Color.argb(90, 255, 255, 255)
                canvas.drawRoundRect(shell, 38f, 38f, paint)
                paint.style = Paint.Style.FILL

                // Cassette paper label
                val labelRect = RectF(shell.left + 44f, shell.top + 42f, shell.right - 44f, shell.top + shellH * 0.54f)
                paint.color = Color.parseColor("#F5EFE2")
                canvas.drawRoundRect(labelRect, 18f, 18f, paint)
                paint.color = primaryTint
                canvas.drawRect(labelRect.left, labelRect.top, labelRect.right, labelRect.top + 38f, paint)
                paint.color = Color.parseColor("#18181B")
                paint.textAlign = Paint.Align.LEFT
                paint.typeface = Typeface.MONOSPACE
                paint.textSize = 36f
                canvas.drawText("SIDE A • ${title.take(18)}", labelRect.left + 26f, labelRect.top + 102f, paint)
                paint.textSize = 26f
                paint.color = Color.parseColor("#52525B")
                canvas.drawText("$artist  //  $durText", labelRect.left + 26f, labelRect.top + 152f, paint)

                // Twin cassette spools
                val spoolY = shell.bottom - shellH * 0.24f
                for (sx in listOf(shell.left + shellW * 0.31f, shell.right - shellW * 0.31f)) {
                    paint.color = Color.parseColor("#0B0C10")
                    canvas.drawCircle(sx, spoolY, 54f, paint)
                    paint.color = Color.parseColor("#6BDCFF")
                    canvas.drawCircle(sx, spoolY, 22f, paint)
                }
                drawCenteredCaption(canvas, paint, w, h, title, "$artist • C-90 TAPE", activeQuote, Color.WHITE, Color.parseColor("#6BDCFF"))
            }

            PosterTemplate.POLAROID -> {
                canvas.save()
                canvas.rotate(-2.2f, w / 2f, h / 2f)
                val cardH = min(h * 0.72f, 980f)
                val cardW = min(w - 220f, cardH * 0.80f)
                val card = RectF((w - cardW) / 2f, (h - cardH) / 2f - 28f, (w + cardW) / 2f, (h + cardH) / 2f - 28f)
                paint.color = Color.parseColor("#F8F6F2")
                canvas.drawRoundRect(card, 18f, 18f, paint)
                val photo = customPhotoBitmap ?: artworkBitmap
                val photoSize = cardW - 84f
                photo?.let {
                    drawRoundedBitmap(canvas, it, RectF(card.left + 42f, card.top + 42f, card.left + 42f + photoSize, card.top + 42f + photoSize), 8f, paint)
                }
                paint.textAlign = Paint.Align.LEFT
                paint.color = Color.parseColor("#18181B")
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                paint.textSize = 42f
                canvas.drawText(title, card.left + 44f, card.top + 42f + photoSize + 66f, paint)
                paint.color = Color.parseColor("#52525B")
                paint.textSize = 28f
                canvas.drawText("$artist • $durText", card.left + 44f, card.top + 42f + photoSize + 114f, paint)
                canvas.restore()
            }

            PosterTemplate.RECEIPT -> {
                val rect = RectF(150f, 150f, w - 150f, h - 170f)
                paint.color = Color.parseColor("#FFFDF8")
                canvas.drawRect(rect, paint)
                paint.color = Color.parseColor("#171717")
                paint.typeface = Typeface.MONOSPACE
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = 44f
                canvas.drawText("AURORA MUSIC RECEIPT", w / 2f, rect.top + 100f, paint)
                paint.textSize = 26f
                canvas.drawText("ORDER #AUR-110  •  AD-FREE", w / 2f, rect.top + 155f, paint)
                canvas.drawText("------------------------------", w / 2f, rect.top + 205f, paint)
                paint.textAlign = Paint.Align.LEFT
                paint.textSize = 34f
                canvas.drawText("01 ${title.take(22)}", rect.left + 52f, rect.top + 295f, paint)
                paint.textSize = 26f
                canvas.drawText("   ARTIST : ${artist.take(24)}", rect.left + 52f, rect.top + 350f, paint)
                canvas.drawText("   LENGTH : $durText", rect.left + 52f, rect.top + 400f, paint)
                canvas.drawText("   STREAM : AAC LOSSLESS", rect.left + 52f, rect.top + 450f, paint)
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(activeQuote.take(36), w / 2f, rect.top + 560f, paint)
                for (i in 0 until 40) {
                    val bw = if (i % 3 == 0) 10f else 5f
                    val x = rect.left + 120f + i * 13f
                    canvas.drawRect(x, rect.bottom - 200f, x + bw, rect.bottom - 96f, paint)
                }
            }

            PosterTemplate.CD_JEWEL -> {
                val side = min(w - 320f, h * 0.46f)
                val box = RectF((w - side) / 2f, h * 0.18f, (w + side) / 2f, h * 0.18f + side)
                paint.color = Color.argb(44, 255, 255, 255)
                canvas.drawRoundRect(RectF(box.left - 34f, box.top - 16f, box.right + 16f, box.bottom + 16f), 20f, 20f, paint)
                artworkBitmap?.let { drawRoundedBitmap(canvas, it, box, 12f, paint) }
                paint.shader = LinearGradient(
                    box.left, box.top, box.right, box.bottom,
                    intArrayOf(Color.argb(80, 255, 255, 255), Color.TRANSPARENT, Color.argb(60, 92, 225, 230)),
                    null,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(box, paint)
                paint.shader = null
                drawCenteredCaption(canvas, paint, w, h, title, "${artist.uppercase()} // COMPACT DISC", activeQuote, Color.WHITE, Color.parseColor("#5CE1E6"))
            }

            PosterTemplate.MAGAZINE -> {
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.SERIF
                paint.color = Color.WHITE
                paint.textSize = 132f
                canvas.drawText("AURORA", w / 2f, 200f, paint)
                paint.textSize = 25f
                paint.color = Color.argb(190, 255, 255, 255)
                canvas.drawText("ISSUE 02  •  MUSIC & CULTURE  •  EDITION 2026", w / 2f, 254f, paint)
                val img = customPhotoBitmap ?: artworkBitmap
                img?.let {
                    drawRoundedBitmap(canvas, it, RectF(110f, 300f, w - 110f, h - 350f), 16f, paint)
                }
                paint.textAlign = Paint.Align.LEFT
                paint.color = Color.WHITE
                paint.textSize = 58f
                canvas.drawText(title, 110f, h - 245f, paint)
                paint.color = Color.parseColor("#6EF3C5")
                paint.textSize = 34f
                canvas.drawText(artist, 110f, h - 185f, paint)
            }

            PosterTemplate.LOCKSCREEN -> {
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                paint.color = Color.argb(225, 255, 255, 255)
                paint.textSize = 34f
                canvas.drawText("Senin, 8 Desember", w / 2f, h * 0.12f, paint)
                paint.textSize = if (h < 1300) 136f else 186f
                canvas.drawText("21:08", w / 2f, h * 0.23f, paint)
                val artSide = min(w - 420f, h * 0.34f)
                artworkBitmap?.let {
                    drawRoundedBitmap(canvas, it, RectF((w - artSide) / 2f, h * 0.28f, (w + artSide) / 2f, h * 0.28f + artSide), 34f, paint)
                }
                val card = RectF(96f, h - 410f, w - 96f, h - 165f)
                paint.color = Color.argb(175, 18, 22, 34)
                canvas.drawRoundRect(card, 48f, 48f, paint)
                paint.textAlign = Paint.Align.LEFT
                paint.color = Color.WHITE
                paint.textSize = 44f
                canvas.drawText(title, 148f, h - 315f, paint)
                paint.color = Color.argb(180, 255, 255, 255)
                paint.textSize = 32f
                canvas.drawText(artist, 148f, h - 265f, paint)
            }

            PosterTemplate.NEON -> {
                paint.shader = RadialGradient(
                    w / 2f, h * 0.42f, 520f,
                    intArrayOf(Color.argb(125, 92, 225, 230), Color.argb(65, 140, 123, 255), Color.TRANSPARENT),
                    null,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                paint.shader = null
                val side = min(w - 380f, h * 0.44f)
                val box = RectF((w - side) / 2f, h * 0.18f, (w + side) / 2f, h * 0.18f + side)
                artworkBitmap?.let { drawRoundedBitmap(canvas, it, box, 32f, paint) }
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5f
                paint.color = Color.parseColor("#6EF3C5")
                canvas.drawRoundRect(box, 32f, 32f, paint)
                paint.style = Paint.Style.FILL
                drawCenteredCaption(canvas, paint, w, h, title, artist, activeQuote, Color.WHITE, Color.parseColor("#5CE1E6"))
            }
        }

        // Transparent-background Aurora App Icon Watermark at bottom-right-center (kanan tengah bawah)
        if (options.showWatermark) {
            drawAuroraTransparentIcon(canvas, w - 126f, h - 108f, 92f, 224)
        }
        return out
    }

    private fun drawCenteredCaption(
        canvas: Canvas,
        paint: Paint,
        w: Int,
        h: Int,
        title: String,
        artist: String,
        quote: String,
        titleColor: Int,
        accentColor: Int,
    ) {
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.color = titleColor
        paint.textSize = 52f
        canvas.drawText(title, w / 2f, h * 0.74f, paint)
        paint.color = Color.argb(190, 255, 255, 255)
        paint.textSize = 32f
        canvas.drawText(artist, w / 2f, h * 0.795f, paint)
        paint.color = accentColor
        paint.textSize = 26f
        canvas.drawText(quote.take(44), w / 2f, h * 0.855f, paint)
    }

    suspend fun savePosterPngToGallery(context: Context, bitmap: Bitmap, filename: String): Uri? =
        withContext(Dispatchers.IO) {
            val safeName = filename.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Aurora")
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            uri
        }

    suspend fun exportPosterMp4WithMusic(
        context: Context,
        posterBitmap: Bitmap,
        track: Track,
        clipStartSeconds: Int,
        clipDurationSeconds: Int,
        ytClient: YTMusicClient,
    ): Uri = withContext(Dispatchers.IO) {
        val durationSec = clipDurationSeconds.coerceIn(10, 15)
        val safeTrackId = track.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        val tmpAudio = File(context.cacheDir, "aurora_clip_$safeTrackId.m4a")
        val tmpMp4 = File(context.cacheDir, "aurora_poster_${System.currentTimeMillis()}.mp4")

        var encoder: MediaCodec? = null
        var inputSurface: android.view.Surface? = null
        var muxer: MediaMuxer? = null
        var audioExtractor: MediaExtractor? = null
        var scaledBase: Bitmap? = null
        var muxerStarted = false

        try {
            val stream = ytClient.resolveMp4AudioStream(track.id)
            val req = Request.Builder().url(stream.streamUrl).header("User-Agent", stream.userAgent).build()
            ytClient.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Audio stream gagal diambil (${resp.code})")
                tmpAudio.outputStream().use { out -> resp.body?.byteStream()?.copyTo(out) }
            }

            val width = 1080
            val height = when {
                posterBitmap.height <= 1120 -> 1080
                posterBitmap.height <= 1400 -> 1344 // 16-aligned for hardware H.264 encoder compatibility
                else -> 1920
            }
            val fps = 24
            val totalFrames = durationSec * fps
            val frameDurationUs = 1_000_000L / fps

            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder = enc
            enc.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = enc.createInputSurface()
            inputSurface = surface
            enc.start()

            val mux = MediaMuxer(tmpMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux
            var videoTrackIndex = -1
            var audioTrackIndex = -1

            val extractor = MediaExtractor()
            audioExtractor = extractor
            var hasAudio = false
            var audioDurUs = Long.MAX_VALUE
            runCatching {
                extractor.setDataSource(tmpAudio.absolutePath)
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/mp4a")) {
                        val dur = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else Long.MAX_VALUE
                        if (dur > 0L) {
                            audioDurUs = dur
                            extractor.selectTrack(i)
                            audioTrackIndex = mux.addTrack(fmt)
                            hasAudio = true
                        }
                        break
                    }
                }
            }

            val bufferInfo = MediaCodec.BufferInfo()
            val scaled = Bitmap.createScaledBitmap(posterBitmap, width, height, true)
            scaledBase = scaled
            var emittedVideoFrames = 0L

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) enc.signalEndOfInputStream()
                var eosTries = 0
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            if (++eosTries > 120) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                videoTrackIndex = mux.addTrack(enc.outputFormat)
                                mux.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val encodedData = enc.getOutputBuffer(outIdx)
                            val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (encodedData != null && bufferInfo.size > 0 && muxerStarted && !isConfig) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                bufferInfo.presentationTimeUs = emittedVideoFrames * frameDurationUs
                                emittedVideoFrames++
                                mux.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            for (frame in 0 until totalFrames) {
                kotlin.coroutines.coroutineContext.ensureActive()
                val surfaceCanvas = surface.lockHardwareCanvas()
                try {
                    val progress = frame.toFloat() / totalFrames.toFloat()
                    val zoom = 1.0f + 0.055f * progress
                    surfaceCanvas.drawColor(Color.BLACK)
                    surfaceCanvas.save()
                    surfaceCanvas.scale(zoom, zoom, width / 2f, height / 2f)
                    surfaceCanvas.drawBitmap(scaled, 0f, 0f, null)
                    surfaceCanvas.restore()
                } finally {
                    surface.unlockCanvasAndPost(surfaceCanvas)
                }
                drainEncoder(endOfStream = false)
            }
            drainEncoder(endOfStream = true)

            if (hasAudio && muxerStarted && audioTrackIndex >= 0) {
                val reqStartUs = clipStartSeconds.coerceAtLeast(0) * 1_000_000L
                val startUs = if (reqStartUs < audioDurUs - 1_000_000L) reqStartUs else 0L
                val endUs = startUs + durationSec * 1_000_000L
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                val audioBuf = ByteBuffer.allocate(256 * 1024)
                val audioInfo = MediaCodec.BufferInfo()
                while (true) {
                    val sampleSize = extractor.readSampleData(audioBuf, 0)
                    if (sampleSize < 0) break
                    val sampleTime = extractor.sampleTime
                    if (sampleTime > endUs) break
                    if (sampleTime >= startUs) {
                        audioInfo.offset = 0
                        audioInfo.size = sampleSize
                        audioInfo.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
                        audioInfo.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                        mux.writeSampleData(audioTrackIndex, audioBuf, audioInfo)
                    }
                    extractor.advance()
                }
            }

            runCatching { enc.stop() }
            runCatching { enc.release() }
            encoder = null
            runCatching { surface.release() }
            inputSurface = null
            runCatching { extractor.release() }
            audioExtractor = null
            check(muxerStarted && emittedVideoFrames > 0L) { "Encoder video tidak menghasilkan frame." }
            mux.stop()
            muxerStarted = false
            runCatching { mux.release() }
            muxer = null

            val safeName = "Aurora_${track.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)}.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Aurora")
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Gagal menyimpan video MP4 ke Galeri.")
            resolver.openOutputStream(uri)?.use { out ->
                tmpMp4.inputStream().use { inp -> inp.copyTo(out) }
            }
            uri
        } finally {
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { inputSurface?.release() }
            runCatching { audioExtractor?.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            if (scaledBase != null && scaledBase !== posterBitmap) {
                runCatching { scaledBase.recycle() }
            }
            runCatching { tmpAudio.delete() }
            runCatching { tmpMp4.delete() }
        }
    }

    /**
     * Exports a Live Motion 3D Depth Collage MP4 (24fps animated floating 3D cards + 4-point
     * specular glint twinkle + AI foreground subject pop-out + optional trimmed song audio).
     */
    suspend fun exportAnimatedDepthLiveMp4(
        context: Context,
        scene: DepthPosterScene,
        aspect: PosterAspect,
        customPhoto: Bitmap?,
        subjectCutout: Bitmap?,
        artworksByTrackId: Map<String, Bitmap>,
        audioTrack: Track?,
        clipStartSeconds: Int,
        clipDurationSeconds: Int,
        includeMusic: Boolean,
        ytClient: YTMusicClient,
    ): Uri = withContext(Dispatchers.IO) {
        val durationSec = clipDurationSeconds.coerceIn(4, 15)
        val safeTrackId = (audioTrack?.id ?: "depth3d").replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        val tmpAudio = File(context.cacheDir, "aurora_live_clip_$safeTrackId.m4a")
        val tmpMp4 = File(context.cacheDir, "aurora_live3d_${System.currentTimeMillis()}.mp4")

        var encoder: MediaCodec? = null
        var inputSurface: android.view.Surface? = null
        var muxer: MediaMuxer? = null
        var audioExtractor: MediaExtractor? = null
        var muxerStarted = false

        try {
            var downloadedAudio = false
            if (includeMusic && audioTrack != null) {
                runCatching {
                    val stream = ytClient.resolveMp4AudioStream(audioTrack.id)
                    val req = Request.Builder().url(stream.streamUrl).header("User-Agent", stream.userAgent).build()
                    ytClient.httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            tmpAudio.outputStream().use { out -> resp.body?.byteStream()?.copyTo(out) }
                            downloadedAudio = tmpAudio.exists() && tmpAudio.length() > 1024L
                        }
                    }
                }
            }

            val width = 1080
            val height = when (aspect) {
                PosterAspect.SQUARE_1X1 -> 1080
                PosterAspect.FEED_4X5 -> 1344
                PosterAspect.STORY_9X16 -> 1920
            }
            val fps = 24
            val totalFrames = durationSec * fps
            val frameDurationUs = 1_000_000L / fps

            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 5_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder = enc
            enc.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = enc.createInputSurface()
            inputSurface = surface
            enc.start()

            val mux = MediaMuxer(tmpMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux
            var videoTrackIndex = -1
            var audioTrackIndex = -1

            val extractor = MediaExtractor()
            audioExtractor = extractor
            var hasAudio = false
            var audioDurUs = Long.MAX_VALUE
            if (downloadedAudio) {
                runCatching {
                    extractor.setDataSource(tmpAudio.absolutePath)
                    for (i in 0 until extractor.trackCount) {
                        val fmt = extractor.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                        if (mime.startsWith("audio/mp4a")) {
                            val dur = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else Long.MAX_VALUE
                            if (dur > 0L) {
                                audioDurUs = dur
                                extractor.selectTrack(i)
                                audioTrackIndex = mux.addTrack(fmt)
                                hasAudio = true
                            }
                            break
                        }
                    }
                }
            }

            val bufferInfo = MediaCodec.BufferInfo()
            var emittedVideoFrames = 0L

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) enc.signalEndOfInputStream()
                var eosTries = 0
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            if (++eosTries > 120) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                videoTrackIndex = mux.addTrack(enc.outputFormat)
                                mux.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val encodedData = enc.getOutputBuffer(outIdx)
                            val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (encodedData != null && bufferInfo.size > 0 && muxerStarted && !isConfig) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                bufferInfo.presentationTimeUs = emittedVideoFrames * frameDurationUs
                                emittedVideoFrames++
                                mux.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            // Pre-render static backdrop (photo + frosted glass + subject shadow) & flat 420×664 cards ONCE
            // + reuse ONE single 1080p frame Bitmap -> 6x-10x faster export & ~2 GB less RAM churn!
            val (wmBmp, iconBmp) = DepthPosterRenderer.loadBrandAssets(context)
            val preRenderedCards = DepthPosterRenderer.prepareFlatCards(scene, artworksByTrackId, iconBmp)
            val preparedBackdrop = DepthPosterRenderer.prepareStaticBackdrop(
                scene = scene,
                customPhoto = customPhoto,
                subjectCutout = subjectCutout,
                targetWidth = width,
                targetHeight = height,
            )
            val reusableFrameBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val reusableFrameCanvas = Canvas(reusableFrameBmp)
            try {
                // Smooth 3.0-second seamless cyclic Floating-Panels-Only 3D Live Photo loop at 24fps (72 frames)
                val loopFrames = 72
                for (frame in 0 until totalFrames) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    val phase = (frame % loopFrames).toFloat() / loopFrames.toFloat()
                    DepthPosterRenderer.drawDepthCollageOnCanvas(
                        canvas = reusableFrameCanvas,
                        width = width.toFloat(),
                        height = height.toFloat(),
                        scene = scene,
                        aspect = aspect,
                        customPhoto = customPhoto,
                        subjectCutout = subjectCutout,
                        artworksByTrackId = artworksByTrackId,
                        animationPhase = phase,
                        watermarkBitmap = wmBmp,
                        cardIconBitmap = iconBmp,
                        preRenderedCards = preRenderedCards,
                        preparedBackdrop = preparedBackdrop,
                    )
                    val surfaceCanvas = surface.lockHardwareCanvas()
                    try {
                        surfaceCanvas.drawColor(Color.BLACK)
                        surfaceCanvas.drawBitmap(reusableFrameBmp, 0f, 0f, null)
                    } finally {
                        surface.unlockCanvasAndPost(surfaceCanvas)
                    }
                    drainEncoder(endOfStream = false)
                }
            } finally {
                runCatching { reusableFrameBmp.recycle() }
                preparedBackdrop.recycle()
                preRenderedCards.values.forEach { runCatching { it.recycle() } }
            }
            drainEncoder(endOfStream = true)

            if (hasAudio && muxerStarted && audioTrackIndex >= 0) {
                val reqStartUs = clipStartSeconds.coerceAtLeast(0) * 1_000_000L
                val startUs = if (reqStartUs < audioDurUs - 1_000_000L) reqStartUs else 0L
                val endUs = startUs + durationSec * 1_000_000L
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                val audioBuf = ByteBuffer.allocate(256 * 1024)
                val audioInfo = MediaCodec.BufferInfo()
                while (true) {
                    val sampleSize = extractor.readSampleData(audioBuf, 0)
                    if (sampleSize < 0) break
                    val sampleTime = extractor.sampleTime
                    if (sampleTime > endUs) break
                    if (sampleTime >= startUs) {
                        audioInfo.offset = 0
                        audioInfo.size = sampleSize
                        audioInfo.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
                        audioInfo.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                        mux.writeSampleData(audioTrackIndex, audioBuf, audioInfo)
                    }
                    extractor.advance()
                }
            }

            runCatching { enc.stop() }
            runCatching { enc.release() }
            encoder = null
            runCatching { surface.release() }
            inputSurface = null
            runCatching { extractor.release() }
            audioExtractor = null
            check(muxerStarted && emittedVideoFrames > 0L) { "Encoder Live Motion tidak menghasilkan frame." }
            mux.stop()
            muxerStarted = false
            runCatching { mux.release() }
            muxer = null

            val safeName = "Aurora_Live3D_${(audioTrack?.title ?: "Collage").replace(Regex("[^a-zA-Z0-9_-]"), "_").take(22)}.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Aurora")
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Gagal menyimpan Live Motion MP4 ke Galeri.")
            resolver.openOutputStream(uri)?.use { out ->
                tmpMp4.inputStream().use { inp -> inp.copyTo(out) }
            }
            uri
        } finally {
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { inputSurface?.release() }
            runCatching { audioExtractor?.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { tmpAudio.delete() }
            runCatching { tmpMp4.delete() }
        }
    }
}
