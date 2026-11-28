package com.metrolist.android.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.imageLoader
import com.metrolist.shared.ui.siren.theme.SirenTokens
import com.metrolist.shared.ui.siren.theme.sirenLiquidGlass

// Siren v2 M2: floating capsule (docs/mockups/01_mini_player.png). Half-exposed spinning record tucked
// behind a square cover, gold title / crimson artist, play-pause on the right. Swipe-to-skip and
// tap-to-expand are handled by the MiniPlayer parent (miniPlayerGestures / MiniPlayerCard.onExpand).

private val CoverSize = 60.dp
private val DiscSize = 56.dp

@Composable
internal fun SirenMiniPlayerContent(
    title: String,
    artist: String,
    artworkUrl: String?,
    isPlaying: Boolean,
    progress: () -> Float,
    canSkipNext: Boolean,
    onSkipNext: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    // The record keeps its angle on pause instead of jumping back.
    var angle by remember { mutableFloatStateOf(0f) }
    val spin by rememberInfiniteTransition(label = "sirenMiniSpin").animateFloat(
        0f, 360f, infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart), label = "spin",
    )
    if (isPlaying) angle = spin

    // Glass tint follows the album art (same extractor as the GRADIENT mini player style).
    val context = androidx.compose.ui.platform.LocalContext.current
    val artTint by androidx.compose.runtime.produceState<Color?>(null, artworkUrl) {
        if (artworkUrl == null) return@produceState
        value =
            runCatching {
                com.metrolist.android.ui.theme.PlayerColorExtractor
                    .extractColors(context, context.imageLoader, artworkUrl, Color.Black)
                    ?.gradient
                    ?.firstOrNull()
            }.getOrNull()
    }
    val glassTint = tint ?: artTint

    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                // thinner capsule so the full-height cover + record read as protruding (card itself is clipped)
                .padding(start = DiscSize / 2, top = 4.dp, bottom = 4.dp)
                .sirenLiquidGlass(
                    RoundedCornerShape(50),
                    backdrop = com.metrolist.shared.ui.siren.theme.LocalSirenBackdrop.current,
                    tint = glassTint ?: SirenTokens.Ink,
                    tintAlpha = 0.34f,
                ),
        )
        Row(Modifier.fillMaxSize().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // record peeks out half its width to the left of the cover
            Box(Modifier.width(DiscSize / 2 + CoverSize).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                Canvas(Modifier.size(DiscSize).rotate(angle)) {
                    val r = size.minDimension / 2
                    drawCircle(Color(0xFF0D0D0D), r)
                    var g = r * 0.95f
                    while (g > r * 0.42f) {
                        drawCircle(Color.White.copy(alpha = 0.06f), g, style = Stroke(0.6f))
                        g -= 2.2f * density
                    }
                    drawCircle(SirenTokens.Crimson, r * 0.34f)
                    drawCircle(Color(0xFF5E0910), r * 0.34f, style = Stroke(1.2f * density))
                    drawCircle(Color.White.copy(alpha = 0.9f), r * 0.05f)
                    drawArc(Color.White.copy(alpha = 0.10f), -60f, 50f, false, style = Stroke(r * 0.5f), topLeft = center.copy(x = center.x - r * 0.7f, y = center.y - r * 0.7f), size = androidx.compose.ui.geometry.Size(r * 1.4f, r * 1.4f))
                }
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .offset(x = DiscSize / 2)
                            .size(CoverSize)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF26292E)),
                )
            }
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) {
                // brand typography (Nikohoshi Daily via MaterialTheme), title one step above artist
                Text(
                    title,
                    color = SirenTokens.TextPrimary,
                    style =
                        androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.1.sp,
                        ),
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(),
                )
                Text(
                    artist,
                    color = SirenTokens.TextPrimary.copy(alpha = 0.62f),
                    style =
                        androidx.compose.material3.MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            letterSpacing = 0.3.sp,
                        ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onTogglePlayPause), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(26.dp)) {
                    val u = size.minDimension / 24f
                    val p = Path()
                    if (isPlaying) {
                        p.moveTo(6 * u, 4 * u); p.lineTo(10 * u, 4 * u); p.lineTo(10 * u, 20 * u); p.lineTo(6 * u, 20 * u); p.close()
                        p.moveTo(14 * u, 4 * u); p.lineTo(18 * u, 4 * u); p.lineTo(18 * u, 20 * u); p.lineTo(14 * u, 20 * u); p.close()
                    } else {
                        p.moveTo(6 * u, 3 * u); p.lineTo(6 * u, 21 * u); p.lineTo(21 * u, 12 * u); p.close()
                    }
                    drawPath(p, Brush.verticalGradient(listOf(Color.White, Color(0xFFDADADA))))
                }
            }
        }
    }
}
