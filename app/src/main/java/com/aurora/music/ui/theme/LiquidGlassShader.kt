package com.aurora.music.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.aurora.music.model.LiquidGlassConfig

/**
 * Pass 2 AGSL Shader — Exact 1:1 port of iOS `LiquidGlassCompositor.metal` (`evaluateGlassPill`):
 * Applied STRICTLY to the blurred live backdrop layer behind the MiniPlayer & NavBar capsules
 * (NEVER to foreground icons or labels!).
 */
private const val DOCK_PILL_GLASS_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float density;
uniform float tintOpacity;
uniform float saturation;
uniform float overLight;
uniform float2 touchPtPx;
uniform float rippleProgress;
uniform float rippleEnergy;

float sdCapsule(float2 p, float halfW, float halfH) {
    float r = min(halfW, halfH);
    float innerHalfW = max(0.0, halfW - r);
    float qx = max(abs(p.x) - innerHalfW, 0.0);
    float qy = max(abs(p.y) - max(0.0, halfH - r), 0.0);
    float outside = length(float2(qx, qy));
    float inside = min(max(abs(p.x) - (halfW - r), abs(p.y) - (halfH - r)), 0.0);
    return outside + inside - r;
}

float3 applySaturation(float3 rgb, float sat) {
    float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    return mix(float3(luma), rgb, sat);
}

float sampleRimCurve(float diag, float a0, float a1, float a2, float a3, float a4) {
    if (diag < 0.26) {
        return mix(a0, a1, diag / 0.26);
    } else if (diag < 0.50) {
        return mix(a1, a2, (diag - 0.26) / 0.24);
    } else if (diag < 0.74) {
        return mix(a2, a3, (diag - 0.50) / 0.24);
    } else {
        return mix(a3, a4, (diag - 0.74) / 0.26);
    }
}

