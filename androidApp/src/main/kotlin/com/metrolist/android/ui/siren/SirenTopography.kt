/*
 * Siren (Nikohoshi fork of Metrolist) (C) 2026
 */

package com.metrolist.android.ui.siren

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ShaderBrush
import com.metrolist.shared.ui.siren.theme.sirenAmbient

/*
 * Nikohoshi-style moving topography for the app ground: noise height field cut into contour bands,
 * alternating ink / charcoal with a few crimson bands, drifting slowly. Dark so content stays readable.
 */
private const val TOPO_AGSL = """
uniform float2 res;
uniform float t;

// Smooth, grid-free height field: domain-warped sine waves (no hashing, so no blocks or seams).
float field(float2 p, float t) {
    float2 q = float2(p.x + 0.9 * sin(p.y * 0.8 + t * 0.11), p.y + 0.9 * sin(p.x * 0.7 - t * 0.09));
    float2 w = float2(q.x + 0.6 * sin(q.y * 1.3 - t * 0.07), q.y + 0.6 * sin(q.x * 1.1 + t * 0.05));
    return sin(w.x * 0.9) + sin(w.y * 1.05) + 0.6 * sin((w.x + w.y) * 0.7 + t * 0.04);
}

half4 main(float2 fc) {
    float2 uv = fc / res.y * 4.2;
    float h = field(uv, t);
    float bands = h * 2.6 + 8.0;
    float k = fract(bands);
    float idx = floor(bands);
    float alt = mod(idx, 2.0);
    float isRed = step(0.80, fract(sin(idx * 12.9898) * 43758.5453));
    float3 ink = float3(0.035, 0.035, 0.038);
    float3 coal = float3(0.068, 0.069, 0.075);   // subtle: barely lifted from ink
    float3 red = float3(0.20, 0.03, 0.04);       // deep, muted crimson
    float3 band = alt > 0.5 ? mix(coal, red, isRed) : ink;
    float edge = smoothstep(0.0, 0.05, k) * smoothstep(1.0, 0.95, k);   // soft, anti-aliased band edges
    float3 col = mix(ink, band, edge);
    float2 q = fc / res - 0.5;
    col *= 1.0 - dot(q, q) * 1.6;                                           // vignette
    return half4(half3(col), 1.0);
}
"""

/** App ground: animated topography on Android 13+, the static ambient bokeh elsewhere. */
@Composable
fun Modifier.sirenTopography(): Modifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) topographyTiramisu() else sirenAmbient()

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.topographyTiramisu(): Modifier {
    val shader = remember { RuntimeShader(TOPO_AGSL) }
    val brush = remember(shader) { ShaderBrush(shader) }
    var time by remember { mutableFloatStateOf(0f) }
    val animated = com.metrolist.shared.settings.Settings.shared.sirenAnimatedBackground
    // only tick frames while animation is on; off = the pattern is drawn once and stays still (no battery cost)
    LaunchedEffect(animated) {
        if (!animated) return@LaunchedEffect
        val start = withFrameNanos { it } - (time * 1_000_000_000f).toLong()
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                // ponytail: ~30 fps is plenty for a slow drift and halves the GPU cost of a full-screen shader
                if (now - last > 33_000_000L) {
                    time = (now - start) / 1_000_000_000f
                    last = now
                }
            }
        }
    }
    return drawBehind {
        shader.setFloatUniform("res", size.width, size.height)
        shader.setFloatUniform("t", time)
        drawRect(brush)
    }
}
