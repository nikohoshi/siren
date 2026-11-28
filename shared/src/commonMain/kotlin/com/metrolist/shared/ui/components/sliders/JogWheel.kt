/**
 * Siren (Nikohoshi fork of Metrolist) (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.components.sliders

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.settings.SliderStyle
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

// Siren brand colours (Nikohoshi brand book).
private val Paper = Color(0xFFF3F2EE)
private val Signal = Color(0xFFC1121F)
private val SignalLight = Color(0xFFFF5A60)
private val Ink = Color(0xFF0A0A0A)
private val Steel = Color(0xFF4A4E55)
private val Track = Color(0xFF26292E)
private val Band = Color(0xFF1F2226)

/** Geometry is drawn in a 296-unit-wide space and scaled to the real width. */
private class JogSpec(
    val heightUnits: Float,
    val cx: Float,
    val cy: Float,
    val degPerSecond: Float,
    val angular: Boolean,
    // Centre of the play diamond and the distance of prev/next from it, when the wheel holds the controls.
    val playY: Float,
    val skipDx: Float,
)

val SliderStyle.isJogWheel: Boolean
    get() =
        this == SliderStyle.JOG_NEEDLE ||
            this == SliderStyle.JOG_BEZEL ||
            this == SliderStyle.JOG_WAVEFORM ||
            this == SliderStyle.JOG_VINYL ||
            this == SliderStyle.JOG_THUMB

private fun SliderStyle.jogSpec(): JogSpec =
    when (this) {
        SliderStyle.JOG_BEZEL -> JogSpec(172f, 148f, 166f, 1.5f, true, 120f, 84f)
        SliderStyle.JOG_WAVEFORM -> JogSpec(164f, 148f, 158f, 3f, true, 118f, 80f)
        SliderStyle.JOG_VINYL -> JogSpec(296f, 148f, 148f, 12f, true, 148f, 92f)
        SliderStyle.JOG_THUMB -> JogSpec(100f, 148f, 52f, 9f, false, 134f, 86f)
        else -> JogSpec(160f, 148f, 152f, 2.25f, true, 114f, 86f)
    }

/**
 * A jog wheel: the ring turns with the song, a finger turns it to scrub and a flick keeps it spinning.
 * [positionMs] is read during drawing, so the wheel follows playback without recomposing.
 * [onScrub] receives the target position while the finger or the fling moves the wheel.
 */