half4 main(float2 fragCoord) {
    float d = max(density, 1.0);
    float2 halfSize = resolution * 0.5;
    float2 p = fragCoord - halfSize;
    float halfW = halfSize.x;
    float halfH = halfSize.y;
    float radius = min(halfW, halfH);
    float sd = sdCapsule(p, halfW, halfH);

    if (sd > 1.2 * d) {
        return half4(0.0);
    }

    float mask = clamp((0.8 * d - sd) / (1.4 * d), 0.0, 1.0);
    float distInPt = max(0.0, -sd) / d;

    // Curved 10pt outer glass edge refraction
    float edgeT = clamp(1.0 - distInPt / 10.0, 0.0, 1.0);
    float edgeCurve = pow(max(edgeT, 0.0001), 1.8) * min(1.0, distInPt / 1.2);
    if (edgeT <= 0.0001) {
        edgeCurve = 0.0;
    }

    float innerHalfW = max(0.0, halfW - radius);
    float qx = max(abs(p.x) - innerHalfW, 0.0);
    float spine = max(length(float2(qx, p.y)), 0.0001);
    float signX = (p.x > 0.0) ? 1.0 : ((p.x < 0.0) ? -1.0 : 0.0);
    float2 outDir = float2(signX * qx / spine, p.y / spine);

    float refractPx = 5.5 * edgeCurve * d;
    float2 minC = float2(0.5);
    float2 maxC = max(resolution - float2(0.5), float2(1.0));
    float2 sampleCenter = clamp(fragCoord - outDir * refractPx, minC, maxC);
    float3 blurred = float3(content.eval(sampleCenter).rgb);
    float3 vivid = clamp(applySaturation(blurred, saturation), 0.0, 1.0);

    // Subtle curved outer-bezel RGB tint dispersion
    if (edgeCurve > 0.005) {
        float2 cR = clamp(fragCoord - outDir * (refractPx * 1.25), minC, maxC);
        float2 cB = clamp(fragCoord - outDir * (refractPx * 0.72), minC, maxC);
        float edgeR = float(content.eval(cR).r);
        float edgeB = float(content.eval(cB).b);
        float mixAmt = edgeCurve * 0.45;
        vivid.r = mix(vivid.r, clamp(edgeR * 1.15, 0.0, 1.0), mixAmt);
        vivid.b = mix(vivid.b, clamp(edgeB * 1.18, 0.0, 1.0), mixAmt);
    }

    // Calm dark translucent capsule tint (WhatsApp iOS Liquid Glass resting calibration)
    float3 tintColor = (overLight > 0.5)
        ? float3(246.0 / 255.0, 248.0 / 255.0, 252.0 / 255.0)
        : float3(20.0 / 255.0, 21.0 / 255.0, 27.0 / 255.0);
    float3 glass = mix(vivid, tintColor, clamp(tintOpacity, 0.0, 1.0));

    float nx = clamp((p.x + halfW) / max(2.0 * halfW, 1.0), 0.0, 1.0);
    float ny = clamp((p.y + halfH) / max(2.0 * halfH, 1.0), 0.0, 1.0);

    if (overLight > 0.5) {
        float topHL = clamp((0.40 - ny) / 0.40, 0.0, 1.0) * 0.20;
        float botB = clamp((ny - 0.85) / 0.15, 0.0, 1.0) * 0.10;
        glass = clamp(glass + (topHL + botB), 0.0, 1.0);
    } else {
        float topHL = clamp((0.35 - ny) / 0.35, 0.0, 1.0) * 0.08;
        float lowSh = clamp((ny - 0.35) / 0.43, 0.0, 1.0) * clamp((1.0 - ny) / 0.22, 0.0, 1.0) * 0.08;
        float botB = clamp((ny - 0.78) / 0.22, 0.0, 1.0) * 0.04;
        float insetDark = exp(-distInPt / 6.0) * 0.18;
        glass = (glass + (topHL + botB)) * (1.0 - lowSh) * (1.0 - insetDark);
    }

    // Crisp 1pt 152deg diagonal Apple specular rim
    float rimMask = clamp((1.4 - distInPt) / 0.8, 0.0, 1.0) * mask;
    if (rimMask > 0.001) {
        float diag = clamp(nx * 0.47 + ny * 0.88, 0.0, 1.0);
        float rimA = (overLight > 0.5)
            ? sampleRimCurve(diag, 0.96, 0.40, 0.18, 0.25, 0.92)
            : sampleRimCurve(diag, 0.56, 0.28, 0.22, 0.28, 0.52);
        glass = mix(glass, float3(1.0), rimA * rimMask);
    }

    // Interactive finger-touch caustic ripple (0 cost at rest!)
    float rEnergy = clamp(rippleEnergy, 0.0, 1.0);
    if (rEnergy > 0.002) {
        float prog = clamp(rippleProgress, 0.0, 1.0);
        float distPt = length(fragCoord - touchPtPx) / d;
        float ringRadius = 12.0 + prog * 112.0;
        float ringWidth = 22.0 + prog * 14.0;
        float ringDist = abs(distPt - ringRadius);
        float ringWave = exp(-(ringDist * ringDist) / max(ringWidth * ringWidth * 0.45, 1.0));
        float contactGlow = exp(-(distPt * distPt) / 1450.0) * (1.0 - prog * 0.55);
        float caustic = (ringWave * 0.34 + contactGlow * 0.24) * rEnergy * (1.0 - prog * 0.65);
        float3 prismTint = mix(float3(1.0), float3(0.45, 0.88, 1.0), clamp(ringWave * 0.65, 0.0, 1.0));
        glass = clamp(glass + prismTint * caustic, 0.0, 1.0);
    }

    glass = clamp(glass, 0.0, 1.0);
    return half4(half3(glass * mask), half(mask));
}
"""

/**
 * Pass 3 AGSL Shader — Exact 1:1 port of iOS `LiquidGlassCompositor.metal` (`liquidLoupePresentFragment`):
 * Renders the overflowing 114x80dp crystal-clear Snell's Law Liquid Loupe with ZERO distortion in the center dome,
 * curved bezel RGB chromatic dispersion, saturate(150%) brightness(1.06) contrast(1.05), top white glint,
 * bottom cyan bounce, 145deg specular rim, and grounded ambient drop shadow!
 */
private const val LIQUID_LOUPE_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float2 validMin;
uniform float2 validMax;
uniform float density;
uniform float scaleX;
uniform float scaleY;
uniform float refraction;
uniform float chromatic;
uniform float bezelPercent;
uniform float morph;
uniform float overLight;

float3 applySaturation(float3 rgb, float sat) {
    float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    return mix(float3(luma), rgb, sat);
}

float sampleRimCurve(float diag, float a0, float a1, float a2, float a3, float a4) {
    if (diag < 0.26) {
        return mix(a0, a1, diag / 0.26);
    } else if (diag < 0.50) {
        return mix(a1, a2, (diag - 0.26) / 0.24);
    } else if (diag < 0.74) {
        return mix(a2, a3, (diag - 0.50) / 0.24);
    } else {
        return mix(a3, a4, (diag - 0.74) / 0.26);
    }
}

float3 sampleDispersed(float2 fragCoord, float2 dirPx, float dispPt, float wallCurve, float d, float2 minC, float2 maxC) {
    float2 c0 = clamp(fragCoord + dirPx * (dispPt * d), minC, maxC);
    if (wallCurve <= 0.02 || dispPt <= 0.25) {
        return float3(content.eval(c0).rgb);
    }
    float spread = clamp(wallCurve * 0.9, 0.20, 1.0) * d;
    float2 c1 = clamp(fragCoord + dirPx * (dispPt * d - spread), minC, maxC);
    float2 c2 = clamp(fragCoord + dirPx * (dispPt * d + spread), minC, maxC);
    return float3(content.eval(c0).rgb) * 0.50
         + float3(content.eval(c1).rgb) * 0.25
         + float3(content.eval(c2).rgb) * 0.25;
}

half4 main(float2 fragCoord) {
    float m = clamp(morph, 0.0, 1.0);
    if (m <= 0.002) {
        return half4(0.0);
    }

    float d = max(density, 1.0);
    float sx = max(scaleX, 0.05);
    float sy = max(scaleY, 0.05);
    float2 relPt = (fragCoord - resolution * 0.5) / d;

    // Canonical 114x80dp capsule space (exact iOS liquid-nav geometry)
    float2 p = float2(relPt.x / sx, relPt.y / sy);
    float halfW = 57.0;
    float halfH = 40.0;
    float radius = 40.0;
    float innerHalfW = 17.0;

    float qx = max(abs(p.x) - innerHalfW, 0.0);
    float distSpine = length(float2(qx, p.y));
    float signedDist = distSpine - radius;

    // Grounded drop shadow outside the overflowing capsule (zero rectangular cutoff)
    float pyFar = (relPt.y - 11.0) / sy;
    float sdFar = length(float2(qx, pyFar)) - radius;
    float pyNear = (relPt.y - 2.0) / sy;
    float sdNear = length(float2(qx, pyNear)) - radius;
    float shScale = (overLight > 0.5) ? 0.36 : 1.0;
    float shA = clamp(
        (exp(-max(sdFar, 0.0) / 14.0) * 0.36 + exp(-max(sdNear, 0.0) / 4.5) * 0.20) * m * shScale,
        0.0,
        0.54
    );

    if (signedDist > 0.75) {
        return half4(0.0, 0.0, 0.0, half(shA));
    }

    // Strong curved-edge Snell's Law bending + crystal-clear optical convex magnification inside the droplet
    float distEdge = max(0.0, -signedDist);
    float bezelPt = max(7.0, radius * (bezelPercent / 100.0));
    float wallCurve = 0.0;
    float2 outVec = float2(0.0);
    float2 dxdy = float2(0.0);

    if (distEdge < bezelPt) {
        float t = clamp(1.0 - distEdge / bezelPt, 0.0, 1.0);
        wallCurve = (t > 0.0001) ? (pow(t, 1.45) * min(1.0, distEdge / 1.15)) : 0.0;
        float safeSpine = max(distSpine, 0.0001);
        float signX = (p.x > 0.0) ? 1.0 : ((p.x < 0.0) ? -1.0 : 0.0);
        outVec = float2((signX * qx) / safeSpine, p.y / safeSpine);
        dxdy = -outVec * wallCurve;
    }

    // Crystal-clear convex droplet interior magnification (subtle 5.5% pull toward lens center)
    float domeFactor = clamp(distEdge / max(bezelPt * 0.75, 1.0), 0.0, 1.0);
    float2 magCoord = fragCoord - relPt * (0.055 * m * domeFactor * d);

    // Vivid RGB prismatic Snell's Law chromatic dispersion along curved glass walls
    float dispR = (refraction + chromatic * 1.40) * 0.56;
    float dispG = refraction * 0.56;
    float dispB = max(0.0, refraction - chromatic * 1.40) * 0.56;

    float2 minC = max(validMin, float2(0.5));
    float2 maxC = max(min(validMax, resolution - float2(0.5)), minC + float2(1.0));
    float2 dir = float2(dxdy.x * sx, dxdy.y * sy);
    float rCh = sampleDispersed(magCoord, dir, dispR, wallCurve, d, minC, maxC).r;
    float gCh = sampleDispersed(magCoord, dir, dispG, wallCurve, d, minC, maxC).g;
    float bCh = sampleDispersed(magCoord, dir, dispB, wallCurve, d, minC, maxC).b;
    float3 rgb = float3(rCh, gCh, bCh);

    // Bright crystal-clear WhatsApp iOS Liquid Droplet optical grade (never milky/blurry inside!)
    rgb = applySaturation(rgb, 1.54);
    rgb *= 1.09;
    rgb = (rgb - 0.5) * 1.06 + 0.5;
    rgb = clamp(rgb, 0.0, 1.0);

    // Vivid directional RGB prismatic rainbow dispersion ring strictly on the curved bezel edge
    if (wallCurve > 0.04 && chromatic > 0.25) {
        float prismAmt = clamp(chromatic / 10.0, 0.0, 2.0) * wallCurve * 0.42 * m;
        float dirBias = clamp((outVec.x * 0.78 + outVec.y * 0.45) * 0.5 + 0.5, 0.0, 1.0);
        float3 coolCyan = float3(0.26, 0.86, 1.00);
        float3 warmPrism = float3(1.00, 0.46, 0.34);
        float3 midMint = float3(0.45, 0.98, 0.78);
        float3 rainbow = (dirBias < 0.5)
            ? mix(coolCyan, midMint, dirBias * 2.0)
            : mix(midMint, warmPrism, (dirBias - 0.5) * 2.0);
        rgb = clamp(rgb + rainbow * prismAmt, 0.0, 1.0);
    }

    // Top white & bottom cyan optical droplet glints
    float nx = clamp((p.x + halfW) / (2.0 * halfW), 0.0, 1.0);
    float ny = clamp((p.y + halfH) / (2.0 * halfH), 0.0, 1.0);

    float topD = length(float2((nx - 0.5) / 0.46, (ny - 0.04) / 0.23));
    float topBase = clamp(1.0 - topD / 0.62, 0.0, 1.0);
    float topGlow = (topBase > 0.0001 ? pow(topBase, 1.45) : 0.0) * ((overLight > 0.5) ? 0.26 : 0.22);
    rgb = mix(rgb, float3(1.0), topGlow);

    float botD = length(float2((nx - 0.5) / 0.425, (ny - 0.96) / 0.21));
    float botBase = clamp(1.0 - botD / 0.55, 0.0, 1.0);
    float botGlow = (botBase > 0.0001 ? pow(botBase, 1.5) : 0.0) * 0.13;
    float3 cyanBounce = float3(196.0 / 255.0, 238.0 / 255.0, 1.0);
    rgb = mix(rgb, cyanBounce, botGlow);

    // Subtle inset edge shadow
    float insetDark = exp(-distEdge / 3.2) * ((overLight > 0.5) ? 0.06 : 0.14);
    rgb *= (1.0 - insetDark);

    // Crisp 1pt 145deg specular rim
    float edgeMask = clamp((0.75 - signedDist) / 1.4, 0.0, 1.0);
    float rimMask = clamp((1.35 - distEdge) / 0.8, 0.0, 1.0) * edgeMask;
    if (rimMask > 0.001) {
        float diag = clamp(nx * 0.57 + ny * 0.82, 0.0, 1.0);
        float rimA = (overLight > 0.5)
            ? sampleRimCurve(diag, 0.94, 0.52, 0.34, 0.52, 0.92)
            : sampleRimCurve(diag, 0.76, 0.40, 0.30, 0.42, 0.72);
        rgb = mix(rgb, float3(1.0), rimA * rimMask);
    }

    float blend = clamp(edgeMask * m, 0.0, 1.0);
    float outA = clamp(blend + shA * (1.0 - blend), 0.0, 1.0);
    return half4(half3(clamp(rgb, 0.0, 1.0) * blend), half(outA));
}
"""

