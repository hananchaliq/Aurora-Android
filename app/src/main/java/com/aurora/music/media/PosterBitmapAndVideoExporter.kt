package com.aurora.music.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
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
import com.aurora.music.model.PosterTemplate
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.nio.ByteBuffer

object PosterBitmapAndVideoExporter {

    fun renderPosterBitmap(
        track: Track,
        template: PosterTemplate,
        quote: String,
        artworkBitmap: Bitmap?,
        customPhotoBitmap: Bitmap?,
        isStory9x16: Boolean = true,
        depthCutout: Boolean = true,
    ): Bitmap {
        val w = 1080
        val h = if (isStory9x16) 1920 else 1350
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val bgColors = when (template) {
            PosterTemplate.RECEIPT -> intArrayOf(Color.parseColor("#F4EFE6"), Color.parseColor("#E6DFD3"))
            PosterTemplate.NEON -> intArrayOf(Color.parseColor("#070812"), Color.parseColor("#131634"), Color.parseColor("#06151C"))
            PosterTemplate.POLAROID -> intArrayOf(Color.parseColor("#18141C"), Color.parseColor("#09090D"))
            else -> intArrayOf(Color.parseColor("#0B0F1A"), Color.parseColor("#131A2D"), Color.parseColor("#05060A"))
        }
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), bgColors, null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        val bgSrc = customPhotoBitmap ?: artworkBitmap
        if (bgSrc != null && template != PosterTemplate.RECEIPT) {
            val scale = maxOf(w.toFloat() / bgSrc.width, h.toFloat() / bgSrc.height)
            val dw = (bgSrc.width * scale).toInt()
            val dh = (bgSrc.height * scale).toInt()
            val left = (w - dw) / 2
            val top = (h - dh) / 2
            paint.alpha = if (template == PosterTemplate.FOTOLIVE && customPhotoBitmap != null) 230 else 95
            canvas.drawBitmap(bgSrc, null, Rect(left, top, left + dw, top + dh), paint)
            paint.alpha = 255

            paint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(Color.argb(120, 0, 0, 0), Color.argb(40, 0, 0, 0), Color.argb(220, 4, 6, 12)),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            paint.shader = null
        }

        val title = track.title.take(26)
        val artist = track.artist.take(30)
        val durText = formatDuration(track.durationSeconds)
        val activeQuote = quote.ifBlank { "Biarkan melodi mengalir di bawah cahaya Aurora." }.take(48)

