package com.aurora.music.player

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import com.aurora.music.BuildConfig
import com.aurora.music.MainActivity
import com.aurora.music.model.Track
import com.aurora.music.model.formatDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class DynamicIslandSnapshot(
    val enabled: Boolean = true,
    val track: Track? = null,
    val isPlaying: Boolean = false,
    val currentTimeSeconds: Double = 0.0,
    val durationSeconds: Double = 0.0,
    val accentColorArgb: Int = 0xFF4CC9F0.toInt(),
)

/**
 * Process-wide reactive bridge between [AuroraViewModel] / [AuroraPlayerHolder] and both:
 * - [AuroraDynamicIslandService] (Android system-wide `TYPE_APPLICATION_OVERLAY` iPhone 15 Pro island)
 * - In-app iPhone 15 Pro Dynamic Island fallback when overlay permission hasn't been granted yet.
 */
object AuroraDynamicIslandBridge {
    private val _snapshot = MutableStateFlow(DynamicIslandSnapshot())
    val snapshot: StateFlow<DynamicIslandSnapshot> = _snapshot.asStateFlow()

    @Volatile
    var onTogglePlay: (() -> Unit)? = null

    @Volatile
    var onNext: (() -> Unit)? = null

    @Volatile
    var onPrevious: (() -> Unit)? = null

    fun update(
        enabled: Boolean,
        track: Track?,
        isPlaying: Boolean,
        currentTimeSeconds: Double,
        durationSeconds: Double,
        accentColorArgb: Int = _snapshot.value.accentColorArgb,
    ) {
        _snapshot.value = DynamicIslandSnapshot(
            enabled = enabled,
            track = track,
            isPlaying = isPlaying,
            currentTimeSeconds = currentTimeSeconds,
            durationSeconds = durationSeconds,
            accentColorArgb = accentColorArgb,
        )
    }

    fun updateAccentColor(argb: Int) {
        _snapshot.value = _snapshot.value.copy(accentColorArgb = argb)
    }

    fun canDrawSystemOverlay(context: Context): Boolean {
        return runCatching { Settings.canDrawOverlays(context.applicationContext) }.getOrDefault(false)
    }

    fun syncServiceState(context: Context) {
        val appCtx = context.applicationContext
        val snap = _snapshot.value
        val shouldRun = snap.enabled && snap.track != null && canDrawSystemOverlay(appCtx)
        val intent = Intent(appCtx, AuroraDynamicIslandService::class.java)
        if (shouldRun) {
            runCatching { appCtx.startService(intent) }
        } else {
            runCatching { appCtx.stopService(intent) }
        }
    }

    fun stopService(context: Context) {
        val appCtx = context.applicationContext
        runCatching { appCtx.stopService(Intent(appCtx, AuroraDynamicIslandService::class.java)) }
    }

