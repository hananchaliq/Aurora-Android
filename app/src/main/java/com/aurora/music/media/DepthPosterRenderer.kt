package com.aurora.music.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.aurora.music.R
import com.aurora.music.model.DepthEmojiSticker
import com.aurora.music.model.DepthPosterCardItem
import com.aurora.music.model.DepthPosterScene
import com.aurora.music.model.PosterAspect
import com.aurora.music.model.PosterCardTheme
import com.aurora.music.model.formatDuration
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Exact 1:1 Android Port of iOS `DepthPosterCoreRenderer.swift` + Cinema ML Kit Matte Refiner:
 * - EXIF orientation normalization BEFORE ML Kit segmentation (pixel-exact alignment on every camera!)
 * - 3-Stage Cinema Alpha Matte Refiner on ML Kit `foregroundConfidenceMask` (halo choke + 5-tap Gaussian feather + S-curve)
 * - Genuine translucent frosted backdrop blur refracting real sky/clouds INSIDE every 3D-tilted card!
 * - Canonical 420×664 Flagship Spotify-grade Liquid Glass Music Card (real `aurora_card_icon.png`, LOSSLESS pill,
 *   emerald ✓ liked pill, Shuffle + |◄ + White Circle Pause + ►| + Repeat, Aurora Spatial Audio footer)
 * - Photographic Anamorphic Optical Lens Flare (razor-thin tapered needles + airy mist core in SCREEN blend — ZERO Gemini star!)
 * - Spatial 3D Live Photo Parallax (background zoom/drift + floating 3D cards + counter-parallax foreground subject!)
 * - Real Glossy Transparent+Fog `aurora_watermark.png` at TOP-CENTER (clamped for 9:16, 4:5, 1:1)
 */
data class SegmentationOutcome(
    val bitmap: Bitmap?,
    val engineName: String,
    val detailMessage: String? = null,
)

object DepthPosterRenderer {

    private const val CARD_W = 420
    private const val CARD_H = 664
    private const val CARD_CORNER_R = 44f
    private val SPOTIFY_EMERALD = Color.rgb(30, 215, 96)

    @Volatile
    private var cachedWatermark: Bitmap? = null

    @Volatile
    private var cachedCardIcon: Bitmap? = null

