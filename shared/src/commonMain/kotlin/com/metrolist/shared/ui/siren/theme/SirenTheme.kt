/*
 * Siren (Nikohoshi fork of Metrolist) (C) 2026
 */

package com.metrolist.shared.ui.siren.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Siren v2 design tokens (brief v2). */
object SirenTokens {
    val Ink = Color(0xFF0A0A0A)
    val Crimson = Color(0xFFC62828)
    val Gold = Color(0xFFC5A059)
    val TextPrimary = Color(0xFFF5F5F5)
    val TextSecondary = Color(0xFF9E9E9E)
}

/**
 * Matte black ground with a few soft out-of-focus light blobs and a heavy edge vignette.
 * Pure Canvas: no images, no blur pass needed (radial gradients already look defocused).
 */
@Composable
fun SirenAmbientBackdrop(modifier: Modifier = Modifier.fillMaxSize()) {
    Canvas(modifier) { drawSirenAmbient() }
}

/**
 * Content slides "under" the pinned bars: it fades out over [topFade] below [top] (the top bar's height)
 * and over [bottomFade] at the bottom edge, so pages run seamlessly into both bars.
 */
fun Modifier.sirenEdgeFade(
    top: androidx.compose.ui.unit.Dp,
    topFade: androidx.compose.ui.unit.Dp = 28.dp,
    bottomFade: androidx.compose.ui.unit.Dp = 24.dp,
): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val h = size.height
            val w = size.width
            if (h <= 0f) return@drawWithContent
            // fade happens INSIDE the bar's lower edge, so content resting just below the bar stays sharp
            val tEnd = top.toPx().coerceIn(0f, h / 3)
            val t = (tEnd - topFade.toPx()).coerceAtLeast(0f)
            val bStart = (h - bottomFade.toPx()).coerceAtLeast(tEnd)
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    t / h to Color.Transparent,
                    tEnd / h to Color.Black,
                    bStart / h to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
            // Siren v2: no lines or shadows; the shared ambient ground runs unbroken into both bars.
        }

/** Same ambient ground as a background modifier, for full-bleed shells. */
fun Modifier.sirenAmbient(): Modifier = drawBehind { drawSirenAmbient() }

private fun DrawScope.drawSirenAmbient() {
    run {
        drawRect(SirenTokens.Ink)
        fun bokeh(x: Float, y: Float, r: Float, c: Color, a: Float) =
            drawCircle(
                Brush.radialGradient(listOf(c.copy(alpha = a), Color.Transparent), Offset(size.width * x, size.height * y), size.minDimension * r),
                radius = size.minDimension * r,
                center = Offset(size.width * x, size.height * y),
            )
        bokeh(0.12f, 0.10f, 0.55f, SirenTokens.Crimson, 0.16f)
        bokeh(0.92f, 0.32f, 0.38f, SirenTokens.Gold, 0.08f)
        bokeh(0.25f, 0.82f, 0.50f, SirenTokens.Crimson, 0.13f)
        bokeh(0.88f, 0.98f, 0.38f, SirenTokens.Gold, 0.09f)
        drawRect(
            Brush.radialGradient(
                0.70f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.55f),
                center = center,
                radius = size.maxDimension * 0.75f,
            ),
        )
    }
}