    private val artworkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * Fetches & downsamples artwork via timed OkHttpClient + two-pass `inSampleSize` decoding
     * to keep Dynamic Island RAM minimal and avoid un-timed `URL.openStream()` hangs.
     */
    suspend fun fetchCompactArtwork(url: String, targetSizePx: Int = 128): Bitmap? = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "AuroraMusic/${BuildConfig.VERSION_NAME}")
                .build()
            val bytes = artworkHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body?.bytes()
            } ?: return@withContext null
            if (bytes.isEmpty()) return@withContext null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@withContext null

            var sample = 1
            while ((srcW / (sample * 2)) >= targetSizePx && (srcH / (sample * 2)) >= targetSizePx) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: return@withContext null
            if (decoded.width == targetSizePx && decoded.height == targetSizePx) {
                decoded
            } else {
                Bitmap.createScaledBitmap(decoded, targetSizePx, targetSizePx, true)
            }
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()
    }

    fun performTogglePlay(context: Context) {
        val cb = onTogglePlay
        if (cb != null) {
            cb()
            return
        }
        runCatching {
            val player = AuroraPlayerHolder.getOrCreatePlayer(context.applicationContext)
            if (player.isPlaying) player.pause() else player.play()
        }
    }

    fun performNext() {
        onNext?.invoke()
    }

    fun performPrevious() {
        onPrevious?.invoke()
    }

    fun openAuroraApp(context: Context) {
        runCatching {
            val intent = Intent(context.applicationContext, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.applicationContext.startActivity(intent)
        }
    }

    /**
     * Extracts a vivid luminous dominant hue from album art so beat-reactive waveform bars
     * glow crisply against the pure OLED black iPhone 15 Pro Dynamic Island capsule.
     */
    fun extractVibrantAccentArgb(bitmap: Bitmap?): Int {
        if (bitmap == null || bitmap.isRecycled) return 0xFF4CC9F0.toInt()
        val small = runCatching { Bitmap.createScaledBitmap(bitmap, 12, 12, true) }.getOrNull()
            ?: return 0xFF4CC9F0.toInt()
        var bestColor = 0xFF4CC9F0.toInt()
        var bestScore = -1f
        val hsv = FloatArray(3)
        try {
            for (y in 1 until 11) {
                for (x in 1 until 11) {
                    val px = small.getPixel(x, y)
                    Color.colorToHSV(px, hsv)
                    val sat = hsv[1]
                    val value = hsv[2]
                    val score = sat * 1.6f + value * 0.6f - abs(value - 0.72f) * 0.5f
                    if (score > bestScore && value > 0.18f) {
                        bestScore = score
                        bestColor = px
                    }
                }
            }
        } finally {
            if (small !== bitmap) runCatching { small.recycle() }
        }
        Color.colorToHSV(bestColor, hsv)
        hsv[1] = hsv[1].coerceIn(0.45f, 0.92f)
        hsv[2] = hsv[2].coerceIn(0.76f, 1.0f)
        return Color.HSVToColor(255, hsv)
    }
}

/**
 * Ultra-lightweight Android System Dynamic Island Overlay Service (iPhone 15 Pro aesthetics):
 * - Pure OLED black pill around the top cutout with rounded artwork + real beat-reactive waveform
 * - Tap to spring-expand into iPhone 15 Pro Now Playing card (artwork, title/artist, progress bar, controls, Open Aurora)
 * - Tap outside or swipe up to collapse; auto-hides cleanly when playback stops/clears
 * - Pure Canvas hardware rendering (<2 MB RAM overhead, zero RenderEffect blur outside app)
 */
