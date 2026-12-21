package com.aurora.music.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aurora.music.model.LiquidGlassConfig
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Aurora v1.6.0 — 1:1 Kotlin spring-physics port of iOS v1.6.0 `LiquidLoupePhysics.swift`:
 * - Pill Position Spring: stiff 520/285, damp 32/18.8 with exponential damping
 * - Inflate / Deflate Morph Spring: stiff 360/240, damp 18.5/21
 * - Velocity-Driven Jelly Squash & Stretch: desired = min(0.28, speed / 1550 * jelly), stiff 320, damp 17.5
 * - Whole-dock asymptotic rubber-band edge overscroll (`barOverscrollXDp`, `barElasticScaleX/Y`) + tap-settle (`barTapScale`)
 * - Mini-player tactile press spring (0.972, 100% ZERO water ripple!)
 * - Auto-suspends frame loop at 0% CPU once all springs settle!
 *
 * KOTLIN JVM SETTER CLASH GUARD: Never declare `fun setX(...)` matching any `var x` / `var isX` property.
 */
@Stable
class LiquidLoupePhysics(initialTabIndex: Int = 0) {
    companion object {
        const val TAB_COUNT: Int = 4
        const val MAX_DOCK_WIDTH_DP: Float = 368f
        const val DOCK_HORIZONTAL_PADDING_DP: Float = 14f
        const val BAR_HORIZONTAL_INSET_DP: Float = 4f
        const val BAR_HEIGHT_DP: Float = 62f
        const val TRACK_HEIGHT_DP: Float = 56f
        const val MINI_HEIGHT_DP: Float = 60f
        const val DOCK_GAP_DP: Float = 10f
        const val STRIP_HEADROOM_ABOVE_MINI_DP: Float = 34f
        const val LOUPE_BASE_WIDTH_DP: Float = 114f
        const val LOUPE_BASE_HEIGHT_DP: Float = 80f
        const val MAX_BAR_OVERSCROLL_DP: Float = 14f

        fun bottomMarginDp(navBarInsetDp: Float): Float =
            max(navBarInsetDp - 10f, 16f)

        fun stripHeightDp(navBarInsetDp: Float): Float =
            bottomMarginDp(navBarInsetDp) + BAR_HEIGHT_DP + DOCK_GAP_DP + MINI_HEIGHT_DP + STRIP_HEADROOM_ABOVE_MINI_DP

        fun dockWidthDp(containerWidthDp: Float): Float =
            min(MAX_DOCK_WIDTH_DP, max(240f, containerWidthDp - DOCK_HORIZONTAL_PADDING_DP * 2f))
    }

    // Measured track width in dp (360dp max, matching iOS `min(360pt, 100vw - 36pt)`)
    var trackWidthDp: Float by mutableFloatStateOf(360f)
        private set

    // Spring-simulated optical state (all in dp / normalized units)
    var posDp: Float by mutableFloatStateOf(0f)
        private set
    var morph: Float by mutableFloatStateOf(0f)
        private set
    var squash: Float by mutableFloatStateOf(0f)
        private set
    var hoveredIndex: Int? by mutableStateOf(null)
        private set
    var activeIndex: Int by mutableIntStateOf(initialTabIndex.coerceIn(0, TAB_COUNT - 1))
        private set
    var isAnimating: Boolean by mutableStateOf(false)
        private set
    var isInteracting: Boolean by mutableStateOf(false)
        private set

    // Whole-dock asymptotic rubber-band edge overscroll & subtle tap-settle (WhatsApp/Instagram elastic feel)
    var barOverscrollXDp: Float by mutableFloatStateOf(0f)
        private set
    var barElasticScaleX: Float by mutableFloatStateOf(1.0f)
        private set
    var barElasticScaleY: Float by mutableFloatStateOf(1.0f)
        private set
    var barTapScale: Float by mutableFloatStateOf(1.0f)
        private set

    // Tactile press feedback (clean spring without water ripple)
    var isMiniPlayerPressed: Boolean by mutableStateOf(false)
        private set
    var miniPressScale: Float by mutableFloatStateOf(1.0f)
        private set
    var tabTapBounceIndex: Int? by mutableStateOf(null)
        private set