@Composable
fun JogWheel(
    style: SliderStyle,
    positionMs: () -> Long,
    durationMs: Long,
    enabled: Boolean,
    onScrub: (Long) -> Unit,
    onScrubFinished: () -> Unit,
    modifier: Modifier = Modifier,
    seed: String? = null,
    isPlaying: Boolean = false,
    onTogglePlay: (() -> Unit)? = null,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
) {
    val spec = remember(style) { style.jogSpec() }
    val scope = rememberCoroutineScope()
    val fling = remember { Animatable(0f) }
    val textMeasurer = rememberTextMeasurer()
    val latestPosition by rememberUpdatedState(positionMs)
    val latestDuration by rememberUpdatedState(durationMs)
    val latestOnScrub by rememberUpdatedState(onScrub)
    val latestOnFinished by rememberUpdatedState(onScrubFinished)
    val seedHash = remember(seed) { (seed ?: "").hashCode() }
    val hasControls = onTogglePlay != null
    // The thumb roller is flat, so its controls sit under it and need extra height.
    val heightUnits = if (!spec.angular && hasControls) 172f else spec.heightUnits

    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(296f / heightUnits)) {
    val unitDp = maxWidth / 296f
    Canvas(
        modifier =
            Modifier
                .fillMaxSize()
                .pointerInput(spec, enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        scope.launch { fling.stop() }
                        val unit = size.width / 296f
                        fun angleOf(p: Offset): Float =
                            (atan2(spec.cy * unit - p.y, p.x - spec.cx * unit) * 180f / PI.toFloat())
                        var current = latestPosition().toFloat()
                        var lastAngle = angleOf(down.position)
                        var lastX = down.position.x
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, Offset(current, 0f))
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            // Turning clockwise (or dragging left on the roller) moves forward.
                            val deltaDegrees =
                                if (spec.angular) {
                                    var d = angleOf(change.position) - lastAngle
                                    if (d > 180f) d -= 360f
                                    if (d < -180f) d += 360f
                                    lastAngle = angleOf(change.position)
                                    -d
                                } else {
                                    val d = -(change.position.x - lastX) / unit * 0.9f
                                    lastX = change.position.x
                                    d
                                }
                            current = (current + deltaDegrees / spec.degPerSecond * 1000f)
                                .coerceIn(0f, latestDuration.toFloat())
                            tracker.addPosition(change.uptimeMillis, Offset(current, 0f))
                            latestOnScrub(current.toLong())
                            change.consume()
                        }
                        val velocity = tracker.calculateVelocity().x
                        scope.launch {
                            fling.snapTo(current)
                            if (abs(velocity) > 800f) {
                                fling.animateDecay(velocity, exponentialDecay(frictionMultiplier = 2f)) {
                                    val clamped = value.coerceIn(0f, latestDuration.toFloat())
                                    latestOnScrub(clamped.toLong())
                                    if (clamped <= 0f || clamped >= latestDuration) scope.launch { fling.stop() }
                                }
                            }
                            latestOnFinished()
                        }
                    }
                },
    ) {
        val unit = size.width / 296f
        val seconds = latestPosition() / 1000f
        when (style) {
            SliderStyle.JOG_BEZEL -> drawBezel(spec, unit, seconds, textMeasurer)
            SliderStyle.JOG_WAVEFORM -> drawWaveform(spec, unit, seconds, seedHash, latestDuration / 1000f)
            SliderStyle.JOG_VINYL -> drawVinyl(spec, unit, seconds)
            SliderStyle.JOG_THUMB -> drawThumb(spec, unit, seconds)
            else -> drawNeedles(spec, unit, seconds)
        }
    }
    if (onTogglePlay != null) {
        WheelButton(unitDp * spec.cx, unitDp * spec.playY, 72.dp, onTogglePlay) {
            // Paper diamond with an Ink play/pause glyph.
            rotate(45f) {
                val side = size.width / 1.414f
                drawRect(Paper, topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f), size = Size(side, side))
            }
            drawPlayGlyph(isPlaying, Ink, size.width * 0.3f)
        }
        WheelButton(unitDp * (spec.cx - spec.skipDx), unitDp * spec.playY, 44.dp, onPrevious) { drawSkipGlyph(false, Paper, size.width * 0.5f) }
        WheelButton(unitDp * (spec.cx + spec.skipDx), unitDp * spec.playY, 44.dp, onNext) { drawSkipGlyph(true, Paper, size.width * 0.5f) }
    }
    }
}

@Composable
private fun WheelButton(
    centerX: Dp,
    centerY: Dp,
    size: Dp,
    onClick: () -> Unit,
    draw: DrawScope.() -> Unit,
) {
    Canvas(
        Modifier
            .offset(x = centerX - size / 2, y = centerY - size / 2)
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        onDraw = draw,
    )
}

private fun DrawScope.drawPlayGlyph(
    isPlaying: Boolean,
    color: Color,
    extent: Float,
) {
    val c = center
    if (isPlaying) {
        val barW = extent * 0.3f
        drawRect(color, Offset(c.x - extent * 0.4f, c.y - extent / 2f), Size(barW, extent))
        drawRect(color, Offset(c.x + extent * 0.1f, c.y - extent / 2f), Size(barW, extent))
    } else {
        val path =
            Path().apply {
                moveTo(c.x - extent * 0.35f, c.y - extent / 2f)
                lineTo(c.x + extent * 0.5f, c.y)
                lineTo(c.x - extent * 0.35f, c.y + extent / 2f)
                close()
            }
        drawPath(path, color)
    }
}

private fun DrawScope.drawSkipGlyph(
    forward: Boolean,
    color: Color,
    extent: Float,
) {
    val c = center
    val dir = if (forward) 1f else -1f
    val half = extent / 2f
    val path =
        Path().apply {
            moveTo(c.x - dir * half, c.y - half)
            lineTo(c.x + dir * half * 0.6f, c.y)
            lineTo(c.x - dir * half, c.y + half)
            close()
        }
    drawPath(path, color)
    val barX = if (forward) c.x + half * 0.6f else c.x - half * 0.6f - extent * 0.16f
    drawRect(color, Offset(barX, c.y - half), Size(extent * 0.16f, extent))
}