class AuroraDynamicIslandService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var islandView: DynamicIslandOverlayView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var artworkFetchJob: Job? = null
    private var loadedArtworkTrackId: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!AuroraDynamicIslandBridge.canDrawSystemOverlay(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as? WindowManager
        attachOverlayView()
        observeState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!AuroraDynamicIslandBridge.canDrawSystemOverlay(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val snap = AuroraDynamicIslandBridge.snapshot.value
        if (!snap.enabled || snap.track == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    private fun attachOverlayView() {
        val wm = windowManager ?: return
        val density = resources.displayMetrics.density
        val compactW = (176f * density).toInt()
        val compactH = (36f * density).toInt()
        val topY = computeTopOffsetPx(density)

        val params = WindowManager.LayoutParams(
            compactW,
            compactH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = topY
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        layoutParams = params

        val view = DynamicIslandOverlayView(
            context = this,
            onRequestWindowSize = { widthPx, heightPx, watchOutside ->
                val lp = layoutParams ?: return@DynamicIslandOverlayView
                val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                lp.width = widthPx
                lp.height = heightPx
                lp.flags = if (watchOutside) {
                    baseFlags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                } else {
                    baseFlags
                }
                runCatching { wm.updateViewLayout(islandView, lp) }
            },
            onTogglePlay = { AuroraDynamicIslandBridge.performTogglePlay(this) },
            onNext = { AuroraDynamicIslandBridge.performNext() },
            onPrevious = { AuroraDynamicIslandBridge.performPrevious() },
            onOpenApp = { AuroraDynamicIslandBridge.openAuroraApp(this) },
        )
        islandView = view
        runCatching { wm.addView(view, params) }
    }

    private fun computeTopOffsetPx(density: Float): Int {
        // Place cleanly at top camera cutout / status bar notch (~6dp below top screen edge)
        return (6f * density).toInt()
    }

    private fun observeState() {
        serviceScope.launch {
            AuroraDynamicIslandBridge.snapshot.collectLatest { snap ->
                val view = islandView ?: return@collectLatest
                if (!snap.enabled || snap.track == null) {
                    view.visibility = View.GONE
                    view.collapseImmediate()
                    return@collectLatest
                }
                view.visibility = View.VISIBLE
                view.updateSnapshot(snap)

                val track = snap.track
                if (track.id != loadedArtworkTrackId) {
                    loadedArtworkTrackId = track.id
                    artworkFetchJob?.cancel()
                    artworkFetchJob = serviceScope.launch {
                        val bmp = AuroraDynamicIslandBridge.fetchCompactArtwork(track.upgradedArtworkUrl(), targetSizePx = 128)
                        val accent = AuroraDynamicIslandBridge.extractVibrantAccentArgb(bmp)
                        AuroraDynamicIslandBridge.updateAccentColor(accent)
                        islandView?.updateArtwork(bmp, accent)
                    }
                }
            }
        }

        serviceScope.launch {
            AuroraPlayerHolder.audioEnergy.collectLatest { energy ->
                val view = islandView ?: return@collectLatest
                if (view.visibility == View.VISIBLE) {
                    view.updateAudioEnergy(energy)
                }
            }
        }
    }

    override fun onDestroy() {
        artworkFetchJob?.cancel()
        serviceScope.cancel()
        islandView?.let { v ->
            v.releaseResources()
            runCatching { windowManager?.removeViewImmediate(v) }
        }
        islandView = null
        layoutParams = null
        windowManager = null
        super.onDestroy()
    }
}

private class DynamicIslandOverlayView(
    context: Context,
    private val onRequestWindowSize: (widthPx: Int, heightPx: Int, watchOutside: Boolean) -> Unit,
    private val onTogglePlay: () -> Unit,
    private val onNext: () -> Unit,
    private val onPrevious: () -> Unit,
    private val onOpenApp: () -> Unit,
) : View(context) {

    private val density = resources.displayMetrics.density
    private val screenW = resources.displayMetrics.widthPixels
    private val compactW = (176f * density).toInt()
    private val compactH = (36f * density).toInt()
    private val expandedW = min((344f * density).toInt(), (screenW - 24f * density).toInt().coerceAtLeast(compactW))
    private val expandedH = (168f * density).toInt()
    private val overshootMarginPx = (10f * density).toInt()
    private val expandedWindowW = min(expandedW + overshootMarginPx * 2, screenW)
    private val expandedWindowH = expandedH + overshootMarginPx

    private var snapshot = DynamicIslandSnapshot()
    private var artworkBitmap: Bitmap? = null
    private var accentColor: Int = 0xFF4CC9F0.toInt()
    private var audioEnergy: Float = 0f
    private var wavePhase: Float = 0f

    private var isExpanded = false
    private var expandFraction = 0f
    private var morphAnimator: ValueAnimator? = null

    private var touchDownX = 0f
    private var touchDownY = 0f
    private var touchHandledDrag = false

    // Hit rectangles inside expanded card
    private val artHeaderRect = RectF()
    private val prevRect = RectF()
    private val playRect = RectF()
    private val nextRect = RectF()
    private val openRect = RectF()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.85f * density
        color = Color.argb(46, 255, 255, 255)
    }
    private val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 255, 255) }
    private val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val btnBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(34, 255, 255, 255) }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textSize = 14.5f * density
    }
    private val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 255, 255, 255)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textSize = 12.2f * density
    }
    private val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(150, 255, 255, 255)
        typeface = Typeface.MONOSPACE
        textSize = 10.5f * density
    }
    private val chipPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textSize = 11f * density
        textAlign = Paint.Align.CENTER
    }
    private val cardRect = RectF()
    private val rimRect = RectF()
    private val artDstRect = RectF()
    private val barTrackRect = RectF()
    private val barFillRect = RectF()
    private val pauseBar1Rect = RectF()
    private val pauseBar2Rect = RectF()
    private val waveBarRect = RectF()
    private val clipPath = Path()
    private val artClipPath = Path()
    private val playTriPath = Path()
    private val skipTriPath = Path()
    private val srcRect = Rect()
    private val waveBaseProfile = floatArrayOf(0.42f, 0.78f, 1.0f, 0.72f, 0.48f)
    private val wavePhaseOffsets = floatArrayOf(0.0f, 1.15f, 2.3f, 3.45f, 4.6f)

    fun updateSnapshot(next: DynamicIslandSnapshot) {
        snapshot = next
        accentColor = next.accentColorArgb
        if (!next.isPlaying) {
            audioEnergy = 0f
        }
        invalidate()
    }

    fun updateArtwork(bmp: Bitmap?, accent: Int) {
        // Never call recycle() synchronously while a hardware DisplayList may still reference the previous Bitmap
        artworkBitmap = bmp
        accentColor = accent
        invalidate()
    }

    fun updateAudioEnergy(energy: Float) {
        val clamped = if (snapshot.isPlaying) energy.coerceIn(0f, 1f) else 0f
        audioEnergy = clamped
        if (snapshot.isPlaying) {
            wavePhase += 0.34f + clamped * 0.45f
            if (wavePhase > 628f) wavePhase -= 628f
        }
        invalidate()
    }

    fun collapseImmediate() {
        morphAnimator?.cancel()
        morphAnimator = null
        isExpanded = false
        expandFraction = 0f
        onRequestWindowSize(compactW, compactH, false)
        invalidate()
    }

    fun setExpanded(expand: Boolean) {
        if (isExpanded == expand && morphAnimator?.isRunning != true) return
        isExpanded = expand
        morphAnimator?.cancel()
        if (expand) {
            onRequestWindowSize(expandedWindowW, expandedWindowH, true)
        }
        val start = expandFraction
        val target = if (expand) 1f else 0f
        morphAnimator = ValueAnimator.ofFloat(start, target).apply {
            duration = if (expand) 300L else 220L
            interpolator = if (expand) OvershootInterpolator(0.75f) else DecelerateInterpolator(1.8f)
            addUpdateListener { anim ->
                expandFraction = (anim.animatedValue as Float).coerceIn(0f, 1.04f)
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    expandFraction = target
                    if (!isExpanded) {
                        onRequestWindowSize(compactW, compactH, false)
                    }
                    invalidate()
                }
            })
            start()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> {
                if (isExpanded) {
                    setExpanded(false)
                }
                return true
            }
            MotionEvent.ACTION_DOWN -> {
                touchDownX = event.x
                touchDownY = event.y
                touchHandledDrag = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isExpanded && !touchHandledDrag) {
                    val dy = event.y - touchDownY
                    if (dy < -24f * density) {
                        touchHandledDrag = true
                        setExpanded(false)
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (touchHandledDrag) return true
                val dx = abs(event.x - touchDownX)
                val dy = abs(event.y - touchDownY)
                if (dx < 16f * density && dy < 16f * density) {
                    handleTap(event.x, event.y)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleTap(x: Float, y: Float) {
        if (!isExpanded) {
            setExpanded(true)
            return
        }
        when {
            prevRect.contains(x, y) -> onPrevious()
            playRect.contains(x, y) -> onTogglePlay()
            nextRect.contains(x, y) -> onNext()
            openRect.contains(x, y) || artHeaderRect.contains(x, y) -> {
                setExpanded(false)
                onOpenApp()
            }
            else -> setExpanded(false)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t = expandFraction.coerceIn(0f, 1.04f)
        val clampedT = t.coerceIn(0f, 1f)

        val maxW = width.toFloat().coerceAtLeast(1f)
        val maxH = height.toFloat().coerceAtLeast(1f)
        val curW = (compactW + (expandedW - compactW) * t).coerceIn(1f, maxW)
        val curH = (compactH + (expandedH - compactH) * t).coerceIn(1f, maxH)
        val left = (maxW - curW) * 0.5f
        val top = 0f
        cardRect.set(left, top, left + curW, top + curH)

        val radius = (compactH * 0.5f) + ((36f * density) - compactH * 0.5f) * clampedT

        // Pure OLED black iPhone 15 Pro island body + subtle glass rim
        canvas.drawRoundRect(cardRect, radius, radius, bgPaint)
        rimPaint.color = Color.argb((38 + 20 * clampedT).toInt(), 255, 255, 255)
        val rimInset = density * 0.5f
        rimRect.set(cardRect.left + rimInset, cardRect.top + rimInset, cardRect.right - rimInset, cardRect.bottom - rimInset)
        canvas.drawRoundRect(rimRect, radius, radius, rimPaint)

        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(cardRect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)

        if (clampedT < 0.35f) {
            val compactAlpha = ((1f - clampedT / 0.35f) * 255f).toInt().coerceIn(0, 255)
            drawCompactContent(canvas, cardRect, compactAlpha)
        }
        if (clampedT > 0.25f) {
            val expAlpha = (((clampedT - 0.25f) / 0.75f) * 255f).toInt().coerceIn(0, 255)
            drawExpandedContent(canvas, cardRect, expAlpha)
        }
        canvas.restore()
    }

    private fun drawCompactContent(canvas: Canvas, bounds: RectF, alpha: Int) {
        val artSize = 22f * density
        val padX = 8f * density
        val artLeft = bounds.left + padX
        val artTop = bounds.centerY() - artSize * 0.5f
        artDstRect.set(artLeft, artTop, artLeft + artSize, artTop + artSize)
        drawRoundedArtwork(canvas, artDstRect, 6f * density, alpha)

        // Right-side beat-reactive 5-bar waveform colored from dominant album hue
        val waveW = 28f * density
        val waveRight = bounds.right - 10f * density
        drawWaveformBars(
            canvas = canvas,
            left = waveRight - waveW,
            centerY = bounds.centerY(),
            maxHeight = 14f * density,
            barWidth = 2.6f * density,
            gap = 3.2f * density,
            alpha = alpha,
        )
    }

    private fun drawExpandedContent(canvas: Canvas, bounds: RectF, alpha: Int) {
        val pad = 16f * density
        val artSize = 52f * density
        artDstRect.set(bounds.left + pad, bounds.top + pad, bounds.left + pad + artSize, bounds.top + pad + artSize)
        drawRoundedArtwork(canvas, artDstRect, 14f * density, alpha)

        // Top-right waveform
        val waveW = 30f * density
        val waveLeft = bounds.right - pad - waveW
        drawWaveformBars(
            canvas = canvas,
            left = waveLeft,
            centerY = artDstRect.centerY(),
            maxHeight = 18f * density,
            barWidth = 3f * density,
            gap = 3.4f * density,
            alpha = alpha,
        )

        // Title & artist
        val textLeft = artDstRect.right + 12f * density
        val textMaxW = max(20f, waveLeft - textLeft - 10f * density)
        val track = snapshot.track
        val titleStr = TextUtils.ellipsize(track?.title.orEmpty(), titlePaint, textMaxW, TextUtils.TruncateAt.END).toString()
        val artistStr = TextUtils.ellipsize(track?.artist.orEmpty(), artistPaint, textMaxW, TextUtils.TruncateAt.END).toString()

        titlePaint.alpha = alpha
        artistPaint.alpha = (alpha * 0.70f).toInt()
        canvas.drawText(titleStr, textLeft, artDstRect.top + 22f * density, titlePaint)
        canvas.drawText(artistStr, textLeft, artDstRect.top + 41f * density, artistPaint)

        artHeaderRect.set(bounds.left + pad, bounds.top + pad, waveLeft - 4f * density, artDstRect.bottom + 4f * density)

        // Live Progress Bar + Timestamps
        val barTop = artDstRect.bottom + 18f * density
        val barH = 4.2f * density
        val dur = snapshot.durationSeconds.coerceAtLeast(1.0)
        val cur = snapshot.currentTimeSeconds.coerceIn(0.0, dur)
        val ratio = (cur / dur).toFloat().coerceIn(0f, 1f)

        val timeW = 36f * density
        val barLeft = bounds.left + pad + timeW
        val barRight = bounds.right - pad - timeW
        val barW = max(24f, barRight - barLeft)

        timePaint.alpha = (alpha * 0.68f).toInt()
        timePaint.textAlign = Paint.Align.LEFT
        canvas.drawText(formatDuration(cur), bounds.left + pad, barTop + 5f * density, timePaint)
        timePaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("-${formatDuration((dur - cur).coerceAtLeast(0.0))}", bounds.right - pad, barTop + 5f * density, timePaint)

        barTrackPaint.alpha = (alpha * 0.24f).toInt()
        barFillPaint.alpha = alpha
        barTrackRect.set(barLeft, barTop, barRight, barTop + barH)
        barFillRect.set(barLeft, barTop, barLeft + barW * ratio, barTop + barH)
        canvas.drawRoundRect(barTrackRect, barH * 0.5f, barH * 0.5f, barTrackPaint)
        canvas.drawRoundRect(barFillRect, barH * 0.5f, barH * 0.5f, barFillPaint)

        // Bottom Transport Row: Prev | Play/Pause | Next | Open Aurora
        val ctrlY = bounds.bottom - 34f * density
        val cx = bounds.centerX() - 18f * density
        val spacing = 54f * density

        iconPaint.alpha = alpha
        btnBgPaint.alpha = (alpha * 0.16f).toInt()

        // Prev
        val prevCx = cx - spacing
        prevRect.set(prevCx - 24f * density, ctrlY - 22f * density, prevCx + 24f * density, ctrlY + 22f * density)
        drawSkipIcon(canvas, prevCx, ctrlY, 9.5f * density, forward = false, alpha = alpha)

        // Play / Pause circle
        playRect.set(cx - 24f * density, ctrlY - 22f * density, cx + 24f * density, ctrlY + 22f * density)
        canvas.drawCircle(cx, ctrlY, 20f * density, btnBgPaint)
        if (snapshot.isPlaying) {
            val bw = 3.5f * density
            val bh = 8.5f * density
            pauseBar1Rect.set(cx - bw * 1.55f, ctrlY - bh, cx - bw * 0.55f, ctrlY + bh)
            pauseBar2Rect.set(cx + bw * 0.55f, ctrlY - bh, cx + bw * 1.55f, ctrlY + bh)
            canvas.drawRoundRect(pauseBar1Rect, bw * 0.4f, bw * 0.4f, iconPaint)
            canvas.drawRoundRect(pauseBar2Rect, bw * 0.4f, bw * 0.4f, iconPaint)
        } else {
            playTriPath.reset()
            playTriPath.moveTo(cx + 7.5f * density, ctrlY)
            playTriPath.lineTo(cx - 5.5f * density, ctrlY - 8.5f * density)
            playTriPath.lineTo(cx - 5.5f * density, ctrlY + 8.5f * density)
            playTriPath.close()
            canvas.drawPath(playTriPath, iconPaint)
        }

        // Next
        val nextCx = cx + spacing
        nextRect.set(nextCx - 24f * density, ctrlY - 22f * density, nextCx + 24f * density, ctrlY + 22f * density)
        drawSkipIcon(canvas, nextCx, ctrlY, 9.5f * density, forward = true, alpha = alpha)

        // Open Aurora pill button on right
        val pillW = 62f * density
        val pillH = 28f * density
        openRect.set(bounds.right - pad - pillW, ctrlY - pillH * 0.5f, bounds.right - pad, ctrlY + pillH * 0.5f)
        btnBgPaint.alpha = (alpha * 0.18f).toInt()
        canvas.drawRoundRect(openRect, pillH * 0.5f, pillH * 0.5f, btnBgPaint)
        chipPaint.alpha = alpha
        canvas.drawText("Aurora", openRect.centerX(), openRect.centerY() + 4f * density, chipPaint)
    }

    private fun drawRoundedArtwork(canvas: Canvas, dst: RectF, radius: Float, alpha: Int) {
        val bmp = artworkBitmap
        canvas.save()
        artClipPath.reset()
        artClipPath.addRoundRect(dst, radius, radius, Path.Direction.CW)
        canvas.clipPath(artClipPath)
        if (bmp != null && !bmp.isRecycled) {
            artPaint.alpha = alpha
            srcRect.set(0, 0, bmp.width, bmp.height)
            canvas.drawBitmap(bmp, srcRect, dst, artPaint)
        } else {
            btnBgPaint.alpha = (alpha * 0.35f).toInt()
            canvas.drawRect(dst, btnBgPaint)
        }
        canvas.restore()
    }

    private fun drawWaveformBars(
        canvas: Canvas,
        left: Float,
        centerY: Float,
        maxHeight: Float,
        barWidth: Float,
        gap: Float,
        alpha: Int,
    ) {
        val barCount = 5
        val r = Color.red(accentColor)
        val g = Color.green(accentColor)
        val b = Color.blue(accentColor)
        wavePaint.color = Color.argb(alpha, r, g, b)

        for (i in 0 until barCount) {
            val hFrac = if (snapshot.isPlaying) {
                val harmonic = 0.5f + 0.5f * sin((wavePhase + wavePhaseOffsets[i]).toDouble()).toFloat()
                val energyLift = 0.22f + audioEnergy * 0.78f
                (0.24f + waveBaseProfile[i] * energyLift * (0.45f + 0.55f * harmonic)).coerceIn(0.20f, 1.0f)
            } else {
                0.22f
            }
            val barH = maxHeight * hFrac
            val x = left + i * (barWidth + gap)
            waveBarRect.set(x, centerY - barH * 0.5f, x + barWidth, centerY + barH * 0.5f)
            canvas.drawRoundRect(waveBarRect, barWidth * 0.5f, barWidth * 0.5f, wavePaint)
        }
    }

    private fun drawSkipIcon(canvas: Canvas, cx: Float, cy: Float, h: Float, forward: Boolean, alpha: Int) {
        iconPaint.alpha = alpha
        val dir = if (forward) 1f else -1f
        val w = h * 0.86f
        for (i in 0..1) {
            val offset = if (i == 0) -w * 0.52f else w * 0.44f
            val ox = cx + offset * dir
            skipTriPath.reset()
            skipTriPath.moveTo(ox + w * 0.52f * dir, cy)
            skipTriPath.lineTo(ox - w * 0.46f * dir, cy - h * 0.68f)
            skipTriPath.lineTo(ox - w * 0.46f * dir, cy + h * 0.68f)
            skipTriPath.close()
            canvas.drawPath(skipTriPath, iconPaint)
        }
    }

    fun releaseResources() {
        morphAnimator?.cancel()
        morphAnimator = null
        artworkBitmap = null
    }
}