    // Internal simulation variables
    private var posTargetDp: Float = 0f
    private var posVel: Float = 0f
    private var morphTarget: Float = 0f
    private var morphVel: Float = 0f
    private var squashVel: Float = 0f
    private var barOverscrollTargetDp: Float = 0f
    private var barOverscrollVel: Float = 0f
    private var barTapScaleVel: Float = 0f
    private var barTapDipRemaining: Float = 0f
    private var miniPressScaleVel: Float = 0f
    private var flightBoost: Float = 0f
    private var tabBounceRemaining: Float = 0f
    private var isPointerDown: Boolean = false
    private var isDragging: Boolean = false
    private var startXDp: Float = 0f
    private var hasSyncedInitialPos: Boolean = false

    init {
        val initialPos = activeIndex * (360f / TAB_COUNT)
        posDp = initialPos
        posTargetDp = initialPos
    }

    val tabWidthDp: Float
        get() = max(1f, trackWidthDp / TAB_COUNT.toFloat())

    /**
     * Dynamically adapts Loupe width on compact 360dp phones while staying exact 114dp on 360dp+ tracks.
     */
    val loupeBaseWidthDp: Float
        get() = (tabWidthDp * 1.27f).coerceIn(92f, LOUPE_BASE_WIDTH_DP)

    val loupeHalfWidthDp: Float
        get() = loupeBaseWidthDp * 0.5f

    val clampedMorph: Float
        get() = morph.coerceIn(0f, 1f)

    val wantsLoupeRender: Boolean
        get() = clampedMorph > 0.002f || isPointerDown || flightBoost > 0f

    val restPillOpacity: Float
        get() = max(0f, 1f - clampedMorph * 1.6f)

    val restPillScaleX: Float
        get() = 1f + squash * 0.45f

    val restPillScaleY: Float
        get() = 1f - squash * 0.20f

    fun loupeScaleX(loupePop: Float): Float {
        val baseScale = 0.76f + morph * (loupePop - 0.76f)
        return max(0.70f, baseScale * (1f + squash))
    }

    fun loupeScaleY(loupePop: Float): Float {
        val baseScale = 0.76f + morph * (loupePop - 0.76f)
        return max(0.68f, baseScale * (1f - squash * 0.38f))
    }

    fun loupeCenterXDp(containerWidthDp: Float): Float {
        val dockW = dockWidthDp(containerWidthDp)
        val actualTrackW = max(40f, dockW - BAR_HORIZONTAL_INSET_DP * 2f)
        val trackLeft = (containerWidthDp - actualTrackW) * 0.5f
        return trackLeft + posDp + (actualTrackW / TAB_COUNT.toFloat()) * 0.5f + barOverscrollXDp
    }

    fun updateTrackWidthDp(newWidthDp: Float, alwaysShowLens: Boolean) {
        if (!newWidthDp.isFinite() || newWidthDp <= 40f) return
        val changed = abs(newWidthDp - trackWidthDp) > 0.5f
        if (!changed && hasSyncedInitialPos) return
        trackWidthDp = newWidthDp
        hasSyncedInitialPos = true
        val exactX = activeIndex * tabWidthDp
        posDp = exactX
        posTargetDp = exactX
        posVel = 0f
        if (alwaysShowLens) {
            morph = 1f
            morphTarget = 1f
            isAnimating = true
        }
    }

    fun syncExternalTabSelection(index: Int) {
        val clamped = index.coerceIn(0, TAB_COUNT - 1)
        if (clamped == activeIndex) return
        activeIndex = clamped
        if (!isPointerDown) {
            posTargetDp = clamped * tabWidthDp
            flightBoost = 0.28f
            isAnimating = true
        }
    }

    fun onConfigChanged(alwaysShowLens: Boolean) {
        if ((alwaysShowLens && morph < 0.99f) || (!alwaysShowLens && morph > 0.01f && !isPointerDown)) {
            isAnimating = true
        }
    }

    fun updateMiniPlayerPressed(pressed: Boolean) {
        isMiniPlayerPressed = pressed
        isInteracting = isPointerDown || isDragging || isMiniPlayerPressed
        isAnimating = true
    }

    fun triggerTabPop(index: Int) {
        tabTapBounceIndex = index
        tabBounceRemaining = 0.19f
        isAnimating = true
    }

    // MARK: - Pointer / Touch Interaction (1:1 iOS v1.6.0 LiquidLoupePhysics)