    private val canonicalCardMask: Bitmap by lazy {
        Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888).also { bmp ->
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            c.drawRoundRect(RectF(2f, 2f, CARD_W - 2f, CARD_H - 2f), CARD_CORNER_R, CARD_CORNER_R, p)
        }
    }

    fun loadBrandAssets(context: Context): Pair<Bitmap?, Bitmap?> {
        val wm = cachedWatermark ?: BitmapFactory.decodeResource(context.resources, R.drawable.aurora_watermark)
            ?.also { cachedWatermark = it }
        val icon = cachedCardIcon ?: BitmapFactory.decodeResource(context.resources, R.drawable.aurora_card_icon)
            ?.also { cachedCardIcon = it }
        return wm to icon
    }

    /**
     * Decodes a gallery photo URI with strict EXIF orientation normalization & max edge clamping
     * so background & ML Kit cutout ALWAYS match pixel-for-pixel.
     */
    suspend fun loadNormalizedPhotoFromUri(
        context: Context,
        uri: Uri,
        maxDim: Int = 1920,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return@withContext null

        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.postRotate(90f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.postRotate(270f)
                m.postScale(-1f, 1f)
            }
        }

        val maxSide = max(decoded.width, decoded.height)
        if (maxSide > maxDim) {
            val scale = maxDim.toFloat() / maxSide.toFloat()
            m.postScale(scale, scale)
        }

        if (m.isIdentity) return@withContext decoded
        val oriented = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
        if (oriented !== decoded) decoded.recycle()
        oriented
    }

    /**
     * Proactively triggers Google Play Services dynamic download of the Subject Segmentation model
     * on sideloaded APKs so Tier-1 multi-object AI cutout is ready immediately when the user opens Poster Studio.
     */
    suspend fun ensureAiSubjectModelRequested(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            val opts = SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .enableForegroundBitmap()
                .build()
            val client = SubjectSegmentation.getClient(opts)
            try {
                val installer = ModuleInstall.getClient(context.applicationContext)
                val avail = installer.areModulesAvailable(client).await()
                if (!avail.areModulesAvailable()) {
                    val req = ModuleInstallRequest.newBuilder().addApi(client).build()
                    installer.installModules(req).await()
                }
            } finally {
                runCatching { client.close() }
            }
        }
    }

    /**
     * 2-Tier Cinema On-Device AI Subject Segmentation (mirrors iOS 2-Stage Apple Vision pipeline!):
     * - Tier 1: Google ML Kit Subject Segmentation (segments ANY person, object, pet, car!) with explicit
     *           `ModuleInstallClient` support for sideloaded APKs + 3-Stage Cinema Alpha Matte Refiner.
     * - Tier 2: Bundled Offline ML Kit Portrait/Person Segmentation (`segmentation-selfie:16.0.0-beta6`,
     *           100% bundled inside the APK!) — works INSTANTLY offline on EVERY Android device even if
     *           Play Services is still downloading Tier 1 or unavailable!
     */
    suspend fun segmentForegroundSubject(
        context: Context,
        sourcePhoto: Bitmap,
        onStatus: ((String) -> Unit)? = null,
    ): SegmentationOutcome = withContext(Dispatchers.Default) {
        var scaled: Bitmap? = null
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

            // Tier 1: Play Services Any-Subject Segmentation (check/install module cleanly on sideloaded APK)
            onStatus?.invoke("AI memisahkan subjek & latar (Cinema Matte)...")
            val tier1 = trySubjectSegmenter(context, inputBmp, onStatus)
            if (tier1 != null) {
                return@withContext SegmentationOutcome(
                    bitmap = tier1,
                    engineName = "ML Kit Subject AI",
                    detailMessage = "AI Subjek Timbul aktif • Objek tengah tampil di depan kartu",
                )
            }

            // Tier 2: Instant Bundled Offline Portrait/Person Segmentation (ZERO download wait!)
            onStatus?.invoke("Menjalankan AI Portrait on-device (offline)...")
            val tier2 = tryBundledSelfieSegmenter(inputBmp)
            if (tier2 != null) {
                return@withContext SegmentationOutcome(
                    bitmap = tier2,
                    engineName = "ML Kit Portrait AI",
                    detailMessage = "AI Subjek Timbul aktif (Offline) • Subjek tampil di depan kartu",
                )
            }

            SegmentationOutcome(
                bitmap = null,
                engineName = "None",
                detailMessage = "Subjek belum terdeteksi • Pilih foto dengan orang/objek yang jelas di tengah",
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            SegmentationOutcome(
                bitmap = null,
                engineName = "Error",
                detailMessage = "AI pemisah subjek gagal: ${e.localizedMessage ?: "coba ulangi"}",
            )
        } finally {
            if (scaled != null && scaled !== sourcePhoto) {
                runCatching { scaled?.recycle() }
            }
        }
    }

    private suspend fun trySubjectSegmenter(
        context: Context,
        inputBmp: Bitmap,
        onStatus: ((String) -> Unit)?,
    ): Bitmap? {
        val segmenter = runCatching {
            val opts = SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .enableForegroundBitmap()
                .build()
            SubjectSegmentation.getClient(opts)
        }.getOrNull() ?: return null

        return try {
            val installer = runCatching { ModuleInstall.getClient(context.applicationContext) }.getOrNull()
            val moduleReady = runCatching {
                installer?.areModulesAvailable(segmenter)?.await()?.areModulesAvailable() == true
            }.getOrDefault(false)

            if (!moduleReady && installer != null) {
                // Trigger background install for future runs, wait briefly (3.5s) then fall back to instant Tier 2
                onStatus?.invoke("Menyiapkan model AI Subjek...")
                runCatching {
                    val req = ModuleInstallRequest.newBuilder().addApi(segmenter).build()
                    withTimeoutOrNull(3_500L) {
                        installer.installModules(req).await()
                    }
                }
                val nowReady = runCatching {
                    installer.areModulesAvailable(segmenter).await().areModulesAvailable()
                }.getOrDefault(false)
                if (!nowReady) return null
            }

            val inputImage = InputImage.fromBitmap(inputBmp, 0)
            val result = withTimeoutOrNull(9_000L) { segmenter.process(inputImage).await() } ?: return null

            val confMask = result.foregroundConfidenceMask
            if (confMask != null && confMask.capacity() >= inputBmp.width * inputBmp.height) {
                confMask.rewind()
                val w = inputBmp.width
                val h = inputBmp.height
                val raw = FloatArray(w * h)
                confMask.get(raw)
                val refined = refineConfidenceMatteAndComposite(inputBmp, raw, w, h)
                if (hasMeaningfulForeground(refined)) {
                    return refined
                }
                refined.recycle()
            }

            val fg = result.foregroundBitmap ?: return null
            if (!hasMeaningfulForeground(fg)) return null
            fg.copy(Bitmap.Config.ARGB_8888, false)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        } finally {
            runCatching { segmenter.close() }
        }
    }

    private suspend fun tryBundledSelfieSegmenter(inputBmp: Bitmap): Bitmap? {
        val segmenter = runCatching {
            val opts = SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .build()
            Segmentation.getClient(opts)
        }.getOrNull() ?: return null

        return try {
            val inputImage = InputImage.fromBitmap(inputBmp, 0)
            val mask = withTimeoutOrNull(9_000L) { segmenter.process(inputImage).await() } ?: return null
            val mw = mask.width
            val mh = mask.height
            if (mw <= 0 || mh <= 0) return null

            val buf = mask.buffer
            buf.rewind()
            val total = mw * mh
            if (buf.remaining() < total * 4) return null
            val raw = FloatArray(total)
            for (i in 0 until total) {
                raw[i] = buf.float
            }

            val alignedBmp = if (mw == inputBmp.width && mh == inputBmp.height) {
                inputBmp
            } else {
                Bitmap.createScaledBitmap(inputBmp, mw, mh, true)
            }
            val refined = try {
                refineConfidenceMatteAndComposite(alignedBmp, raw, mw, mh)
            } finally {
                if (alignedBmp !== inputBmp) alignedBmp.recycle()
            }
            if (hasMeaningfulForeground(refined)) {
                refined
            } else {
                refined.recycle()
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        } finally {
            runCatching { segmenter.close() }
        }
    }

    private fun refineConfidenceMatteAndComposite(
        src: Bitmap,
        raw: FloatArray,
        w: Int,
        h: Int,
    ): Bitmap {
        val n = w * h
        val choked = FloatArray(n)
        // Pass 1: Subtle inward halo choke (strips bright cyan/sky fringe along dark hair & shoulders)
        for (y in 0 until h) {
            val rowOff = y * w
            val yUp = if (y > 0) (y - 1) * w else rowOff
            val yDn = if (y + 1 < h) (y + 1) * w else rowOff
            for (x in 0 until w) {
                val idx = rowOff + x
                val c = raw[idx]
                if (c <= 0.02f || c >= 0.99f) {
                    choked[idx] = c
                    continue
                }
                val xl = if (x > 0) x - 1 else x
                val xr = if (x + 1 < w) x + 1 else x
                var minV = c
                val n1 = raw[yUp + x]
                val n2 = raw[yDn + x]
                val n3 = raw[rowOff + xl]
                val n4 = raw[rowOff + xr]
                if (n1 < minV) minV = n1
                if (n2 < minV) minV = n2
                if (n3 < minV) minV = n3
                if (n4 < minV) minV = n4
                choked[idx] = minV * 0.58f + c * 0.42f
            }
        }

        // Pass 2: Separable 5-tap Gaussian edge feather (Horizontal -> Vertical)
        val tmp = FloatArray(n)
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                val x0 = (x - 2).coerceAtLeast(0)
                val x1 = (x - 1).coerceAtLeast(0)
                val x3 = (x + 1).coerceAtMost(w - 1)
                val x4 = (x + 2).coerceAtMost(w - 1)
                tmp[rowOff + x] =
                    choked[rowOff + x0] * 0.06f +
                    choked[rowOff + x1] * 0.24f +
                    choked[rowOff + x] * 0.40f +
                    choked[rowOff + x3] * 0.24f +
                    choked[rowOff + x4] * 0.06f
            }
        }

        val pixels = IntArray(n)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        // Pass 3: Vertical Gaussian + Smooth Hermite S-curve contrast into ARGB_8888
        for (y in 0 until h) {
            val r0 = (y - 2).coerceAtLeast(0) * w
            val r1 = (y - 1).coerceAtLeast(0) * w
            val r2 = y * w
            val r3 = (y + 1).coerceAtMost(h - 1) * w
            val r4 = (y + 2).coerceAtMost(h - 1) * w
            for (x in 0 until w) {
                val v = tmp[r0 + x] * 0.06f +
                    tmp[r1 + x] * 0.24f +
                    tmp[r2 + x] * 0.40f +
                    tmp[r3 + x] * 0.24f +
                    tmp[r4 + x] * 0.06f
                val t = ((v - 0.14f) / 0.72f).coerceIn(0f, 1f)
                val smooth = t * t * (3f - 2f * t)
                val a = (smooth * 255f).toInt().coerceIn(0, 255)
                val idx = r2 + x
                pixels[idx] = (a shl 24) or (pixels[idx] and 0x00FFFFFF)
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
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
        return coverage in 0.015f..0.96f
    }

    /**
     * Luminous pastel dominant cover color extraction (matches iOS `dominantRGB` — never muddy brown!).
     */
    private fun extractLuminousRGB(bmp: Bitmap?): Triple<Int, Int, Int> {
        if (bmp == null) return Triple(158, 168, 184)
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
        if (count <= 0L) return Triple(158, 168, 184)
        val r = (((rSum / count) / 255f * 0.62f + 0.28f).coerceIn(0.30f, 0.84f) * 255f).toInt()
        val g = (((gSum / count) / 255f * 0.62f + 0.28f).coerceIn(0.30f, 0.84f) * 255f).toInt()
        val b = (((bSum / count) / 255f * 0.62f + 0.30f).coerceIn(0.32f, 0.86f) * 255f).toInt()
        return Triple(r, g, b)
    }

    private fun themeBaseRGB(theme: PosterCardTheme, artwork: Bitmap?): Triple<Int, Int, Int> = when (theme) {
        PosterCardTheme.AUTO -> extractLuminousRGB(artwork)
        PosterCardTheme.MOCHA -> Triple(173, 143, 133)
        PosterCardTheme.OBSIDIAN -> Triple(51, 56, 71)
        PosterCardTheme.MIDNIGHT -> Triple(87, 112, 168)
        PosterCardTheme.FOREST -> Triple(82, 133, 117)
        PosterCardTheme.VELVET -> Triple(168, 97, 122)
    }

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

    private fun createSmoothBlurredCopy(src: Bitmap, radiusFactor: Float, liftVibrancy: Boolean = false): Bitmap {
        val clamped = radiusFactor.coerceIn(0.05f, 1.0f)
        val downW = (src.width * 0.25f).toInt().coerceIn(72, 240)
        val downH = (downW.toFloat() * src.height / src.width.coerceAtLeast(1)).toInt().coerceIn(72, 380)
        val small = Bitmap.createScaledBitmap(src, downW, downH, true)
        val pixels = IntArray(downW * downH)
        small.getPixels(pixels, 0, downW, 0, 0, downW, downH)
        if (small !== src) small.recycle()

        // True 2-pass separable Gaussian-approximating box blur (silky CoreImage quality, zero blocky artifacts!)
        val radius = (3 + clamped * 9f).toInt().coerceIn(3, 14)
        val tmp = IntArray(downW * downH)
        repeat(2) {
            boxBlurHorizontal(pixels, tmp, downW, downH, radius)
            boxBlurVertical(tmp, pixels, downW, downH, radius)
        }

        val blurredSmall = Bitmap.createBitmap(downW, downH, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, downW, 0, 0, downW, downH)
        }
        val restored = Bitmap.createScaledBitmap(blurredSmall, src.width, src.height, true)
        blurredSmall.recycle()
        if (!liftVibrancy) return restored

        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val satMatrix = ColorMatrix().apply { setSaturation(1.18f) }
        val liftMatrix = ColorMatrix(
            floatArrayOf(
                0.98f, 0f, 0f, 0f, 14f,
                0f, 0.98f, 0f, 0f, 14f,
                0f, 0f, 0.98f, 0f, 14f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        satMatrix.postConcat(liftMatrix)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(satMatrix)
        }
        c.drawBitmap(restored, 0f, 0f, p)
        restored.recycle()
        return out
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val div = radius * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val px = src[row + i.coerceIn(0, w - 1)]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val addPx = src[row + (x + radius + 1).coerceAtMost(w - 1)]
                val remPx = src[row + (x - radius).coerceAtLeast(0)]
                rSum += ((addPx shr 16) and 0xFF) - ((remPx shr 16) and 0xFF)
                gSum += ((addPx shr 8) and 0xFF) - ((remPx shr 8) and 0xFF)
                bSum += (addPx and 0xFF) - (remPx and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val div = radius * 2 + 1
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val px = src[i.coerceIn(0, h - 1) * w + x]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val addPx = src[(y + radius + 1).coerceAtMost(h - 1) * w + x]
                val remPx = src[(y - radius).coerceAtLeast(0) * w + x]
                rSum += ((addPx shr 16) and 0xFF) - ((remPx shr 16) and 0xFF)
                gSum += ((addPx shr 8) and 0xFF) - ((remPx shr 8) and 0xFF)
                bSum += (addPx and 0xFF) - (remPx and 0xFF)
            }
        }
    }

    /**
     * Pre-renders canonical 420×664 Spotify-grade Liquid Glass flat cards ONCE before an animated
     * Live Photo / MP4 loop for 5× faster frame rendering (matches iOS `prepareFlatCards`).
     */
    fun prepareFlatCards(
        scene: DepthPosterScene,
        artworksByTrackId: Map<String, Bitmap>,
        cardIcon: Bitmap?,
    ): Map<String, Bitmap> {
        val out = LinkedHashMap<String, Bitmap>()
        for (card in scene.cards.take(5)) {
            out[card.id] = renderFlatLiquidCard(
                card = card,
                artwork = artworksByTrackId[card.track.id],
                theme = scene.cardTheme,
                liquidIntensity = scene.liquidIntensity,
                cardIcon = cardIcon,
            )
        }
        return out
    }

    /**
     * Renders a complete 3D Depth Collage poster frame onto an ARGB_8888 Bitmap.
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
        watermarkBitmap: Bitmap? = cachedWatermark,
        cardIconBitmap: Bitmap? = cachedCardIcon,
        preRenderedCards: Map<String, Bitmap>? = null,
    ): Bitmap {
        val out = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawDepthCollageOnCanvas(
            canvas = canvas,
            width = targetWidth.toFloat(),
            height = targetHeight.toFloat(),
            scene = scene,
            aspect = aspect,
            customPhoto = customPhoto,
            subjectCutout = subjectCutout,
            artworksByTrackId = artworksByTrackId,
            animationPhase = animationPhase,
            watermarkBitmap = watermarkBitmap,
            cardIconBitmap = cardIconBitmap,
            preRenderedCards = preRenderedCards,
        )
        return out
    }

    fun drawDepthCollageOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        scene: DepthPosterScene,
        aspect: PosterAspect = PosterAspect.STORY_9X16,
        customPhoto: Bitmap?,
        subjectCutout: Bitmap?,
        artworksByTrackId: Map<String, Bitmap>,
        animationPhase: Float? = null,
        watermarkBitmap: Bitmap? = cachedWatermark,
        cardIconBitmap: Bitmap? = cachedCardIcon,
        preRenderedCards: Map<String, Bitmap>? = null,
    ) {
        val wI = width.toInt().coerceAtLeast(2)
        val hI = height.toInt().coerceAtLeast(2)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Seamless Spatial 3D Live Photo Parallax choreography (exact iOS `DepthPosterCoreRenderer`!)
        val phase = (animationPhase ?: 0f).coerceIn(0f, 1f)
        val phaseRad = phase * 2.0 * PI
        val liveAmp = if (animationPhase != null) sin(phase * PI).toFloat() else 0f
        val parallaxWaveX = (sin(phaseRad) * liveAmp).toFloat()
        val parallaxWaveY = (cos(phaseRad) * liveAmp).toFloat()

        // 1. Render base background layer + heavily frosted Liquid Glass backdrop copy!
        val baseBackdrop = Bitmap.createBitmap(wI, hI, Bitmap.Config.ARGB_8888)
        var frostedBackdrop: Bitmap? = null
        try {
            val bgCanvas = Canvas(baseBackdrop)
            val bgZoom = 1f + 0.032f * liveAmp
            val bgShiftX = -10f * parallaxWaveX * (width / 1080f)
            val bgShiftY = -6f * parallaxWaveY * (height / 1920f)
            val drawW = width * bgZoom
            val drawH = height * bgZoom
            val dst = RectF(
                (width - drawW) * 0.5f + bgShiftX,
                (height - drawH) * 0.5f + bgShiftY,
                (width + drawW) * 0.5f + bgShiftX,
                (height + drawH) * 0.5f + bgShiftY,
            )

            if (customPhoto != null) {
                val srcToDraw = if (scene.bgBlur > 0.5f) {
                    createSmoothBlurredCopy(customPhoto, (scene.bgBlur / 32f).coerceIn(0.05f, 1f), liftVibrancy = false)
                } else {
                    customPhoto
                }
                drawCoverCroppedBitmap(bgCanvas, srcToDraw, dst, paint)
                if (srcToDraw !== customPhoto) srcToDraw.recycle()
            } else {
                drawAtmosphericFallbackBackdrop(bgCanvas, width, height)
            }

            // Genuine heavily frosted Apple Liquid Glass backdrop for translucent refraction inside 3D cards!
            if (scene.liquidIntensity > 0.08f) {
                frostedBackdrop = createSmoothBlurredCopy(
                    baseBackdrop,
                    (0.45f + scene.liquidIntensity * 0.45f).coerceIn(0.25f, 0.96f),
                    liftVibrancy = true,
                )
            }

            // Draw Base Background onto target canvas
            canvas.drawBitmap(baseBackdrop, 0f, 0f, paint)

            // Airy daylight vignette (preserves sky/clouds while anchoring depth)
            paint.shader = LinearGradient(
                0f, 0f, 0f, height,
                intArrayOf(Color.argb(26, 0, 0, 0), Color.TRANSPARENT, Color.argb(62, 0, 0, 0)),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, width, height, paint)
            paint.shader = null

            // 2. Behind-Subject Emoji Stickers
            scene.stickers.filter { !it.inFrontOfSubject }.forEachIndexed { idx, sticker ->
                drawEmojiSticker(canvas, width, height, sticker, phaseRad, liveAmp, idx)
            }

            // 3. 1–5 Floating 3D Translucent Liquid Glass Spotify-Grade Music Cards
            val baseCardW = when (aspect) {
                PosterAspect.SQUARE_1X1 -> width * 0.27f
                PosterAspect.FEED_4X5 -> width * 0.32f
                PosterAspect.STORY_9X16 -> width * 0.38f
            }
            scene.cards.take(5).forEachIndexed { idx, card ->
                val floatY = (sin(phaseRad + idx * 1.45) * 12.0 * liveAmp).toFloat() * (height / 1920f)
                val floatX = (4.5f * parallaxWaveX + (cos(phaseRad + idx * 1.2) * 3.0 * liveAmp).toFloat()) * (width / 1080f)
                val floatTiltY = (cos(phaseRad + idx * 1.1) * 3.4 * liveAmp).toFloat()
                val floatTiltX = (sin(phaseRad + idx * 0.9) * 2.2 * liveAmp).toFloat()
                val twinkle = if (liveAmp > 0.001f) (0.82f + 0.18f * sin(phaseRad * 2.0 + idx * 1.9).toFloat()) else 1.0f

                val cached = preRenderedCards?.get(card.id)
                val flatCard = cached ?: renderFlatLiquidCard(
                    card = card,
                    artwork = artworksByTrackId[card.track.id],
                    theme = scene.cardTheme,
                    liquidIntensity = scene.liquidIntensity,
                    cardIcon = cardIconBitmap,
                )

                val cardW = baseCardW * card.scale.coerceIn(0.60f, 1.38f)
                val cardH = cardW * (CARD_H.toFloat() / CARD_W.toFloat())
                val cx = width * card.x.coerceIn(0.06f, 0.94f) + floatX
                val cy = height * card.y.coerceIn(0.08f, 0.94f) + floatY

                drawProjected3DGlassCard(
                    canvas = canvas,
                    flatCard = flatCard,
                    frostedBackdrop = frostedBackdrop,
                    cx = cx,
                    cy = cy,
                    cardW = cardW,
                    cardH = cardH,
                    canvasW = width,
                    canvasH = height,
                    tiltXDeg = card.tiltX + floatTiltX,
                    tiltYDeg = card.tiltY + floatTiltY,
                    rotateZDeg = card.rotateZ,
                    liquidIntensity = scene.liquidIntensity,
                    glintIntensity = scene.glintStrength * twinkle,
                )

                if (cached == null) flatCard.recycle()
            }

            // 4. Refined ML Kit Foreground Subject Pop-Out with Spatial Counter-Parallax!
            if (customPhoto != null && subjectCutout != null && scene.depthCutoutEnabled) {
                val fgZoom = 1f + 0.024f * liveAmp
                val fgShiftX = 14f * parallaxWaveX * (width / 1080f)
                val fgShiftY = 6f * parallaxWaveY * (height / 1920f)
                val fgW = width * fgZoom
                val fgH = height * fgZoom
                val fgRect = RectF(
                    (width - fgW) * 0.5f + fgShiftX,
                    (height - fgH) * 0.5f + fgShiftY,
                    (width + fgW) * 0.5f + fgShiftX,
                    (height + fgH) * 0.5f + fgShiftY,
                )

                if (scene.subjectShadow > 0.02f) {
                    val shadowAlpha = (scene.subjectShadow.coerceIn(0f, 1f) * 124f).toInt()
                    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        colorFilter = PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN)
                        alpha = shadowAlpha
                    }
                    val shiftY = height * 0.008f * scene.subjectShadow
                    val shadowDst = RectF(fgRect.left - width * 0.003f, fgRect.top + shiftY, fgRect.right + width * 0.003f, fgRect.bottom + shiftY)
                    val sw = (subjectCutout.width / 8).coerceIn(32, 180)
                    val sh = (subjectCutout.height / 8).coerceIn(32, 240)
                    val softMask = Bitmap.createScaledBitmap(subjectCutout, sw, sh, true)
                    drawCoverCroppedBitmap(canvas, softMask, shadowDst, shadowPaint)
                    if (softMask !== subjectCutout) softMask.recycle()
                }

                val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                drawCoverCroppedBitmap(canvas, subjectCutout, fgRect, fgPaint)
            }

            // 5. Front-of-Subject Emoji Stickers
            scene.stickers.filter { it.inFrontOfSubject }.forEachIndexed { idx, sticker ->
                drawEmojiSticker(canvas, width, height, sticker, phaseRad, liveAmp, idx + 3)
            }

            // 6. Real Glossy Transparent+Fog Aurora App Icon Watermark at TOP-CENTER (clamped for all aspects!)
            if (scene.showWatermark && watermarkBitmap != null) {
                val wmRatio = watermarkBitmap.height.toFloat() / max(1, watermarkBitmap.width).toFloat()
                val wmW = min(width * 0.22f, (height * 0.088f) / max(0.1f, wmRatio))
                val wmH = wmW * wmRatio
                val wmCenterY = max(wmH * 0.5f + height * 0.024f, height * 0.068f)
                val wmRect = RectF((width - wmW) * 0.5f, wmCenterY - wmH * 0.5f, (width + wmW) * 0.5f, wmCenterY + wmH * 0.5f)
                val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 245 }
                canvas.drawBitmap(watermarkBitmap, null, wmRect, wmPaint)
            }
        } finally {
            baseBackdrop.recycle()
            frostedBackdrop?.recycle()
        }
    }

    private fun drawAtmosphericFallbackBackdrop(canvas: Canvas, width: Float, height: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, 0f, height,
            intArrayOf(
                Color.rgb(112, 138, 184),
                Color.rgb(148, 163, 194),
                Color.rgb(61, 74, 99),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width, height, paint)
    }

    // ============================================================================
    // CANONICAL 420×664 TRANSLUCENT LIQUID GLASS SPOTIFY-GRADE MUSIC CARD
    // ============================================================================

    private fun renderFlatLiquidCard(
        card: DepthPosterCardItem,
        artwork: Bitmap?,
        theme: PosterCardTheme,
        liquidIntensity: Float,
        cardIcon: Bitmap?,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val w = CARD_W.toFloat()
        val h = CARD_H.toFloat()
        val pad = 28f
        val rect = RectF(2f, 2f, w - 2f, h - 2f)
        val cardPath = Path().apply { addRoundRect(rect, CARD_CORNER_R, CARD_CORNER_R, Path.Direction.CW) }

        val (br, bg, bb) = themeBaseRGB(theme, artwork)
        val glass = liquidIntensity.coerceIn(0f, 1f)
        val topAlpha = ((0.26f + (1f - glass) * 0.42f) * 255f).toInt().coerceIn(56, 220)
        val botAlpha = ((0.40f + (1f - glass) * 0.36f) * 255f).toInt().coerceIn(82, 232)

        canvas.save()
        canvas.clipPath(cardPath)

        // Translucent frosted pastel cover-mist gradient (low alpha so real blurred sky refracts through!)
        paint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                Color.argb(topAlpha, br, bg, bb),
                Color.argb(botAlpha, (br * 0.62f).toInt(), (bg * 0.62f).toInt(), (bb * 0.66f).toInt()),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(rect, paint)

        // Subtle lower contrast scrim so crisp white Spotify controls pop over bright daylight clouds
        paint.shader = LinearGradient(
            0f, h * 0.56f, 0f, h,
            intArrayOf(Color.TRANSPARENT, Color.argb(72, 0, 0, 0)),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(rect, paint)

        // Crystalline Apple Liquid Glass specular refraction sheen sweep
        paint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(
                Color.argb((107 * glass).toInt(), 255, 255, 255),
                Color.argb((36 * glass).toInt(), 255, 255, 255),
                Color.TRANSPARENT,
                Color.argb((41 * glass).toInt(), 255, 255, 255),
            ),
            floatArrayOf(0f, 0.28f, 0.66f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(rect, paint)
        paint.shader = null
        canvas.restore()

        // Thick Apple Liquid Glass Dual-Rim Specular Bevel
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4.0f
        paint.color = Color.argb((46 * glass).toInt(), 255, 255, 255)
        canvas.drawRoundRect(RectF(5.5f, 5.5f, w - 5.5f, h - 5.5f), CARD_CORNER_R - 3f, CARD_CORNER_R - 3f, paint)

        paint.strokeWidth = 2.8f
        paint.color = Color.argb(((0.64f + 0.26f * glass) * 255f).toInt().coerceIn(140, 238), 255, 255, 255)
        canvas.drawRoundRect(rect, CARD_CORNER_R, CARD_CORNER_R, paint)
        paint.style = Paint.Style.FILL

        // Header: [Real Glossy Aurora Icon + "Aurora"] ... [LOSSLESS frosted pill]
        val topBarY = 33f
        if (cardIcon != null) {
            canvas.drawBitmap(cardIcon, null, RectF(pad, topBarY - 13f, pad + 26f, topBarY + 13f), paint)
        }
        paint.color = Color.argb(242, 255, 255, 255)
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 17f
        canvas.drawText("Aurora", pad + 32f, topBarY + 6f, paint)

        // LOSSLESS frosted capsule pill
        val pillRect = RectF(w - pad - 88f, topBarY - 11f, w - pad, topBarY + 11f)
        paint.color = Color.argb(41, 255, 255, 255)
        canvas.drawRoundRect(pillRect, 11f, 11f, paint)
        paint.color = Color.argb(235, 255, 255, 255)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 10.5f
        paint.letterSpacing = 0.07f
        canvas.drawText("LOSSLESS", pillRect.centerX(), pillRect.centerY() + 3.8f, paint)
        paint.letterSpacing = 0f

        // Crisp Rounded-Square Album Cover (364 × 364) with Hairline Glass Specular Ring
        val artSide = w - pad * 2f
        val artRect = RectF(pad, 58f, pad + artSide, 58f + artSide)
        val artPath = Path().apply { addRoundRect(artRect, 24f, 24f, Path.Direction.CW) }

        paint.color = Color.argb(82, 0, 0, 0)
        canvas.drawRoundRect(RectF(artRect.left, artRect.top + 8f, artRect.right, artRect.bottom + 10f), 24f, 24f, paint)

        canvas.save()
        canvas.clipPath(artPath)
        if (artwork != null) {
            drawCoverCroppedBitmap(canvas, artwork, artRect, paint)
        } else {
            paint.color = Color.rgb(56, 58, 66)
            canvas.drawRect(artRect, paint)
        }
        canvas.restore()

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f
        paint.color = Color.argb(72, 255, 255, 255)
        canvas.drawRoundRect(artRect, 24f, 24f, paint)
        paint.style = Paint.Style.FILL

        // Spotify Track Header Row: Bold Title + Artist + Emerald Checkmark Pill
        val metaTop = artRect.bottom + 18f
        paint.textAlign = Paint.Align.LEFT
        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textSize = 25f
        canvas.drawText(ellipsize(card.track.title, 20), pad, metaTop + 23f, paint)

        paint.color = Color.argb(204, 255, 255, 255)
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        paint.textSize = 17.5f
        canvas.drawText(ellipsize(card.track.artist, 25), pad, metaTop + 49f, paint)

        drawSpotifyLikedBadge(canvas, w - pad - 17f, metaTop + 28f, 16f, card.liked)

        // Spotify Precision Scrubber + Solid Pure-White Thumb + Tabular Timestamps
        val barY = metaTop + 68f
        val barH = 6.0f
        val barW = w - pad * 2f
        val ratio = card.progress.coerceIn(0.06f, 0.94f)
        val fillW = barW * ratio

        paint.color = Color.argb(72, 255, 255, 255)
        canvas.drawRoundRect(RectF(pad, barY, pad + barW, barY + barH), barH / 2f, barH / 2f, paint)
        paint.color = Color.WHITE
        canvas.drawRoundRect(RectF(pad, barY, pad + fillW, barY + barH), barH / 2f, barH / 2f, paint)
        canvas.drawCircle(pad + fillW, barY + barH / 2f, 7.5f, paint)

        val totalDur = max(60.0, card.track.durationSeconds)
        val elapsed = totalDur * ratio
        val remain = max(0.0, totalDur - elapsed)
        paint.typeface = Typeface.MONOSPACE
        paint.textSize = 13.5f
        paint.color = Color.argb(194, 255, 255, 255)
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(formatDuration(elapsed), pad, barY + 25f, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("-${formatDuration(remain)}", w - pad, barY + 25f, paint)

        // Spotify Signature 5-Control Transport Row: [Shuffle]  [|◄]  [( || )]  [►|]  [Repeat]
        val ctrlY = barY + 64f
        val midX = w * 0.5f

        // Center HERO: Solid Pure-White Circular Pause Button
        val playR = 31f
        paint.color = Color.argb(66, 0, 0, 0)
        canvas.drawCircle(midX, ctrlY + 5f, playR, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(midX, ctrlY, playR, paint)

        paint.color = Color.rgb(20, 23, 31)
        canvas.drawRoundRect(RectF(midX - 10.5f, ctrlY - 13f, midX - 3.0f, ctrlY + 13f), 2.5f, 2.5f, paint)
        canvas.drawRoundRect(RectF(midX + 3.0f, ctrlY - 13f, midX + 10.5f, ctrlY + 13f), 2.5f, 2.5f, paint)

        // Crisp Previous (|◄) & Next (►|) Spotify Skip Icons
        drawSpotifySkip(canvas, midX - 78f, ctrlY, 15f, forward = false)
        drawSpotifySkip(canvas, midX + 78f, ctrlY, 15f, forward = true)

        // Shuffle (left + emerald dot) & Repeat (right)
        drawShuffleGlyph(canvas, pad + 16f, ctrlY, 11.5f)
        paint.color = SPOTIFY_EMERALD
        canvas.drawCircle(pad + 16f, ctrlY + 19.5f, 2.6f, paint)
        drawRepeatGlyph(canvas, w - pad - 16f, ctrlY, 11.5f)

        // Spotify Bottom Device Strip ("Aurora Spatial Audio" + 3-bar queue icon)
        val footY = ctrlY + 46f
        paint.color = SPOTIFY_EMERALD
        canvas.drawCircle(pad + 3.5f, footY - 4f, 3.5f, paint)
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = 12.5f
        paint.color = Color.argb(184, 255, 255, 255)
        canvas.drawText("Aurora Spatial Audio", pad + 13f, footY, paint)

        paint.color = Color.argb(174, 255, 255, 255)
        for (row in 0..2) {
            val lw = if (row == 2) 12f else 18f
            val ly = footY - 9f + row * 5.2f
            canvas.drawRoundRect(RectF(w - pad - 18f, ly, w - pad - 18f + lw, ly + 2.2f), 1.1f, 1.1f, paint)
        }

        return bmp
    }

    private fun drawSpotifyLikedBadge(canvas: Canvas, cx: Float, cy: Float, r: Float, liked: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (liked) {
            p.color = SPOTIFY_EMERALD
            canvas.drawCircle(cx, cy, r, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3.2f
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
            p.color = Color.rgb(12, 14, 18)
            val check = Path().apply {
                moveTo(cx - r * 0.42f, cy + r * 0.02f)
                lineTo(cx - r * 0.08f, cy + r * 0.36f)
                lineTo(cx + r * 0.46f, cy - r * 0.30f)
            }
            canvas.drawPath(check, p)
        } else {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.4f
            p.color = Color.argb(220, 255, 255, 255)
            canvas.drawCircle(cx, cy, r * 0.90f, p)
            p.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(cx - r * 0.42f, cy, cx + r * 0.42f, cy, p)
            canvas.drawLine(cx, cy - r * 0.42f, cx, cy + r * 0.42f, p)
        }
    }

    private fun drawSpotifySkip(canvas: Canvas, cx: Float, cy: Float, h: Float, forward: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val dir = if (forward) 1f else -1f
        val barX = cx + dir * h * 0.62f
        canvas.drawRoundRect(
            RectF(barX - 2.3f, cy - h * 0.84f, barX + 2.3f, cy + h * 0.84f),
            2f, 2f, p,
        )
        val tri = Path().apply {
            moveTo(barX - dir * 2.5f, cy)
            lineTo(cx - dir * h * 0.72f, cy - h * 0.84f)
            lineTo(cx - dir * h * 0.72f, cy + h * 0.84f)
            close()
        }
        canvas.drawPath(tri, p)
    }

    private fun drawShuffleGlyph(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeCap = Paint.Cap.ROUND
            color = SPOTIFY_EMERALD
        }
        val p1 = Path().apply {
            moveTo(cx - s, cy + s * 0.52f)
            cubicTo(cx - s * 0.2f, cy + s * 0.52f, cx + s * 0.2f, cy - s * 0.52f, cx + s, cy - s * 0.52f)
        }
        val p2 = Path().apply {
            moveTo(cx - s, cy - s * 0.52f)
            cubicTo(cx - s * 0.2f, cy - s * 0.52f, cx + s * 0.2f, cy + s * 0.52f, cx + s, cy + s * 0.52f)
        }
        canvas.drawPath(p1, p)
        canvas.drawPath(p2, p)
    }

    private fun drawRepeatGlyph(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.3f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = Color.argb(196, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(cx - s, cy - s * 0.56f, cx + s, cy + s * 0.56f), s * 0.42f, s * 0.42f, p)
    }

    // ============================================================================
    // TRUE 3D PERSPECTIVE TRANSLUCENT GLASS CARD + REAL FROSTED BACKDROP CLIPPING
    // ============================================================================

    private fun drawProjected3DGlassCard(
        canvas: Canvas,
        flatCard: Bitmap,
        frostedBackdrop: Bitmap?,
        cx: Float,
        cy: Float,
        cardW: Float,
        cardH: Float,
        canvasW: Float,
        canvasH: Float,
        tiltXDeg: Float,
        tiltYDeg: Float,
        rotateZDeg: Float,
        liquidIntensity: Float,
        glintIntensity: Float,
    ) {
        val camera = Camera()
        val matrix3D = Matrix()
        camera.save()
        // Scale-invariant perspective camera distance so 540px live preview matches 1080×1920 HD export 1:1!
        val cameraZ = -(cardW * 4.0f / 72f).coerceAtLeast(4f)
        camera.setLocation(0f, 0f, cameraZ)
        camera.rotateX(tiltXDeg.coerceIn(-38f, 38f))
        camera.rotateY(tiltYDeg.coerceIn(-42f, 42f))
        camera.rotateZ(-rotateZDeg)
        camera.getMatrix(matrix3D)
        camera.restore()

        val sx = cardW / CARD_W.toFloat()
        val sy = cardH / CARD_H.toFloat()
        matrix3D.preScale(sx, sy)
        matrix3D.preTranslate(-CARD_W / 2f, -CARD_H / 2f)
        matrix3D.postTranslate(cx, cy)

        // Step A: Soft floating depth shadow beneath translucent card
        canvas.save()
        val shadowM = Matrix(matrix3D)
        shadowM.postTranslate(cardW * 0.018f, cardH * 0.032f)
        canvas.concat(shadowM)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(92, 0, 0, 0) }
        canvas.drawRoundRect(RectF(2f, 2f, CARD_W - 2f, CARD_H - 2f), CARD_CORNER_R, CARD_CORNER_R, shadowPaint)
        canvas.restore()

        // Step B: Genuine Frosted Blurred Backdrop refracting INSIDE the exact 3D-projected rounded-rect card!
        if (frostedBackdrop != null && liquidIntensity > 0.08f) {
            val bounds = RectF(0f, 0f, CARD_W.toFloat(), CARD_H.toFloat())
            matrix3D.mapRect(bounds)
            val saveBounds = RectF(
                bounds.left.coerceAtLeast(0f),
                bounds.top.coerceAtLeast(0f),
                bounds.right.coerceAtMost(canvasW),
                bounds.bottom.coerceAtMost(canvasH),
            )
            if (saveBounds.width() > 2f && saveBounds.height() > 2f) {
                val layerId = canvas.saveLayer(saveBounds, null)
                canvas.save()
                canvas.concat(matrix3D)
                val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(canonicalCardMask, 0f, 0f, maskPaint)
                canvas.restore()

                val frostPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                    alpha = ((0.45f + liquidIntensity * 0.55f).coerceIn(0f, 1f) * 255f).toInt()
                }
                canvas.drawBitmap(frostedBackdrop, 0f, 0f, frostPaint)
                canvas.restoreToCount(layerId)
            }
        }

        // Step C: Composite the translucent frosted Spotify Liquid Glass UI card right over the refracted blur!
        canvas.save()
        canvas.concat(matrix3D)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(flatCard, 0f, 0f, cardPaint)
        canvas.restore()

        // Step D: True Photographic Anamorphic Optical Lens Flare on projected top-left shoulder (ZERO Gemini diamond!)
        if (glintIntensity > 0.04f) {
            val cornerPt = floatArrayOf(CARD_W * 0.065f, CARD_H * 0.05f)
            matrix3D.mapPoints(cornerPt)
            drawOpticalLensFlare(
                canvas = canvas,
                cx = cornerPt[0],
                cy = cornerPt[1],
                radius = cardW * 0.40f * (0.65f + 0.35f * glintIntensity.coerceIn(0f, 1.2f)),
                alpha = glintIntensity.coerceIn(0f, 1f),
                angleDeg = rotateZDeg + 18f,
            )
        }
    }

    /**
     * Exact 1:1 port of iOS `drawOpticalLensFlare`:
     * Razor-thin tapered star-filter light needles + airy circular mist bloom in SCREEN blend mode.
     */
    private fun drawOpticalLensFlare(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        alpha: Float,
        angleDeg: Float,
    ) {
        if (radius <= 4f || alpha <= 0.02f) return
        val bounds = RectF(cx - radius * 1.2f, cy - radius * 1.2f, cx + radius * 1.2f, cy + radius * 1.2f)
        val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        }
        val layerId = canvas.saveLayer(bounds, layerPaint)
        try {
            // 1. Airy soft luminous mist bloom
            val mistP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, radius * 0.44f,
                    intArrayOf(
                        Color.argb((242 * alpha).toInt(), 255, 255, 255),
                        Color.argb((118 * alpha).toInt(), 255, 255, 255),
                        Color.argb((36 * alpha).toInt(), 255, 255, 255),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.22f, 0.54f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawCircle(cx, cy, radius * 0.44f, mistP)

            // 2. Razor-thin tapered optical needles
            drawTaperedLightNeedle(canvas, cx, cy, radius * 1.08f, max(1.1f, radius * 0.015f), angleDeg, 0.96f * alpha)
            drawTaperedLightNeedle(canvas, cx, cy, radius * 0.86f, max(1.0f, radius * 0.013f), angleDeg + 90f, 0.90f * alpha)
            drawTaperedLightNeedle(canvas, cx, cy, radius * 0.40f, max(0.75f, radius * 0.008f), angleDeg + 45f, 0.34f * alpha)
            drawTaperedLightNeedle(canvas, cx, cy, radius * 0.40f, max(0.75f, radius * 0.008f), angleDeg - 45f, 0.34f * alpha)
        } finally {
            canvas.restoreToCount(layerId)
        }
    }

    private fun drawTaperedLightNeedle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        halfLen: Float,
        maxHalfWidth: Float,
        angleDeg: Float,
        alpha: Float,
    ) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(angleDeg)
        val needle = Path().apply {
            moveTo(-halfLen, 0f)
            lineTo(0f, -maxHalfWidth)
            lineTo(halfLen, 0f)
            lineTo(0f, maxHalfWidth)
            close()
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                -halfLen, 0f, halfLen, 0f,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb((82 * alpha).toInt(), 255, 255, 255),
                    Color.argb((255 * alpha).toInt(), 255, 255, 255),
                    Color.argb((82 * alpha).toInt(), 255, 255, 255),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.28f, 0.50f, 0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawPath(needle, p)
        canvas.restore()
    }

    private fun drawEmojiSticker(
        canvas: Canvas,
        width: Float,
        height: Float,
        sticker: DepthEmojiSticker,
        phaseRad: Double,
        liveAmp: Float,
        index: Int,
    ) {
        val bob = (sin(phaseRad + sticker.x * 6.0 + index * 0.6) * 8.0 * liveAmp).toFloat() * (height / 1920f)
        val x = sticker.x.coerceIn(0.06f, 0.94f) * width
        val y = sticker.y.coerceIn(0.06f, 0.94f) * height + bob
        val sizePx = width * 0.098f * sticker.scale.coerceIn(0.5f, 2.2f)

        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(sticker.rotation)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = sizePx
            setShadowLayer(sizePx * 0.14f, 0f, sizePx * 0.07f, Color.argb(120, 0, 0, 0))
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
