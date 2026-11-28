/*
 * Siren (Nikohoshi fork of Metrolist) (C) 2026
 */

package com.metrolist.shared.ui.siren.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.ui.utils.supportsNativeBlur

/**
 * The content that glass surfaces diffuse. Mark the scrolling/media layer with [sirenBackdropSource];
 * glass placed as a SIBLING above it (never inside it) samples and blurs that layer.
 */
@Stable
class SirenBackdrop internal constructor(
    internal val layer: GraphicsLayer,
) {
    internal var origin by mutableStateOf(Offset.Zero)
}

/** App-shell backdrop (main content layer). Only floating glass OUTSIDE that layer may read it. */
val LocalSirenBackdrop = androidx.compose.runtime.staticCompositionLocalOf<SirenBackdrop?> { null }

@Composable
fun rememberSirenBackdrop(): SirenBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { SirenBackdrop(layer) }
}

fun Modifier.sirenBackdropSource(backdrop: SirenBackdrop): Modifier =
    onGloballyPositioned { backdrop.origin = it.positionInRoot() }
        .drawWithContent {
            backdrop.layer.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop.layer)
        }

/**
 * Siren liquid glass: real backdrop blur (API 31+), low-alpha tint, inner sheen and a 1 dp
 * specular rim (white/gold top-left fading out bottom-right). Without a [backdrop] or on
 * older APIs it falls back to a layered translucent scrim.
 *
 * @param tint dynamic colour (album-art palette); mixed over Ink at [tintAlpha] (0.25..0.42).
 */
@Composable
fun Modifier.sirenLiquidGlass(
    shape: Shape,
    backdrop: SirenBackdrop? = null,
    tint: Color = SirenTokens.Ink,
    tintAlpha: Float = 0.32f,
    blurRadius: Dp = 28.dp,
    rimWidth: Dp = 1.dp,
): Modifier {
    val blurLayer = rememberGraphicsLayer()
    var selfOrigin by remember { mutableStateOf(Offset.Zero) }
    val realBlur = backdrop != null && supportsNativeBlur()
    val alpha = tintAlpha.coerceIn(0.25f, 0.42f)
    return this
        .onGloballyPositioned { selfOrigin = it.positionInRoot() }
        .clip(shape)
        .drawWithContent {
            if (realBlur) {
                val r = blurRadius.toPx()
                blurLayer.renderEffect = BlurEffect(r, r, TileMode.Clamp)
                blurLayer.record {
                    val d = backdrop!!.origin - selfOrigin
                    translate(d.x, d.y) { drawLayer(backdrop.layer) }
                }
                drawLayer(blurLayer)
                drawRect(SirenTokens.Ink.copy(alpha = alpha))
                drawRect(tint.copy(alpha = alpha * 0.6f))
            } else {
                // ponytail: no live backdrop here; denser stacked scrim reads as frosted glass.
                drawRect(SirenTokens.Ink.copy(alpha = 0.78f))
                drawRect(tint.copy(alpha = alpha))
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.05f), Color.Transparent)))
            }
            // inner sheen on the upper half
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.10f),
                    0.45f to Color.Transparent,
                ),
            )
            drawContent()
            drawOutline(
                outline = shape.createOutline(size, layoutDirection, this),
                brush =
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.60f),
                        0.30f to SirenTokens.Gold.copy(alpha = 0.30f),
                        1f to Color.White.copy(alpha = 0.05f),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                style = Stroke(rimWidth.toPx() * 2f), // half is clipped away, leaving rimWidth inside
            )
        }
}