    fun handleDragChanged(localXDp: Float, onTabHovered: (Int) -> Unit) {
        if (!localXDp.isFinite()) return
        if (!isPointerDown) {
            isPointerDown = true
            isDragging = false
            isInteracting = true
            startXDp = localXDp
            barTapDipRemaining = 0.07f
            val left = localXToPillLeft(localXDp)
            val pressedIdx = slotIndexForPillLeft(left)
            hoveredIndex = pressedIdx
            if (pressedIdx != activeIndex) {
                posTargetDp = pressedIdx * tabWidthDp
            }
            updateOverscrollTarget(localXDp)
            isAnimating = true
            return
        }

        if (!isDragging && abs(localXDp - startXDp) > 4f) {
            isDragging = true
            isInteracting = true
        }

        if (isDragging) {
            val left = localXToPillLeft(localXDp)
            posTargetDp = left
            updateOverscrollTarget(localXDp)
            val idx = slotIndexForPillLeft(left)
            if (hoveredIndex != idx) {
                hoveredIndex = idx
                onTabHovered(idx)
            }
            isAnimating = true
        }
    }

    fun handleDragEnded(localXDp: Float, onCommitTab: (Int) -> Unit) {
        if (!isPointerDown) return
        if (!localXDp.isFinite()) {
            cancelActiveTouch()
            return
        }
        isPointerDown = false
        val wasDragging = isDragging
        isDragging = false
        isInteracting = isMiniPlayerPressed
        barOverscrollTargetDp = 0f

        val left = localXToPillLeft(localXDp)
        val targetIdx = slotIndexForPillLeft(left)

        if (!wasDragging) {
            barTapDipRemaining = 0.085f
            if (targetIdx == activeIndex) {
                flightBoost = max(flightBoost, 0.14f)
            }
        }

        val switched = targetIdx != activeIndex
        activeIndex = targetIdx
        hoveredIndex = null
        posTargetDp = targetIdx * tabWidthDp
        if (!wasDragging && switched) {
            flightBoost = 0.28f
        }
        onCommitTab(targetIdx)
        isAnimating = true
    }

    fun cancelActiveTouch() {
        if (!isPointerDown) return
        isPointerDown = false
        isDragging = false
        isInteracting = isMiniPlayerPressed
        hoveredIndex = null
        barOverscrollTargetDp = 0f
        barTapDipRemaining = 0f
        posTargetDp = activeIndex * tabWidthDp
        isAnimating = true
    }

    private fun updateOverscrollTarget(localXDp: Float) {
        if (!localXDp.isFinite()) return
        val tw = tabWidthDp
        val desired = localXDp - tw * 0.5f
        val maxLeft = max(0f, trackWidthDp - tw)
        barOverscrollTargetDp = when {
            desired < 0f -> {
                val excess = -desired
                -(MAX_BAR_OVERSCROLL_DP * (1f - exp((-excess / 56f).toDouble()).toFloat()))
            }
            desired > maxLeft -> {
                val excess = desired - maxLeft
                MAX_BAR_OVERSCROLL_DP * (1f - exp((-excess / 56f).toDouble()).toFloat())
            }
            else -> 0f
        }
    }

    private fun localXToPillLeft(localXDp: Float): Float {
        if (!localXDp.isFinite()) return activeIndex * tabWidthDp
        val tw = tabWidthDp
        var desired = localXDp - tw * 0.5f
        val maxLeft = max(0f, trackWidthDp - tw)
        if (desired < 0f) {
            desired *= 0.22f
        } else if (desired > maxLeft) {
            desired = maxLeft + (desired - maxLeft) * 0.22f
        }
        return desired
    }

    private fun slotIndexForPillLeft(leftDp: Float): Int {
        val tw = tabWidthDp
        val raw = floor((leftDp + tw * 0.5f) / tw).toInt()
        return raw.coerceIn(0, TAB_COUNT - 1)
    }

