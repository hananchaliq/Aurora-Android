package com.aurora.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * Exact 1:1 vector port of iOS `AuroraTabIcons.swift` (viewBox 0 0 24 24),
 * rendered crisp at 23×23dp with smooth outline <-> filled morphing.
 */
@Composable
fun AuroraTabIcon(
    tab: AuroraTab,
    isActive: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    iconSize: Dp = 23.dp,
) {
    val activeProgress by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "tabIconMorph",
    )

    Box(modifier = modifier.size(iconSize)) {
        // Outline variant
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = 1f - activeProgress
                    val s = 1f - 0.08f * activeProgress
                    scaleX = s
                    scaleY = s
                },
        ) {
            drawAuroraTabGlyph(tab = tab, tint = tint, filled = false)
        }
        // Filled variant
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = activeProgress
                    val s = 0.92f + 0.08f * activeProgress
                    scaleX = s
                    scaleY = s
                },
        ) {
            drawAuroraTabGlyph(tab = tab, tint = tint, filled = true)
        }
    }
}

private fun DrawScope.drawAuroraTabGlyph(
    tab: AuroraTab,
    tint: Color,
    filled: Boolean,
) {
    val sx = size.width / 24f
    val sy = size.height / 24f
    val sc = min(sx, sy)

    fun px(x: Float) = x * sx
    fun py(y: Float) = y * sy

    when (tab) {
        AuroraTab.HOME -> drawHomeIcon(tint, filled, ::px, ::py, sc)
        AuroraTab.SEARCH -> drawSearchIcon(tint, filled, ::px, ::py, sc)
        AuroraTab.LIBRARY -> drawLibraryNotesIcon(tint, filled, ::px, ::py, sx, sy, sc)
        AuroraTab.PROFILE -> drawPersonIcon(tint, filled, ::px, ::py, sc)
    }
}