        when (template) {
            PosterTemplate.FOTOLIVE -> {
                paint.color = if (depthCutout) Color.argb(230, 255, 255, 255) else Color.WHITE
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                paint.textSize = 118f
                canvas.drawText(title.take(14).uppercase(), w / 2f, h * 0.22f, paint)

                val card = RectF(84f, h - 460f, w - 84f, h - 120f)
                paint.color = Color.argb(185, 14, 17, 28)
                canvas.drawRoundRect(card, 48f, 48f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                paint.color = Color.argb(72, 255, 255, 255)
                canvas.drawRoundRect(card, 48f, 48f, paint)
                paint.style = Paint.Style.FILL

                artworkBitmap?.let { art ->
                    canvas.drawBitmap(art, null, RectF(128f, h - 412f, 308f, h - 232f), paint)
                }
                paint.textAlign = Paint.Align.LEFT
                paint.color = Color.WHITE
                paint.textSize = 44f
                canvas.drawText(title.take(20), 336f, h - 332f, paint)
                paint.color = Color.argb(185, 255, 255, 255)
                paint.textSize = 32f
                canvas.drawText(artist, 336f, h - 280f, paint)
                paint.color = Color.parseColor("#6EF3C5")
                paint.textSize = 28f
                canvas.drawText(activeQuote, 128f, h - 170f, paint)
            }

            PosterTemplate.VINYL -> {
                val cy = h * 0.42f
                val discX = w * 0.64f
                val discR = 300f
                paint.color = Color.parseColor("#0A0A0F")
                canvas.drawCircle(discX, cy, discR, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f
                paint.color = Color.argb(26, 255, 255, 255)
                var r = 130f
                while (r < discR) {
                    canvas.drawCircle(discX, cy, r, paint)
                    r += 18f
                }
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor("#5CE1E6")
                canvas.drawCircle(discX, cy, 92f, paint)
                paint.color = Color.parseColor("#0A0A0F")
                canvas.drawCircle(discX, cy, 22f, paint)

                val sleeve = RectF(110f, cy - 275f, 660f, cy + 275f)
                if (artworkBitmap != null) {
                    canvas.drawBitmap(artworkBitmap, null, sleeve, paint)
                } else {
                    paint.color = Color.DKGRAY
                    canvas.drawRoundRect(sleeve, 20f, 20f, paint)
                }
                drawCenteredCaption(canvas, paint, w, h, title, artist, activeQuote, Color.WHITE, Color.parseColor("#6EF3C5"))
            }

            PosterTemplate.POLAROID -> {
                canvas.save()
                canvas.rotate(-2.2f, w / 2f, h / 2f)
                val card = RectF(150f, (h - 980f) / 2f - 40f, w - 150f, (h + 980f) / 2f - 40f)
                paint.color = Color.parseColor("#F8F6F2")
                canvas.drawRoundRect(card, 18f, 18f, paint)
                val photo = customPhotoBitmap ?: artworkBitmap
                photo?.let {
                    canvas.drawBitmap(it, null, RectF(card.left + 42f, card.top + 42f, card.right - 42f, card.top + 730f), paint)
                }
                paint.textAlign = Paint.Align.LEFT
                paint.color = Color.parseColor("#18181B")
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                paint.textSize = 44f
                canvas.drawText(title, card.left + 44f, card.top + 800f, paint)
                paint.color = Color.parseColor("#52525B")
                paint.textSize = 30f
                canvas.drawText("$artist • $durText", card.left + 44f, card.top + 850f, paint)
                paint.color = Color.parseColor("#0F766E")
                paint.textSize = 26f
                canvas.drawText(activeQuote, card.left + 44f, card.top + 910f, paint)
                canvas.restore()
            }

            PosterTemplate.RECEIPT -> {
                val rect = RectF(150f, 180f, w - 150f, h - 180f)
                paint.color = Color.parseColor("#FFFDF8")
                canvas.drawRect(rect, paint)
                paint.color = Color.parseColor("#171717")
                paint.typeface = Typeface.MONOSPACE
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = 46f
                canvas.drawText("AURORA MUSIC RECEIPT", w / 2f, rect.top + 110f, paint)
                paint.textSize = 26f
                canvas.drawText("ORDER #AUR-101  •  AD-FREE", w / 2f, rect.top + 165f, paint)
                canvas.drawText("------------------------------", w / 2f, rect.top + 220f, paint)
                paint.textAlign = Paint.Align.LEFT
                paint.textSize = 34f
                canvas.drawText("01 $title", rect.left + 52f, rect.top + 310f, paint)
                paint.textSize = 26f
                canvas.drawText("   ARTIST : $artist", rect.left + 52f, rect.top + 365f, paint)
                canvas.drawText("   LENGTH : $durText", rect.left + 52f, rect.top + 415f, paint)
                canvas.drawText("   STREAM : AAC LOSSLESS", rect.left + 52f, rect.top + 465f, paint)
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(activeQuote.take(36), w / 2f, rect.top + 610f, paint)
                for (i in 0 until 40) {
                    val bw = if (i % 3 == 0) 10f else 5f
                    val x = rect.left + 120f + i * 13f
                    canvas.drawRect(x, rect.bottom - 220f, x + bw, rect.bottom - 110f, paint)
                }
            }

            PosterTemplate.CD_JEWEL -> {
                val box = RectF(160f, h * 0.2f, w - 160f, h * 0.2f + (w - 320f))
                paint.color = Color.argb(40, 255, 255, 255)
                canvas.drawRoundRect(RectF(box.left - 34f, box.top - 16f, box.right + 16f, box.bottom + 16f), 20f, 20f, paint)
                artworkBitmap?.let { canvas.drawBitmap(it, null, box, paint) }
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
                paint.textSize = 136f
                canvas.drawText("AURORA", w / 2f, 220f, paint)
                paint.textSize = 26f
                paint.color = Color.argb(190, 255, 255, 255)
                canvas.drawText("ISSUE 01  •  MUSIC & CULTURE  •  EDITION 2026", w / 2f, 276f, paint)
                val img = customPhotoBitmap ?: artworkBitmap
                img?.let {
                    canvas.drawBitmap(it, null, RectF(110f, 330f, w - 110f, h - 380f), paint)
                }
                paint.textAlign = Paint.Align.LEFT
                paint.color = Color.WHITE
                paint.textSize = 60f
                canvas.drawText(title, 110f, h - 255f, paint)
                paint.color = Color.parseColor("#6EF3C5")
                paint.textSize = 34f
                canvas.drawText(artist, 110f, h - 195f, paint)
            }

            PosterTemplate.LOCKSCREEN -> {
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                paint.color = Color.argb(225, 255, 255, 255)
                paint.textSize = 34f
                canvas.drawText("Senin, 8 Desember", w / 2f, 235f, paint)
                paint.textSize = 192f
                canvas.drawText("21:08", w / 2f, 420f, paint)
                artworkBitmap?.let {
                    canvas.drawBitmap(it, null, RectF(210f, 510f, w - 210f, 510f + (w - 420f)), paint)
                }
                val card = RectF(96f, h - 410f, w - 96f, h - 155f)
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
                val box = RectF(190f, h * 0.19f, w - 190f, h * 0.19f + 700f)
                artworkBitmap?.let { canvas.drawBitmap(it, null, box, paint) }
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5f
                paint.color = Color.parseColor("#6EF3C5")
                canvas.drawRoundRect(box, 32f, 32f, paint)
                paint.style = Paint.Style.FILL
                drawCenteredCaption(canvas, paint, w, h, title, artist, activeQuote, Color.WHITE, Color.parseColor("#5CE1E6"))
            }
        }

        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.MONOSPACE
        paint.textSize = 22f
        paint.color = if (template == PosterTemplate.RECEIPT) Color.argb(120, 0, 0, 0) else Color.argb(120, 255, 255, 255)
        canvas.drawText("AURORA MUSIC • v1.0.1", w / 2f, h - 42f, paint)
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
        paint.textSize = 54f
        canvas.drawText(title, w / 2f, h * 0.76f, paint)
        paint.color = Color.argb(190, 255, 255, 255)
        paint.textSize = 34f
        canvas.drawText(artist, w / 2f, h * 0.81f, paint)
        paint.color = accentColor
        paint.textSize = 28f
        canvas.drawText(quote, w / 2f, h * 0.865f, paint)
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

        try {
            // Request MP4/AAC specifically so MediaMuxer(MUXER_OUTPUT_MPEG_4) never rejects Opus/WebM!
            val stream = ytClient.resolveMp4AudioStream(track.id)
            val req = Request.Builder().url(stream.streamUrl).header("User-Agent", stream.userAgent).build()
            ytClient.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Audio stream gagal diambil (${resp.code})")
                tmpAudio.outputStream().use { out -> resp.body?.byteStream()?.copyTo(out) }
            }

            val width = 1080
            val height = if (posterBitmap.height <= 1400) 1350 else 1920
            val fps = 24
            val totalFrames = durationSec * fps
            val frameDurationUs = 1_000_000L / fps

            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            val muxer = MediaMuxer(tmpMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var muxerStarted = false

            val audioExtractor = MediaExtractor()
            var hasAudio = false
            runCatching {
                audioExtractor.setDataSource(tmpAudio.absolutePath)
                for (i in 0 until audioExtractor.trackCount) {
                    val fmt = audioExtractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/mp4a")) {
                        audioExtractor.selectTrack(i)
                        audioTrackIndex = muxer.addTrack(fmt)
                        hasAudio = true
                        break
                    }
                }
            }

            val bufferInfo = MediaCodec.BufferInfo()
            val scaledBase = Bitmap.createScaledBitmap(posterBitmap, width, height, true)
            var emittedVideoFrames = 0L

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) encoder.signalEndOfInputStream()
                while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val encodedData = encoder.getOutputBuffer(outIdx)
                            val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (encodedData != null && bufferInfo.size > 0 && muxerStarted && !isConfig) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                bufferInfo.presentationTimeUs = emittedVideoFrames * frameDurationUs
                                emittedVideoFrames++
                                muxer.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            for (frame in 0 until totalFrames) {
                val surfaceCanvas = inputSurface.lockHardwareCanvas()
                try {
                    val progress = frame.toFloat() / totalFrames.toFloat()
                    val zoom = 1.0f + 0.055f * progress
                    surfaceCanvas.drawColor(Color.BLACK)
                    surfaceCanvas.save()
                    surfaceCanvas.scale(zoom, zoom, width / 2f, height / 2f)
                    surfaceCanvas.drawBitmap(scaledBase, 0f, 0f, null)
                    surfaceCanvas.restore()
                } finally {
                    inputSurface.unlockCanvasAndPost(surfaceCanvas)
                }
                drainEncoder(endOfStream = false)
            }
            drainEncoder(endOfStream = true)

            if (hasAudio && muxerStarted && audioTrackIndex >= 0) {
                val startUs = clipStartSeconds.coerceAtLeast(0) * 1_000_000L
                val endUs = startUs + durationSec * 1_000_000L
                audioExtractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                val audioBuf = ByteBuffer.allocate(256 * 1024)
                val audioInfo = MediaCodec.BufferInfo()
                while (true) {
                    val sampleSize = audioExtractor.readSampleData(audioBuf, 0)
                    if (sampleSize < 0) break
                    val sampleTime = audioExtractor.sampleTime
                    if (sampleTime > endUs) break
                    if (sampleTime >= startUs) {
                        audioInfo.offset = 0
                        audioInfo.size = sampleSize
                        audioInfo.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
                        audioInfo.flags = if ((audioExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                        muxer.writeSampleData(audioTrackIndex, audioBuf, audioInfo)
                    }
                    audioExtractor.advance()
                }
            }

            encoder.stop()
            encoder.release()
            audioExtractor.release()
            if (muxerStarted) muxer.stop()
            muxer.release()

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
            runCatching { tmpAudio.delete() }
            runCatching { tmpMp4.delete() }
        }
    }
}