@Composable
fun rememberDockPillShader(): RuntimeShader? = remember {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching { RuntimeShader(DOCK_PILL_GLASS_AGSL) }.getOrNull()
    } else {
        null
    }
}

@Composable
fun rememberLiquidLoupeShader(): RuntimeShader? = remember {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching { RuntimeShader(LIQUID_LOUPE_AGSL) }.getOrNull()
    } else {
        null
    }
}

/**
 * Applies GPU Gaussian blur + Pass 2 curved-edge glass refraction AGSL shader STRICTLY to the
 * backdrop layer behind a floating glass pill (Mini-Player or Navbar).
 */
fun Modifier.auroraDockPillBackdropEffect(
    shader: RuntimeShader?,
    config: LiquidGlassConfig,
    widthPx: Float,
    heightPx: Float,
    density: Float,
    touchPtXPx: Float,
    touchPtYPx: Float,
    rippleProgress: Float,
    rippleEnergy: Float,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || widthPx <= 1f || heightPx <= 1f || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return this
    }
    val blurRadiusPx = (config.barBlur * density * 1.15f).coerceIn(0f, 96f)
    return this.graphicsLayer {
        runCatching {
            val blurEffect = if (blurRadiusPx >= 0.5f) {
                RenderEffect.createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP)
            } else {
                null
            }
            val finalEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
                shader.setFloatUniform("resolution", widthPx, heightPx)
                shader.setFloatUniform("density", density)
                shader.setFloatUniform("tintOpacity", (config.tintOpacity / 100f).coerceIn(0.05f, 0.90f))
                shader.setFloatUniform("saturation", (config.saturation / 100f).coerceIn(1.0f, 2.6f))
                shader.setFloatUniform("overLight", if (config.overLight) 1f else 0f)
                shader.setFloatUniform("touchPtPx", touchPtXPx, touchPtYPx)
                shader.setFloatUniform("rippleProgress", rippleProgress.coerceIn(0f, 1f))
                shader.setFloatUniform("rippleEnergy", rippleEnergy.coerceIn(0f, 1f))
                val glassEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
                if (blurEffect != null) {
                    RenderEffect.createChainEffect(glassEffect, blurEffect)
                } else {
                    glassEffect
                }
            } else {
                blurEffect
            }
            renderEffect = finalEffect?.asComposeRenderEffect()
        }
    }
}

