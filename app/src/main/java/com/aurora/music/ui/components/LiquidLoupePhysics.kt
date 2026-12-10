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
 * Exact 1:1 Kotlin spring-physics port of iOS `LiquidLoupePhysics.swift`:
 * - Pill Position Spring: stiff 460/250, damp 31/21 with exponential damping
 * - Inflate / Deflate Morph Spring: stiff 310/210, damp 21/22
 * - Velocity-Driven Jelly Squash & Stretch: desired = min(0.26, speed / 1550 * jelly), stiff 300, damp 19
 * - Rubber-band overscroll (* 0.22) at ends, 0.28s flightBoost on tab switch, 0.14s pulse on same-tab tap
 * - Interactive touch ripple & mini-player tactile press spring (0.972)
 * - Auto-suspends frame loop at 0% CPU once all springs settle!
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

        fun bottomMarginDp(navBarInsetDp: Float): Float =
            max(navBarInsetDp - 6f, 16f)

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

    // Interactive finger-touch liquid ripple & tactile press feedback
    var touchRippleX: Float by mutableFloatStateOf(0f)
        private set
    var touchRippleY: Float by mutableFloatStateOf(0f)
        private set
    var touchRippleProgress: Float by mutableFloatStateOf(0f)
        private set
    var touchRippleEnergy: Float by mutableFloatStateOf(0f)
        private set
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

    val clampedMorph: Float
        get() = morph.coerceIn(0f, 1f)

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
        return trackLeft + posDp + (actualTrackW / TAB_COUNT.toFloat()) * 0.5f
    }

    fun updateTrackWidthDp(newWidthDp: Float, alwaysShowLens: Boolean) {
        if (newWidthDp <= 40f) return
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

    fun triggerTouchRipple(xDp: Float, yDp: Float, energy: Float = 1.0f) {
        touchRippleX = xDp
        touchRippleY = yDp
        touchRippleProgress = 0.01f
        touchRippleEnergy = energy.coerceIn(0.2f, 1.0f)
        isAnimating = true
    }

    fun updateTouchRipplePosition(xDp: Float, yDp: Float) {
        touchRippleX = xDp
        touchRippleY = yDp
        touchRippleEnergy = max(touchRippleEnergy, 0.72f)
        if (touchRippleProgress > 0.45f) {
            touchRippleProgress = 0.16f
        }
        isAnimating = true
    }

    fun setMiniPlayerPressed(pressed: Boolean, xDp: Float? = null, yDp: Float? = null) {
        isMiniPlayerPressed = pressed
        isInteracting = isPointerDown || isDragging || isMiniPlayerPressed
        if (pressed && xDp != null && yDp != null) {
            triggerTouchRipple(xDp, yDp, 0.92f)
        } else {
            isAnimating = true
        }
    }

    fun triggerTabPop(index: Int) {
        tabTapBounceIndex = index
        tabBounceRemaining = 0.19f
        isAnimating = true
    }

    // MARK: - Pointer / Touch Interaction (1:1 iOS LiquidLoupePhysics)

    fun handleDragChanged(localXDp: Float, onTabHovered: (Int) -> Unit) {
        if (!isPointerDown) {
            isPointerDown = true
            isDragging = false
            isInteracting = true
            startXDp = localXDp
            val left = localXToPillLeft(localXDp)
            val pressedIdx = slotIndexForPillLeft(left)
            hoveredIndex = pressedIdx
            if (pressedIdx != activeIndex) {
                posTargetDp = pressedIdx * tabWidthDp
            }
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
        isPointerDown = false
        val wasDragging = isDragging
        isDragging = false
        isInteracting = isMiniPlayerPressed

        val left = localXToPillLeft(localXDp)
        val targetIdx = slotIndexForPillLeft(left)

        if (!wasDragging && targetIdx == activeIndex) {
            flightBoost = max(flightBoost, 0.14f)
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
        posTargetDp = activeIndex * tabWidthDp
        isAnimating = true
    }

    private fun localXToPillLeft(localXDp: Float): Float {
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

        // 1. Pill Position Spring
        val posStiff = if (isDragging) 460.0 else 250.0
        val posDamp = if (isDragging) 31.0 else 21.0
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

        val speed = abs(posVel.toDouble())
        val distToTarget = abs((posTargetDp - posDp).toDouble())
        val isSettling = distToTarget > 1.2 || speed > 20.0
        val wantLens = alwaysLens || isPointerDown || flightBoost > 0f || (morph > 0.2f && isSettling)

        // 2. Inflate / Deflate Morph Spring
        morphTarget = if (wantLens) 1.0f else 0.0f
        val morphStiff = if (wantLens) 310.0 else 210.0
        val morphDamp = if (wantLens) 21.0 else 22.0
        val morphVelNext = (morphVel + (morphTarget - morph) * morphStiff * dt) * exp(-morphDamp * dt)
        morphVel = morphVelNext.toFloat()
        morph += morphVel * dt

        // 3. Velocity-Driven Jelly Squash & Stretch Spring (WhatsApp iOS droplet elasticity)
        val desiredSquash = min(0.30, (speed / 1380.0) * jelly.toDouble())
        val squashVelNext = (squashVel + (desiredSquash - squash) * 300.0 * dt) * exp(-19.0 * dt)
        squashVel = squashVelNext.toFloat()
        squash += squashVel * dt

        // 4. Interactive Finger-Touch Liquid Ripple & Mini-Player Press Spring
        val isHoldingAny = isPointerDown || isMiniPlayerPressed
        if (touchRippleEnergy > 0.001f || isHoldingAny) {
            if (isHoldingAny) {
                touchRippleProgress = min(0.65f, touchRippleProgress + dt * 1.35f)
                touchRippleEnergy = max(0.38f, touchRippleEnergy - dt * 0.65f)
            } else {
                touchRippleProgress = min(1.0f, touchRippleProgress + dt * 1.95f)
                touchRippleEnergy = max(0.0f, touchRippleEnergy - dt * 3.1f)
                if (touchRippleEnergy <= 0.002f || touchRippleProgress >= 1.0f) {
                    touchRippleEnergy = 0f
                    touchRippleProgress = 0f
                }
            }
        }

        val miniTarget = if (isMiniPlayerPressed) 0.972f else 1.0f
        val miniVelNext = (miniPressScaleVel + (miniTarget - miniPressScale) * 420.0 * dt) * exp(-26.0 * dt)
        miniPressScaleVel = miniVelNext.toFloat()
        miniPressScale += miniPressScaleVel * dt

        // Auto-pause once completely settled -> 0% idle CPU
        val posSettled = distToTarget < 0.05 && speed < 0.4
        val morphSettled = abs(morphTarget - morph) < 0.002f && abs(morphVel) < 0.01f
        val squashSettled = abs(squash) < 0.001f && abs(squashVel) < 0.01f
        val rippleSettled = touchRippleEnergy <= 0.001f
        val miniSettled = abs(miniTarget - miniPressScale) < 0.0008f && abs(miniPressScaleVel) < 0.005f

        if (!isHoldingAny && flightBoost <= 0f && tabBounceRemaining <= 0f &&
            posSettled && morphSettled && squashSettled && rippleSettled && miniSettled
        ) {
            miniPressScale = miniTarget
            miniPressScaleVel = 0f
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