private fun rad(deg: Float) = deg * PI.toFloat() / 180f

private fun JogSpec.point(
    unit: Float,
    deg: Float,
    radius: Float,
) = Offset((cx + radius * cos(rad(deg))) * unit, (cy - radius * sin(rad(deg))) * unit)

private fun JogSpec.wedge(
    unit: Float,
    deg: Float,
    rOut: Float,
    rIn: Float,
    halfWidthDeg: Float,
) = Path().apply {
    val a = point(unit, deg - halfWidthDeg, rOut)
    val b = point(unit, deg + halfWidthDeg, rOut)
    val c = point(unit, deg, rIn)
    moveTo(a.x, a.y)
    lineTo(b.x, b.y)
    lineTo(c.x, c.y)
    close()
}

private fun fade(deg: Float) = 0.1f + 0.9f * sin(rad(deg)).pow(2)

private fun Int.mod10() = ((this % 10) + 10) % 10

/** Red needle with a diamond head, fixed at 12 o'clock. Glow is a wider, translucent copy. */
private fun DrawScope.pointer(
    cx: Float,
    top: Float,
    length: Float,
    unit: Float,
) {
    fun needle(halfWidth: Float) =
        Path().apply {
            moveTo((cx - halfWidth) * unit, top * unit)
            lineTo((cx + halfWidth) * unit, top * unit)
            lineTo(cx * unit, (top + length) * unit)
            close()
        }
    drawCircle(
        brush = Brush.radialGradient(listOf(Signal.copy(alpha = 0.35f), Color.Transparent), Offset(cx * unit, (top + length - 8f) * unit), 26f * unit),
        radius = 26f * unit,
        center = Offset(cx * unit, (top + length - 8f) * unit),
    )
    drawPath(needle(3.4f), Signal.copy(alpha = 0.3f))
    drawPath(needle(1.6f), Signal)
    fun diamond(r: Float) =
        Path().apply {
            val y = top - 5f
            moveTo(cx * unit, (y - r) * unit)
            lineTo((cx + r) * unit, y * unit)
            lineTo(cx * unit, (y + r) * unit)
            lineTo((cx - r) * unit, y * unit)
            close()
        }
    drawPath(diamond(5.5f), Signal)
    drawPath(diamond(1.8f), Ink)
}

private fun DrawScope.drawNeedles(
    spec: JogSpec,
    unit: Float,
    seconds: Float,
) {
    val r = 128f
    val step = 4.5f
    drawArc(
        color = Track,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset((spec.cx - r - 10f) * unit, (spec.cy - r - 10f) * unit),
        size = Size((r + 10f) * 2f * unit, (r + 10f) * 2f * unit),
        style = Stroke(width = unit),
    )
    val theta = seconds * spec.degPerSecond
    val base = floor(theta / step).toInt()
    val phi = theta - base * step
    for (i in 0 until 44) {
        val k = i - 41
        val a = 180f + k * step - phi
        if (a < 0f || a > 180f) continue
        val m = (base + k).mod10()
        val rank = if (m == 0) 2 else if (m == 5) 1 else 0
        val len = floatArrayOf(8f, 14f, 22f)[rank]
        val halfWidth = floatArrayOf(0.42f, 0.6f, 0.8f)[rank]
        val alpha = fade(a) * floatArrayOf(0.7f, 0.88f, 1f)[rank]
        val color = if (abs(a - 90f) < step && rank > 0) SignalLight else Paper
        drawPath(spec.wedge(unit, a, r, r - len, halfWidth), color.copy(alpha = alpha))
    }
    pointer(spec.cx, spec.cy - r - 14f, 36f, unit)
}

private fun formatClock(seconds: Int) = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