private fun DrawScope.drawHomeIcon(
    tint: Color,
    filled: Boolean,
    px: (Float) -> Float,
    py: (Float) -> Float,
    scale: Float,
) {
    if (filled) {
        val roof = Path().apply {
            moveTo(px(2.8f), py(10.85f))
            lineTo(px(11.22f), py(3.78f))
            cubicTo(px(11.67f), py(3.4f), px(12.33f), py(3.4f), px(12.78f), py(3.78f))
            lineTo(px(21.2f), py(10.85f))
        }
        drawPath(
            path = roof,
            color = tint,
            style = Stroke(width = 2.15f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        val body = Path().apply {
            moveTo(px(5.4f), py(11.15f))
            lineTo(px(12.0f), py(5.65f))
            lineTo(px(18.6f), py(11.15f))
            lineTo(px(18.6f), py(19.1f))
            cubicTo(px(18.6f), py(19.98f), px(17.88f), py(20.7f), px(17.0f), py(20.7f))
            lineTo(px(14.1f), py(20.7f))
            lineTo(px(14.1f), py(15.45f))
            cubicTo(px(14.1f), py(14.65f), px(13.45f), py(14.0f), px(12.65f), py(14.0f))
            lineTo(px(11.35f), py(14.0f))
            cubicTo(px(10.55f), py(14.0f), px(9.9f), py(14.65f), px(9.9f), py(15.45f))
            lineTo(px(9.9f), py(20.7f))
            lineTo(px(7.0f), py(20.7f))
            cubicTo(px(6.12f), py(20.7f), px(5.4f), py(19.98f), px(5.4f), py(19.1f))
            close()
        }
        drawPath(path = body, color = tint)
    } else {
        val roof = Path().apply {
            moveTo(px(3.2f), py(10.7f))
            lineTo(px(11.32f), py(3.88f))
            cubicTo(px(11.71f), py(3.55f), px(12.29f), py(3.55f), px(12.68f), py(3.88f))
            lineTo(px(20.8f), py(10.7f))
        }
        drawPath(
            path = roof,
            color = tint,
            style = Stroke(width = 1.9f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        val walls = Path().apply {
            moveTo(px(5.6f), py(10.4f))
            lineTo(px(5.6f), py(18.85f))
            cubicTo(px(5.6f), py(19.65f), px(6.25f), py(20.3f), px(7.05f), py(20.3f))
            lineTo(px(9.8f), py(20.3f))
            lineTo(px(9.8f), py(15.3f))
            cubicTo(px(9.8f), py(14.47f), px(10.47f), py(13.8f), px(11.3f), py(13.8f))
            lineTo(px(12.7f), py(13.8f))
            cubicTo(px(13.53f), py(13.8f), px(14.2f), py(14.47f), px(14.2f), py(15.3f))
            lineTo(px(14.2f), py(20.3f))
            lineTo(px(16.95f), py(20.3f))
            cubicTo(px(17.75f), py(20.3f), px(18.4f), py(19.65f), px(18.4f), py(18.85f))
            lineTo(px(18.4f), py(10.4f))
        }
        drawPath(
            path = walls,
            color = tint,
            style = Stroke(width = 1.85f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawSearchIcon(
    tint: Color,
    filled: Boolean,
    px: (Float) -> Float,
    py: (Float) -> Float,
    scale: Float,
) {
    val r = (if (filled) 6.5f else 6.6f) * scale
    drawCircle(
        color = tint,
        radius = r,
        center = Offset(px(10.6f), py(10.6f)),
        style = Stroke(width = (if (filled) 2.55f else 1.95f) * scale),
    )
    drawLine(
        color = tint,
        start = Offset(px(if (filled) 15.6f else 15.65f), py(if (filled) 15.6f else 15.65f)),
        end = Offset(px(if (filled) 20.4f else 20.3f), py(if (filled) 20.4f else 20.3f)),
        strokeWidth = (if (filled) 2.75f else 2.15f) * scale,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawLibraryNotesIcon(
    tint: Color,
    filled: Boolean,
    px: (Float) -> Float,
    py: (Float) -> Float,
    sx: Float,
    sy: Float,
    scale: Float,
) {
    val stems = Path().apply {
        if (filled) {
            moveTo(px(9.5f), py(17.6f))
            lineTo(px(9.5f), py(5.7f))
            lineTo(px(19.1f), py(3.7f))
            lineTo(px(19.1f), py(15.4f))
        } else {
            moveTo(px(9.5f), py(17.8f))
            lineTo(px(9.5f), py(6.2f))
            lineTo(px(19.0f), py(4.2f))
            lineTo(px(19.0f), py(15.6f))
        }
    }
    drawPath(
        path = stems,
        color = tint,
        style = Stroke(width = (if (filled) 2.05f else 1.8f) * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )

    drawLine(
        color = tint,
        start = Offset(px(9.5f), py(if (filled) 8.9f else 9.4f)),
        end = Offset(px(if (filled) 19.1f else 19.0f), py(if (filled) 6.9f else 7.4f)),
        strokeWidth = (if (filled) 2.4f else 1.8f) * scale,
        cap = StrokeCap.Round,
    )

    val rx = (if (filled) 2.8f else 2.5f) * sx
    val ry = (if (filled) 2.15f else 1.9f) * sy
    for (center in listOf(Offset(px(7.1f), py(18.1f)), Offset(px(16.6f), py(15.9f)))) {
        translate(left = center.x, top = center.y) {
            rotate(degrees = -14f, pivot = Offset.Zero) {
                if (filled) {
                    drawOval(
                        color = tint,
                        topLeft = Offset(-rx, -ry),
                        size = Size(rx * 2f, ry * 2f),
                    )
                } else {
                    drawOval(
                        color = tint,
                        topLeft = Offset(-rx, -ry),
                        size = Size(rx * 2f, ry * 2f),
                        style = Stroke(width = 1.8f * scale),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawPersonIcon(
    tint: Color,
    filled: Boolean,
    px: (Float) -> Float,
    py: (Float) -> Float,
    scale: Float,
) {
    if (filled) {
        drawCircle(
            color = tint,
            radius = 4.05f * scale,
            center = Offset(px(12.0f), py(7.6f)),
        )
        val shoulders = Path().apply {
            moveTo(px(4.2f), py(19.25f))
            cubicTo(px(4.2f), py(15.9f), px(7.55f), py(13.65f), px(12.0f), py(13.65f))
            cubicTo(px(16.45f), py(13.65f), px(19.8f), py(15.9f), px(19.8f), py(19.25f))
            cubicTo(px(19.8f), py(20.05f), px(19.15f), py(20.6f), px(18.35f), py(20.6f))
            lineTo(px(5.65f), py(20.6f))
            cubicTo(px(4.85f), py(20.6f), px(4.2f), py(20.05f), px(4.2f), py(19.25f))
            close()
        }
        drawPath(path = shoulders, color = tint)
    } else {
        drawCircle(
            color = tint,
            radius = 3.75f * scale,
            center = Offset(px(12.0f), py(7.6f)),
            style = Stroke(width = 1.85f * scale),
        )
        val shoulders = Path().apply {
            moveTo(px(4.6f), py(19.3f))
            cubicTo(px(4.6f), py(16.1f), px(7.75f), py(13.95f), px(12.0f), py(13.95f))
            cubicTo(px(16.25f), py(13.95f), px(19.4f), py(16.1f), px(19.4f), py(19.3f))
            cubicTo(px(19.4f), py(19.95f), px(18.85f), py(20.4f), px(18.15f), py(20.4f))
            lineTo(px(5.85f), py(20.4f))
            cubicTo(px(5.15f), py(20.4f), px(4.6f), py(19.95f), px(4.6f), py(19.3f))
            close()
        }
        drawPath(
            path = shoulders,
            color = tint,
            style = Stroke(width = 1.85f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
