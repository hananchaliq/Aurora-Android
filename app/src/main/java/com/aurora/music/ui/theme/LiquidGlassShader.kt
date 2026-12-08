package com.aurora.music.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.aurora.music.model.LiquidGlassConfig

private const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float refraction;
uniform float chromatic;
uniform float bezelRatio;
uniform float2 touchPos;
uniform float touchStrength;

float roundedBoxSdf(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = resolution * 0.5;
    float2 p = fragCoord - halfSize;
    float radius = min(halfSize.x, halfSize.y);
    float sdf = roundedBoxSdf(p, halfSize, radius);
    if (sdf > 0.0) {
        return content.eval(fragCoord);
    }

    float edgeDist = -sdf;
    float bezelPx = max(6.0, resolution.y * bezelRatio);
    float2 offset = float2(0.0);
    float rimSpec = 0.0;

    if (edgeDist < bezelPx) {
        float t = clamp(edgeDist / bezelPx, 0.0, 1.0);
        float h = pow(1.0 - pow(1.0 - t, 4.0), 0.25);
        float bend = pow(1.0 - t, 2.2) * (refraction * 0.85) * (0.6 + h);
        float2 normal = normalize(p / max(halfSize, float2(1.0)));
        offset = -normal * bend;
        rimSpec = pow(1.0 - t, 2.5) * 0.34;
    }

    float2 dTouch = fragCoord - touchPos;
    float distTouch = length(dTouch);
    float rippleWave = sin(distTouch * 0.11 - 2.2) * exp(-distTouch * 0.012) * touchStrength * 6.0;
    float2 rippleDir = distTouch > 0.001 ? (dTouch / distTouch) : float2(0.0);
    offset += rippleDir * rippleWave;

    float2 sampleCoord = clamp(fragCoord + offset, float2(0.0), resolution - float2(1.0));
    float2 caShift = float2(chromatic * 0.35, 0.0);

    half r = content.eval(clamp(sampleCoord + caShift, float2(0.0), resolution - float2(1.0))).r;
    half g = content.eval(sampleCoord).g;
    half b = content.eval(clamp(sampleCoord - caShift, float2(0.0), resolution - float2(1.0))).b;
    half a = content.eval(sampleCoord).a;

    float causticGlow = exp(-distTouch * 0.014) * touchStrength * 0.16;
    half3 rgb = half3(r, g, b) + half3(rimSpec + causticGlow);
    return half4(clamp(rgb, half3(0.0), half3(1.0)), a);
}
"""

fun Modifier.auroraLiquidGlassEffect(
    config: LiquidGlassConfig,
    widthPx: Float,
    heightPx: Float,
    touchX: Float = 0f,
    touchY: Float = 0f,
    touchStrength: Float = 0f,
): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || widthPx <= 1f || heightPx <= 1f) {
        return this
    }
    return this.graphicsLayer {
        runCatching {
            val shader = RuntimeShader(LIQUID_GLASS_AGSL).apply {
                setFloatUniform("resolution", widthPx, heightPx)
                setFloatUniform("refraction", config.refraction)
                setFloatUniform("chromatic", config.chromatic)
                setFloatUniform("bezelRatio", (config.bezelWidth / 100f).coerceIn(0.08f, 0.45f))
                setFloatUniform("touchPos", touchX, touchY)
                setFloatUniform("touchStrength", touchStrength.coerceIn(0f, 1f))
            }
            renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    }
}