private fun DrawScope.drawBezel(
    spec: JogSpec,
    unit: Float,
    seconds: Float,
    textMeasurer: TextMeasurer,
) {
    val r = 120f
    drawArc(
        color = Band,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset((spec.cx - r - 26f) * unit, (spec.cy - r - 26f) * unit),
        size = Size((r + 26f) * 2f * unit, (r + 26f) * 2f * unit),
        style = Stroke(width = 30f * unit),
    )
    val firstTick = (floor(seconds / 5f).toInt() - 14) * 5
    for (i in 0 until 30) {
        val sec = firstTick + i * 5
        val a = 90f - (sec - seconds) * spec.degPerSecond
        if (a < 0f || a > 180f || sec < 0) continue
        val big = sec % 30 == 0
        drawPath(spec.wedge(unit, a, r + 12f, r + if (big) -2f else 4f, if (big) 0.9f else 0.5f), Paper.copy(alpha = fade(a)))
    }
    val firstLabel = (floor(seconds / 30f).toInt() - 3) * 30
    val labelStyle = TextStyle(fontSize = (11f * unit).toSp())
    for (i in 0 until 8) {
        val sec = firstLabel + i * 30
        val a = 90f - (sec - seconds) * spec.degPerSecond
        if (a < 8f || a > 172f || sec < 0) continue
        val pos = spec.point(unit, a, r + 26f)
        val near = abs(a - 90f) < 6f
        val layout = textMeasurer.measure(formatClock(sec), labelStyle.copy(color = (if (near) SignalLight else Paper).copy(alpha = 0.15f + 0.85f * sin(rad(a)).pow(3))))
        rotate(degrees = 90f - a, pivot = pos) {
            drawText(layout, topLeft = Offset(pos.x - layout.size.width / 2f, pos.y - layout.size.height / 2f))
        }
    }
    pointer(spec.cx, spec.cy - r - 44f, 40f, unit)
}

// ponytail: decorative loudness from the song id, not decoded audio; swap for real RMS once the player exposes it.
private fun loudness(
    second: Int,
    seed: Int,
): Float {
    val s = second + (seed and 0xFF)
    val v = abs(sin(s * 0.37f) * sin(s * 0.11f + 1f) + 0.25f * sin(s * 1.7f))
    return 0.25f + 0.75f * v.pow(0.8f).coerceAtMost(1f)
}

private fun DrawScope.drawWaveform(
    spec: JogSpec,
    unit: Float,
    seconds: Float,
    seed: Int,
    lengthSeconds: Float,
) {
    val r = 104f
    val first = floor(seconds).toInt() - 31
    for (i in 0 until 64) {
        val sec = first + i
        val a = 90f - (sec - seconds) * spec.degPerSecond
        if (a < 0f || a > 180f || sec < 0 || sec > lengthSeconds) continue
        val h = 6f + 30f * loudness(sec, seed)
        val color = if (sec <= seconds) Paper else Steel
        drawLine(
            color = color.copy(alpha = 0.15f + 0.85f * sin(rad(a)).pow(2)),
            start = spec.point(unit, a, r),
            end = spec.point(unit, a, r + h),
            strokeWidth = 2.4f * unit,
            cap = StrokeCap.Round,
        )
    }
    pointer(spec.cx, spec.cy - r - 44f, 50f, unit)
}