/**
 * Applies Pass 3 Snell's Law overflowing 114x80dp Liquid Loupe AGSL shader to the composited dock strip.
 */
fun Modifier.auroraLiquidLoupeEffect(
    shader: RuntimeShader?,
    config: LiquidGlassConfig,
    widthPx: Float,
    heightPx: Float,
    validMinXPx: Float,
    validMinYPx: Float,
    validMaxXPx: Float,
    validMaxYPx: Float,
    density: Float,
    scaleX: Float,
    scaleY: Float,
    morph: Float,
): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || shader == null || widthPx <= 1f || heightPx <= 1f) {
        return this
    }
    return this.graphicsLayer {
        clip = false
        runCatching {
            shader.setFloatUniform("resolution", widthPx, heightPx)
            shader.setFloatUniform("validMin", validMinXPx, validMinYPx)
            shader.setFloatUniform("validMax", validMaxXPx, validMaxYPx)
            shader.setFloatUniform("density", density)
            shader.setFloatUniform("scaleX", scaleX)
            shader.setFloatUniform("scaleY", scaleY)
            shader.setFloatUniform("refraction", config.refraction)
            shader.setFloatUniform("chromatic", config.chromatic)
            shader.setFloatUniform("bezelPercent", config.bezelWidth.coerceIn(8f, 75f))
            shader.setFloatUniform("morph", morph.coerceIn(0f, 1f))
            shader.setFloatUniform("overLight", if (config.overLight) 1f else 0f)
            renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    }
}
