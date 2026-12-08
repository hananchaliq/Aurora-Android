package com.aurora.music.media

import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.aurora.music.model.DepthEmojiSticker
import com.aurora.music.model.DepthPosterCardItem
import com.aurora.music.model.DepthPosterScene
import com.aurora.music.model.PosterAspect
import com.aurora.music.model.formatDuration
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object DepthPosterRenderer {

    /**
     * Runs Google ML Kit Subject Segmentation on-device to isolate the foreground person/object
     * so it pops cleanly IN FRONT of the 1–5 floating 3D Liquid Glass music cards.
     */
    suspend fun segmentForegroundSubject(sourcePhoto: Bitmap): Bitmap? = withContext(Dispatchers.Default) {
        var scaled: Bitmap? = null
        val segmenter = runCatching {
            val opts = SubjectSegmenterOptions.Builder()
                .enableForegroundBitmap()
                .build()
            SubjectSegmentation.getClient(opts)
        }.getOrNull() ?: return@withContext null

        try {
            val maxDim = 1280
            val inputBmp = if (sourcePhoto.width > maxDim || sourcePhoto.height > maxDim) {
                val ratio = min(maxDim.toFloat() / sourcePhoto.width, maxDim.toFloat() / sourcePhoto.height)
                val nw = (sourcePhoto.width * ratio).toInt().coerceAtLeast(64)
                val nh = (sourcePhoto.height * ratio).toInt().coerceAtLeast(64)
                Bitmap.createScaledBitmap(sourcePhoto, nw, nh, true).also { scaled = it }
            } else {
                sourcePhoto
            }

            val inputImage = InputImage.fromBitmap(inputBmp, 0)
            val result = segmenter.process(inputImage).await()
            val fg = result.foregroundBitmap ?: return@withContext null
            if (!hasMeaningfulForeground(fg)) return@withContext null
            fg.copy(Bitmap.Config.ARGB_8888, false)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        } finally {
            runCatching { segmenter.close() }
            if (scaled != null && scaled !== sourcePhoto) {
                runCatching { scaled?.recycle() }
            }
        }
    }

    private fun hasMeaningfulForeground(bmp: Bitmap): Boolean {
        val stepX = (bmp.width / 24).coerceAtLeast(1)
        val stepY = (bmp.height / 24).coerceAtLeast(1)
        var opaque = 0
        var total = 0
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                total++
                if (Color.alpha(bmp.getPixel(x, y)) > 40) opaque++
                x += stepX
            }
            y += stepY
        }
        if (total == 0) return false
        val coverage = opaque.toFloat() / total.toFloat()
        return coverage in 0.02f..0.96f
    }

    private fun extractDominantTint(bmp: Bitmap?): Int {
        if (bmp == null) return Color.rgb(66, 56, 62)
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
        small.recycle()
        if (count <= 0L) return Color.rgb(66, 56, 62)
        val r = ((rSum / count).toInt() * 0.56f + 26f).toInt().coerceIn(32, 132)
        val g = ((gSum / count).toInt() * 0.56f + 24f).toInt().coerceIn(30, 126)
        val b = ((bSum / count).toInt() * 0.56f + 28f).toInt().coerceIn(34, 138)
        return Color.rgb(r, g, b)
    }

    private fun darken(color: Int, factor: Float): Int = Color.rgb(
        (Color.red(color) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) * factor).toInt().coerceIn(0, 255),
    )

    private fun computeCoverCropRect(srcW: Int, srcH: Int, dstW: Float, dstH: Float): Rect {
        val srcRatio = srcW.toFloat() / srcH.coerceAtLeast(1)
        val dstRatio = dstW / dstH.coerceAtLeast(1f)
        return if (srcRatio > dstRatio) {
            val cw = (srcH * dstRatio).toInt().coerceAtLeast(1)
            val left = (srcW - cw) / 2
            Rect(left, 0, left + cw, srcH)
        } else {
            val ch = (srcW / dstRatio).toInt().coerceAtLeast(1)
            val top = (srcH - ch) / 2
            Rect(0, top, srcW, top + ch)
        }
    }

    private fun drawCoverCroppedBitmap(canvas: Canvas, bmp: Bitmap, dst: RectF, paint: Paint) {
        val src = computeCoverCropRect(bmp.width, bmp.height, dst.width(), dst.height())
        canvas.drawBitmap(bmp, src, dst, paint)
    }

    private fun drawRoundedArtwork(canvas: Canvas, bmp: Bitmap, dst: RectF, radius: Float) {
        canvas.save()
        val path = Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) }
        canvas.clipPath(path)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        drawCoverCroppedBitmap(canvas, bmp, dst, p)
        canvas.restore()
    }

    /**
     * Renders the complete viral 3D Depth Pop-Out Collage onto an ARGB_8888 Bitmap.
     * Pass [animationPhase] in 0f..1f when exporting Live Motion MP4 or previewing Live Photo motion.
     */
    fun renderDepthCollageBitmap(
        scene: DepthPosterScene,
        aspect: PosterAspect,
        customPhoto: Bitmap?,
        subjectCutout: Bitmap?,
        artworksByTrackId: Map<String, Bitmap>,
        targetWidth: Int = aspect.width,
        targetHeight: Int = aspect.height,
        animationPhase: Float? = null,
    ): Bitmap {
        val out = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawDepthCollageOnCanvas(
            canvas = canvas,
            width = targetWidth.toFloat(),
            height = targetHeight.toFloat(),
            scene = scene,
            customPhoto = customPhoto,
            subjectCutout = subjectCutout,
            artworksByTrackId = artworksByTrackId,
            animationPhase = animationPhase,
        )
        return out
    }

    fun drawDepthCollageOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: DepthPosterScene,
        customPhoto: Bitmap?,
        subjectCutout: Bitmap?,
        artworksByTrackId: Map<String, Bitmap>,
        animationPhase: Float? = null,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val fullRect = RectF(0f, 0f, width, height)

        // 1) Base Photo or Monochrome Op-Art Wave Studio Backdrop
        if (customPhoto != null) {
            drawCoverCroppedBitmap(canvas, customPhoto, fullRect, paint)
            // Subtle edge vignette for contrast without dulling the user's photo
            paint.shader = RadialGradient(
                width * 0.5f, height * 0.48f, maxOf(width, height) * 0.68f,
                intArrayOf(Color.TRANSPARENT, Color.argb(110, 4, 6, 12)),
                floatArrayOf(0.55f, 1.0f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(fullRect, paint)
            paint.shader = null
        } else {
            drawStudioWaveBackdrop(canvas, width, height, animationPhase ?: 0f)
        }

        // 2) Back Emoji Stickers (behind cards & subject)
        scene.stickers.filter { !it.inFrontOfSubject }.forEachIndexed { idx, sticker ->
            drawEmojiSticker(canvas, width, height, sticker, animationPhase, idx)
        }

        // 3) Floating 3D-Tilted Liquid Glass Music Cards (1..5 songs)
        scene.cards.take(5).forEachIndexed { idx, card ->
            val artwork = artworksByTrackId[card.track.id]
            drawProjected3DCard(
                canvas = canvas,
                canvasW = width,
                canvasH = height,
                card = card,
                cardIndex = idx,
                artwork = artwork,
                liquidIntensity = scene.liquidIntensity,
                glintStrength = scene.glintStrength,
                animationPhase = animationPhase,
            )
        }

        // 4) AI Foreground Subject Pop-Out IN FRONT of the Floating Cards!
        if (customPhoto != null && subjectCutout != null && scene.depthCutoutEnabled) {
            // Soft depth drop-shadow behind the popped-out foreground subject
            if (scene.subjectShadow > 0.02f) {
                val shadowAlpha = (scene.subjectShadow.coerceIn(0f, 1f) * 150f).toInt()
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN)
                    alpha = shadowAlpha
                }
                val shiftY = height * 0.014f
                val shadowDst = RectF(-width * 0.004f, shiftY, width * 1.004f, height + shiftY)
                // Downscale shadow mask slightly for smooth natural feathering across all Android versions
                val sw = (subjectCutout.width / 8).coerceIn(32, 180)
                val sh = (subjectCutout.height / 8).coerceIn(32, 240)
                val softMask = Bitmap.createScaledBitmap(subjectCutout, sw, sh, true)
                drawCoverCroppedBitmap(canvas, softMask, shadowDst, shadowPaint)
                if (softMask !== subjectCutout) {
                    softMask.recycle()
                }
            }

            // Crisp foreground cutout aligned pixel-for-pixel over customPhoto
            val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            drawCoverCroppedBitmap(canvas, subjectCutout, fullRect, fgPaint)
        }

        // 5) Front Emoji Stickers (in front of subject!)
        scene.stickers.filter { it.inFrontOfSubject }.forEachIndexed { idx, sticker ->
            drawEmojiSticker(canvas, width, height, sticker, animationPhase, idx + 3)
        }

        // 6) Transparent Aurora App Icon Watermark (bottom-right-center)
        if (scene.showWatermark) {
            val wmSize = width * 0.082f
            PosterBitmapAndVideoExporter.drawAuroraTransparentIcon(
                canvas = canvas,
                cx = width - wmSize * 1.32f,
                cy = height - wmSize * 1.15f,
                size = wmSize,
                alpha = 224,
            )
        }
    }

    private fun drawStudioWaveBackdrop(canvas: Canvas, width: Float, height: Float, phase: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, width, height,
            intArrayOf(Color.parseColor("#08090C"), Color.parseColor("#11131B"), Color.parseColor("#07080B")),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width, height, paint)
        paint.shader = null

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width * 0.0024f
        val waveShift = phase * (2f * PI.toFloat())
        for (row in -3..30) {
            val baseY = row * (height / 26f)
            val path = Path()
            var x = -width * 0.04f
            val step = width * 0.03f
            while (x <= width * 1.04f) {
                val yOff = sin((x / (width * 0.16f)) + row * 0.42f + waveShift) * (height * 0.025f) +
                    cos((x / (width * 0.09f)) - row * 0.20f) * (height * 0.011f)
                val py = baseY + yOff
                if (x <= -width * 0.04f) path.moveTo(x, py) else path.lineTo(x, py)
                x += step
            }
            paint.color = Color.argb(30 + (row.mod(5)) * 10, 224, 232, 245)
            canvas.drawPath(path, paint)
        }
    }

    private fun drawProjected3DCard(
        canvas: Canvas,
        canvasW: Float,
        canvasH: Float,
        card: DepthPosterCardItem,
        cardIndex: Int,
        artwork: Bitmap?,
        liquidIntensity: Float,
        glintStrength: Float,
        animationPhase: Float?,
    ) {
        val baseCardW = min(canvasW * 0.43f, canvasH * 0.28f) * card.scale.coerceIn(0.55f, 1.45f)
        val baseCardH = baseCardW * 1.38f

        // Render ultra-crisp flat liquid glass card first (cached width capped cleanly for smooth speed)
        val bmpW = baseCardW.toInt().coerceIn(180, 560)
        val bmpH = baseCardH.toInt().coerceIn(248, 774)
        val cardBitmap = renderFlatLiquidGlassCard(
            width = bmpW,
            height = bmpH,
            card = card,
            artwork = artwork,
            liquidIntensity = liquidIntensity,
        )

        val phase = animationPhase ?: 0f
        val theta = phase * 2f * PI.toFloat() + cardIndex * 1.35f
        val floatDy = if (animationPhase != null) sin(theta) * (canvasH * 0.0085f) else 0f
        val floatTiltY = if (animationPhase != null) cos(theta) * 3.8f else 0f
        val floatTiltX = if (animationPhase != null) sin(theta * 0.5f) * 2.2f else 0f

        val cx = card.x.coerceIn(0.10f, 0.90f) * canvasW
        val cy = card.y.coerceIn(0.10f, 0.90f) * canvasH + floatDy

        // Build hardware 3D perspective matrix via android.graphics.Camera (zero strip artifacts!)
        val camera = Camera()
        val matrix3D = Matrix()
        camera.save()
        camera.setLocation(0f, 0f, -20f)
        camera.rotateX((card.tiltX + floatTiltX).coerceIn(-38f, 38f))
        camera.rotateY((card.tiltY + floatTiltY).coerceIn(-42f, 42f))
        camera.rotateZ(-card.rotateZ)
        camera.getMatrix(matrix3D)
        camera.restore()

        val scaleX = baseCardW / bmpW.toFloat()
        val scaleY = baseCardH / bmpH.toFloat()
        matrix3D.preScale(scaleX, scaleY)
        matrix3D.preTranslate(-bmpW / 2f, -bmpH / 2f)
        matrix3D.postTranslate(cx, cy)

        // 1) Soft ambient 3D shadow directly beneath projected card
        canvas.save()
        val shadowMatrix = Matrix(matrix3D)
        shadowMatrix.postTranslate(baseCardW * 0.025f, baseCardH * 0.036f)
        canvas.concat(shadowMatrix)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(118, 0, 0, 0)
        }
        val cornerR = bmpW * 0.088f
        canvas.drawRoundRect(RectF(0f, 0f, bmpW.toFloat(), bmpH.toFloat()), cornerR, cornerR, shadowPaint)
        canvas.restore()

        // 2) Draw 3D-tilted Liquid Glass music card
        canvas.save()
        canvas.concat(matrix3D)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(cardBitmap, 0f, 0f, cardPaint)
        canvas.restore()

        // 3) 4-Point Specular Star Glint anchored cleanly to top-left projected corner
        if (glintStrength > 0.05f) {
            val glintLocal = floatArrayOf(bmpW * 0.07f, bmpH * 0.06f)
            matrix3D.mapPoints(glintLocal)
            val pulse = if (animationPhase != null) 0.78f + 0.28f * sin(theta + 0.8f) else 1.0f
            drawFourPointGlint(
                canvas = canvas,
                cx = glintLocal[0],
                cy = glintLocal[1],
                radius = baseCardW * 0.145f * glintStrength.coerceIn(0.2f, 1.2f) * pulse,
                alpha = (235 * glintStrength.coerceIn(0f, 1f) * pulse.coerceIn(0.5f, 1f)).toInt().coerceIn(0, 255),
            )
        }

        cardBitmap.recycle()
    }

    private fun renderFlatLiquidGlassCard(
        width: Int,
        height: Int,
        card: DepthPosterCardItem,
        artwork: Bitmap?,
        liquidIntensity: Float,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val w = width.toFloat()
        val h = height.toFloat()
        val rect = RectF(1.5f, 1.5f, w - 1.5f, h - 1.5f)
        val radius = w * 0.088f

        val dominant = extractDominantTint(artwork)
        val deep = darken(dominant, 0.56f)
        val glass = liquidIntensity.coerceIn(0f, 1f)
        val alphaTop = (238 - glass * 54).toInt().coerceIn(168, 242)
        val alphaBot = (246 - glass * 42).toInt().coerceIn(186, 248)

        // Frosted cover-tinted translucent surface
        paint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                Color.argb(alphaTop, Color.red(dominant), Color.green(dominant), Color.blue(dominant)),
                Color.argb(alphaBot, Color.red(deep), Color.green(deep), Color.blue(deep)),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null

        // Glossy diagonal liquid glass reflection sweep
        paint.shader = LinearGradient(
            0f, 0f, w * 0.85f, h * 0.45f,
            intArrayOf(
                Color.argb((26 + glass * 46).toInt().coerceIn(10, 80), 255, 255, 255),
                Color.argb((12 + glass * 16).toInt(), 255, 255, 255),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null

        // Crisp liquid glass rim bevel
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (w * 0.0065f).coerceAtLeast(1.8f)
        paint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                Color.argb((110 + glass * 95).toInt().coerceIn(80, 215), 255, 255, 255),
                Color.argb(56, 255, 255, 255),
                Color.argb((75 + glass * 55).toInt().coerceIn(60, 150), 255, 255, 255),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null
        paint.style = Paint.Style.FILL

        val pad = w * 0.072f
        val topBarY = pad * 0.96f

        // Header: Aurora emblem + "Aurora" + •••
        val iconSize = w * 0.056f
        PosterBitmapAndVideoExporter.drawAuroraTransparentIcon(canvas, pad + iconSize * 0.5f, topBarY, iconSize, 240)
        paint.color = Color.argb(235, 255, 255, 255)
        paint.textAlign = Paint.Align.LEFT
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = w * 0.042f
        canvas.drawText("Aurora", pad + iconSize * 1.24f, topBarY + paint.textSize * 0.34f, paint)

        val dotR = w * 0.0072f
        paint.color = Color.argb(190, 255, 255, 255)
        for (i in 0..2) {
            canvas.drawCircle(w - pad - i * dotR * 3.8f, topBarY, dotR, paint)
        }

        // Rounded square cover art
        val artTop = topBarY + pad * 0.72f
        val artSide = w - pad * 2f
        val artRect = RectF(pad, artTop, pad + artSide, artTop + artSide)
        val artRadius = w * 0.058f
        if (artwork != null) {
            drawRoundedArtwork(canvas, artwork, artRect, artRadius)
        } else {
            paint.color = Color.argb(55, 255, 255, 255)
            canvas.drawRoundRect(artRect, artRadius, artRadius, paint)
        }

        // Title + Artist + Heart
        val metaY = artRect.bottom + pad * 1.02f
        paint.textAlign = Paint.Align.LEFT
        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = w * 0.062f
        canvas.drawText(ellipsize(card.track.title, 20), pad, metaY, paint)

        paint.color = Color.argb(185, 255, 255, 255)
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        paint.textSize = w * 0.044f
        canvas.drawText(ellipsize(card.track.artist, 24), pad, metaY + w * 0.062f, paint)

        // Heart icon
        val hx = w - pad - w * 0.040f
        val hy = metaY - w * 0.008f
        val hs = w * 0.036f
        val heartPath = Path().apply {
            moveTo(hx, hy + hs * 0.75f)
            cubicTo(hx - hs * 1.15f, hy + hs * 0.05f, hx - hs * 0.90f, hy - hs * 0.82f, hx, hy - hs * 0.22f)
            cubicTo(hx + hs * 0.90f, hy - hs * 0.82f, hx + hs * 1.15f, hy + hs * 0.05f, hx, hy + hs * 0.75f)
            close()
        }
        if (card.liked) {
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#FA2D55")
            canvas.drawPath(heartPath, paint)
        } else {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = w * 0.008f
            paint.color = Color.argb(230, 255, 255, 255)
            canvas.drawPath(heartPath, paint)
            paint.style = Paint.Style.FILL
        }

        // Clean matte pure-white progress scrubber + dot + timestamps (ZERO neon glow!)
        val barY = metaY + w * 0.125f
        val barH = (w * 0.012f).coerceAtLeast(2.2f)
        val barL = pad
        val barR = w - pad
        val ratio = card.progress.coerceIn(0.08f, 0.92f)
        val fillX = barL + (barR - barL) * ratio

        paint.color = Color.argb(66, 255, 255, 255)
        canvas.drawRoundRect(RectF(barL, barY, barR, barY + barH), barH / 2f, barH / 2f, paint)
        paint.color = Color.WHITE
        canvas.drawRoundRect(RectF(barL, barY, fillX, barY + barH), barH / 2f, barH / 2f, paint)
        canvas.drawCircle(fillX, barY + barH / 2f, barH * 1.35f, paint)

        val safeDur = card.track.durationSeconds.takeIf { it > 10.0 } ?: 214.0
        val elapsed = safeDur * ratio
        val remaining = (safeDur - elapsed).coerceAtLeast(0.0)
        paint.textSize = w * 0.033f
        paint.color = Color.argb(175, 255, 255, 255)
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(formatDuration(elapsed), barL, barY + w * 0.050f, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("-${formatDuration(remaining)}", barR, barY + w * 0.050f, paint)

        // Transport Controls << || >>
        val ctrlY = barY + w * 0.120f
        val cx = w * 0.5f
        val gap = w * 0.19f
        val ch = w * 0.039f
        paint.color = Color.WHITE
        val bw = ch * 0.36f
        canvas.drawRoundRect(RectF(cx - bw * 1.45f, ctrlY - ch, cx - bw * 0.45f, ctrlY + ch), bw * 0.3f, bw * 0.3f, paint)
        canvas.drawRoundRect(RectF(cx + bw * 0.45f, ctrlY - ch, cx + bw * 1.45f, ctrlY + ch), bw * 0.3f, bw * 0.3f, paint)
        drawDoubleTriangles(canvas, cx - gap, ctrlY, ch * 0.84f, forward = false, paint = paint)
        drawDoubleTriangles(canvas, cx + gap, ctrlY, ch * 0.84f, forward = true, paint = paint)

        // Subtle bottom volume bar (exact viral TikTok card silhouette!)
        val volY = ctrlY + w * 0.072f
        val volH = (w * 0.0085f).coerceAtLeast(1.8f)
        val volL = pad + w * 0.09f
        val volR = w - pad - w * 0.09f
        paint.color = Color.argb(56, 255, 255, 255)
        canvas.drawRoundRect(RectF(volL, volY, volR, volY + volH), volH / 2f, volH / 2f, paint)
        paint.color = Color.argb(200, 255, 255, 255)
        canvas.drawRoundRect(RectF(volL, volY, volL + (volR - volL) * 0.68f, volY + volH), volH / 2f, volH / 2f, paint)

        return bmp
    }

    private fun drawDoubleTriangles(canvas: Canvas, cx: Float, cy: Float, h: Float, forward: Boolean, paint: Paint) {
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

    /**
     * Signature 4-point specular star glint at card corner (exact match to viral reference).
     */
    private fun drawFourPointGlint(canvas: Canvas, cx: Float, cy: Float, radius: Float, alpha: Int) {
        if (radius <= 2f || alpha <= 5) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Soft specular core bloom
        p.shader = RadialGradient(
            cx, cy, radius * 0.42f,
            intArrayOf(Color.argb(alpha, 255, 255, 255), Color.argb(alpha / 3, 255, 255, 255), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius * 0.42f, p)
        p.shader = null

        // Crisp 4-point star diamond flare
        val inner = radius * 0.12f
        val star = Path().apply {
            moveTo(cx, cy - radius)
            quadTo(cx, cy - inner, cx + inner, cy - inner)
            quadTo(cx + inner, cy, cx + radius, cy)
            quadTo(cx + inner, cy, cx + inner, cy + inner)
            quadTo(cx, cy + inner, cx, cy + radius)
            quadTo(cx, cy + inner, cx - inner, cy + inner)
            quadTo(cx - inner, cy, cx - radius, cy)
            quadTo(cx - inner, cy, cx - inner, cy - inner)
            quadTo(cx, cy - inner, cx, cy - radius)
            close()
        }
        p.color = Color.argb(alpha, 255, 255, 255)
        canvas.drawPath(star, p)
    }

    private fun drawEmojiSticker(
        canvas: Canvas,
        width: Float,
        height: Float,
        sticker: DepthEmojiSticker,
        animationPhase: Float?,
        index: Int,
    ) {
        val phase = animationPhase ?: 0f
        val bob = if (animationPhase != null) sin(phase * 2f * PI.toFloat() + index * 1.1f) * (height * 0.007f) else 0f
        val x = sticker.x.coerceIn(0.06f, 0.94f) * width
        val y = sticker.y.coerceIn(0.06f, 0.94f) * height + bob
        val sizePx = (width * 0.095f * sticker.scale.coerceIn(0.5f, 2.2f))

        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(sticker.rotation)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = sizePx
            setShadowLayer(sizePx * 0.14f, 0f, sizePx * 0.07f, Color.argb(125, 0, 0, 0))
        }
        val fm = p.fontMetrics
        val baseline = -(fm.ascent + fm.descent) / 2f
        canvas.drawText(sticker.emoji, 0f, baseline, p)
        canvas.restore()
    }

    private fun ellipsize(text: String, maxChars: Int): String {
        val trimmed = text.trim()
        return if (trimmed.length <= maxChars) trimmed else trimmed.take(maxChars - 1) + "…"
    }
}