    /**
     * Advances springs by [dtSec] (clamped 0.001..0.032s) and automatically clears [isAnimating]
     * once every spring settles so idle frame cost is 0% CPU.
     */
    fun step(dtSec: Float, config: LiquidGlassConfig) {
        val dt = dtSec.coerceIn(0.001f, 0.032f)
        val alwaysLens = config.alwaysShowLens
        val jelly = config.jelly

        // 1. Pill Position Spring (1:1 iOS v1.6.0: drag 520/32, release 285/18.8)
        val posStiff = if (isDragging) 520.0 else 285.0
        val posDamp = if (isDragging) 32.0 else 18.8
        val posVelNext = (posVel + (posTargetDp - posDp) * posStiff * dt) * exp(-posDamp * dt)
        posVel = posVelNext.toFloat()
        posDp += posVel * dt

        if (flightBoost > 0f) {
            flightBoost = max(0f, flightBoost - dt)
        }

        if (tabBounceRemaining > 0f) {
            tabBounceRemaining = max(0f, tabBounceRemaining - dt)
            if (tabBounceRemaining <= 0f) {
                tabTapBounceIndex = null
            }
        }

        if (barTapDipRemaining > 0f) {
            barTapDipRemaining = max(0f, barTapDipRemaining - dt)
        }

        val speed = abs(posVel.toDouble())
        val distToTarget = abs((posTargetDp - posDp).toDouble())
        val isSettling = distToTarget > 1.2 || speed > 20.0
        val wantLens = alwaysLens || isPointerDown || flightBoost > 0f || (morph > 0.2f && isSettling)

        // 2. Inflate / Deflate Morph Spring (1:1 iOS v1.6.0: inflate 360/18.5, deflate 240/21)
        morphTarget = if (wantLens) 1.0f else 0.0f
        val morphStiff = if (wantLens) 360.0 else 240.0
        val morphDamp = if (wantLens) 18.5 else 21.0
        val morphVelNext = (morphVel + (morphTarget - morph) * morphStiff * dt) * exp(-morphDamp * dt)
        morphVel = morphVelNext.toFloat()
        morph += morphVel * dt

        // 3. Velocity-Driven Jelly Squash & Stretch Spring (1:1 iOS v1.6.0: 320/17.5)
        val desiredSquash = min(0.28, (speed / 1550.0) * jelly.toDouble())
        val squashVelNext = (squashVel + (desiredSquash - squash) * 320.0 * dt) * exp(-17.5 * dt)
        squashVel = squashVelNext.toFloat()
        squash += squashVel * dt

        // 4. Whole-Dock Asymptotic Rubber-Band Overscroll Spring
        val overStiff = if (isDragging) 420.0 else 280.0
        val overDamp = if (isDragging) 28.0 else 19.5
        val overVelNext = (barOverscrollVel + (barOverscrollTargetDp - barOverscrollXDp) * overStiff * dt) * exp(-overDamp * dt)
        barOverscrollVel = overVelNext.toFloat()
        barOverscrollXDp += barOverscrollVel * dt
        val overNorm = (abs(barOverscrollXDp) / MAX_BAR_OVERSCROLL_DP).coerceIn(0f, 1.25f)
        barElasticScaleX = 1.0f + overNorm * 0.026f
        barElasticScaleY = 1.0f - overNorm * 0.016f

        // 5. Subtle Bar Tap-Settle Spring
        val tapTarget = if (barTapDipRemaining > 0f) 0.984f else 1.0f
        val tapVelNext = (barTapScaleVel + (tapTarget - barTapScale) * 440.0 * dt) * exp(-24.0 * dt)
        barTapScaleVel = tapVelNext.toFloat()
        barTapScale += barTapScaleVel * dt

        // 6. Mini-Player Tactile Press Spring (clean press without water ripple)
        val isHoldingAny = isPointerDown || isMiniPlayerPressed
        val miniTarget = if (isMiniPlayerPressed) 0.972f else 1.0f
        val miniVelNext = (miniPressScaleVel + (miniTarget - miniPressScale) * 420.0 * dt) * exp(-26.0 * dt)
        miniPressScaleVel = miniVelNext.toFloat()
        miniPressScale += miniPressScaleVel * dt

        // Auto-pause once completely settled -> 0% idle CPU
        val posSettled = distToTarget < 0.05 && speed < 0.4
        val morphSettled = abs(morphTarget - morph) < 0.002f && abs(morphVel) < 0.01f
        val squashSettled = abs(squash) < 0.001f && abs(squashVel) < 0.01f
        val overSettled = abs(barOverscrollTargetDp - barOverscrollXDp) < 0.04f && abs(barOverscrollVel) < 0.25f
        val tapSettled = abs(tapTarget - barTapScale) < 0.0008f && abs(barTapScaleVel) < 0.005f
        val miniSettled = abs(miniTarget - miniPressScale) < 0.0008f && abs(miniPressScaleVel) < 0.005f

        if (!isHoldingAny && flightBoost <= 0f && tabBounceRemaining <= 0f && barTapDipRemaining <= 0f &&
            posSettled && morphSettled && squashSettled && overSettled && tapSettled && miniSettled
        ) {
            miniPressScale = miniTarget
            miniPressScaleVel = 0f
            barOverscrollXDp = 0f
            barOverscrollVel = 0f
            barElasticScaleX = 1.0f
            barElasticScaleY = 1.0f
            barTapScale = 1.0f
            barTapScaleVel = 0f
            posDp = posTargetDp
            posVel = 0f
            morph = morphTarget
            morphVel = 0f
            squash = 0f
            squashVel = 0f
            isAnimating = false
        }
    }
}