private fun DrawScope.drawVinyl(
    spec: JogSpec,
    unit: Float,
    seconds: Float,
) {
    val center = Offset(spec.cx * unit, spec.cy * unit)
    drawCircle(Color(0xFF111316), 140f * unit, center)
    var groove = 52f
    while (groove < 138f) {
        drawCircle(Color(0xFF1A1D21), groove * unit, center, style = Stroke(width = unit))
        groove += 3.2f
    }
    rotate(degrees = seconds * spec.degPerSecond, pivot = center) {
        drawArc(Color(0xFF2B2F35).copy(alpha = 0.5f), -90f, 22f, false, Offset((spec.cx - 138f) * unit, (spec.cy - 138f) * unit), Size(276f * unit, 276f * unit), style = Stroke(18f * unit))
        drawArc(Color(0xFF2B2F35).copy(alpha = 0.35f), 90f, 22f, false, Offset((spec.cx - 138f) * unit, (spec.cy - 138f) * unit), Size(276f * unit, 276f * unit), style = Stroke(18f * unit))
        drawCircle(Color(0xFF16181B), 50f * unit, center)
        drawCircle(Track, 50f * unit, center, style = Stroke(width = unit))
        val mark =
            Path().apply {
                moveTo(spec.cx * unit, (spec.cy - 47f) * unit)
                lineTo((spec.cx + 6f) * unit, (spec.cy - 41f) * unit)
                lineTo(spec.cx * unit, (spec.cy - 35f) * unit)
                lineTo((spec.cx - 6f) * unit, (spec.cy - 41f) * unit)
                close()
            }
        drawPath(mark, Signal)
        for (i in 0 until 12) {
            val a = i * 30f
            drawCircle(Paper.copy(alpha = 0.5f), 1.4f * unit, Offset((spec.cx + 132f * cos(rad(a))) * unit, (spec.cy + 132f * sin(rad(a))) * unit))
        }
    }
    // Fixed tonearm pointer at the rim.
    drawLine(Color(0xFF63676E), Offset((spec.cx + 118f) * unit, (spec.cy - 108f) * unit), Offset((spec.cx + 84f) * unit, (spec.cy - 76f) * unit), 3f * unit, StrokeCap.Round)
    drawCircle(Track, 7f * unit, Offset((spec.cx + 120f) * unit, (spec.cy - 110f) * unit))
    drawCircle(Color(0xFF63676E), 7f * unit, Offset((spec.cx + 120f) * unit, (spec.cy - 110f) * unit), style = Stroke(width = unit))
    val tip =
        Path().apply {
            moveTo((spec.cx + 80f) * unit, (spec.cy - 80f) * unit)
            lineTo((spec.cx + 87f) * unit, (spec.cy - 81f) * unit)
            lineTo((spec.cx + 86f) * unit, (spec.cy - 74f) * unit)
            close()
        }
    drawPath(tip, Signal)
}

private fun DrawScope.drawThumb(
    spec: JogSpec,
    unit: Float,
    seconds: Float,
) {
    val rw = 128f
    val step = 9f
    val cx = spec.cx
    val cy = spec.cy
    drawRoundRect(
        brush = Brush.horizontalGradient(
            0f to Ink,
            0.18f to Color(0xFF1B1E22),
            0.5f to Color(0xFF23272C),
            0.82f to Color(0xFF1B1E22),
            1f to Ink,
            startX = (cx - rw) * unit,
            endX = (cx + rw) * unit,
        ),
        topLeft = Offset((cx - rw) * unit, (cy - 26f) * unit),
        size = Size(rw * 2f * unit, 52f * unit),
        cornerRadius = CornerRadius(10f * unit),
    )
    val theta = seconds * spec.degPerSecond
    val base = floor(theta / step).toInt()
    val phi = theta - base * step
    for (i in 0 until 22) {
        val a = (i - 10) * step - phi
        if (a < -88f || a > 88f) continue
        val x = cx + rw * sin(rad(a))
        val w = max(0.6f, 3.4f * cos(rad(a)))
        val major = (((base + i - 10) % 4) + 4) % 4 == 0
        val h = if (major) 22f else 15f
        drawRect(
            Paper.copy(alpha = cos(rad(a)).pow(1.5f) * if (major) 1f else 0.6f),
            topLeft = Offset((x - w / 2f) * unit, (cy - h) * unit),
            size = Size(w * unit, h * 2f * unit),
        )
    }
    drawRect(Signal.copy(alpha = 0.3f), Offset((cx - 1.8f) * unit, (cy - 38f) * unit), Size(3.6f * unit, 68f * unit))
    drawRect(Signal, Offset((cx - 1f) * unit, (cy - 38f) * unit), Size(2f * unit, 68f * unit))
    val head =
        Path().apply {
            moveTo(cx * unit, (cy - 49f) * unit)
            lineTo((cx + 5.5f) * unit, (cy - 43.5f) * unit)
            lineTo(cx * unit, (cy - 38f) * unit)
            lineTo((cx - 5.5f) * unit, (cy - 43.5f) * unit)
            close()
        }
    drawPath(head, Signal)
}
