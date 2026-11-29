package com.metrolist.shared.ui.screens

import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.ui.haptics.HapticEvent
import com.metrolist.shared.ui.haptics.rememberMetrolistHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt

// Siren library views (spec: siren/deck-build-plan.md, stages 3 and 4).

private val Signal = Color(0xFFC1121F)
private val SignalHi = Color(0xFFFF5A60)
private val Paper = Color(0xFFF3F2EE)
private val Mute = Color(0xFFA3A7AD)
private val Steel = Color(0xFF63676E)
// Diamond with rounded tips: each vertex is replaced by a quadratic curve over 16% of the edge.
private val Diamond = GenericShape { s, _ ->
    val t = Offset(s.width / 2f, 0f); val r = Offset(s.width, s.height / 2f)
    val b = Offset(s.width / 2f, s.height); val l = Offset(0f, s.height / 2f)
    val k = 0.16f
    fun at(a: Offset, z: Offset) = Offset(a.x + (z.x - a.x) * k, a.y + (z.y - a.y) * k)
    val start = at(t, r)
    moveTo(start.x, start.y)
    for ((v, next, prev) in listOf(Triple(r, b, t), Triple(b, l, r), Triple(l, t, b), Triple(t, r, l))) {
        val p0 = at(v, prev); val p1 = at(v, next)
        lineTo(p0.x, p0.y); quadraticTo(v.x, v.y, p1.x, p1.y)
    }
    close()
}

/** GRID | EXPLORE switch shown under the Albums header. */
@Composable
fun SirenAlbumViewToggle(explore: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.wrapContentWidth(Alignment.Start).padding(top = 8.dp, bottom = 4.dp).background(Color(0xE60A0A0A), RoundedCornerShape(3.dp)).border(1.dp, Color(0xFF2A2D32), RoundedCornerShape(3.dp)).clip(RoundedCornerShape(3.dp))) {
        for ((label, v) in listOf("LIST" to false, "EXPLORE" to true)) {
            Text(
                label, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold,
                color = if (explore == v) Color(0xFF0A0A0A) else Mute,
                modifier = Modifier.background(if (explore == v) Paper else Color.Transparent).clickable { onChange(v) }.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

/** Albums "Explore": diamond lattice that fills the screen and wraps round; the focused diamond is bigger. */
@Composable
fun SirenAlbumExplore(albums: List<com.metrolist.shared.model.YTItem>, currentTitle: String?, onOpen: (com.metrolist.shared.model.YTItem) -> Unit, modifier: Modifier = Modifier, surprise: Int = 0, captionBottom: androidx.compose.ui.unit.Dp = 0.dp) {
    if (albums.isEmpty()) return
    val haptics = rememberMetrolistHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // Siren v2: rounded-tip diamonds in a staggered lattice that wraps forever (outer items 0.85x)
    val d = 104f; val sp = d + 2f; val cols = 4
    val rows = maxOf(12, ((albums.size + cols - 1) / cols).let { if (it % 2 == 1) it + 1 else it })
    val pw = cols * sp; val ph = rows * sp / 2f
    val cells = remember(albums) { List(cols * rows) { i -> Offset(((i % cols) + ((i / cols) % 2) / 2f) * sp, (i / cols) * sp / 2f) } }
    val itemShape = Diamond
    fun wrap(v: Float, p: Float) = ((v + p / 2f) % p + p) % p - p / 2f
    val pan = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var focus by remember { mutableIntStateOf(-1) }
    val grey = remember { ColorMatrix().apply { setToSaturation(0f) } }
    fun centreOn(i: Int) = scope.launch {
        val c = cells[i]; val now = pan.value
        pan.animateTo(Offset(now.x - wrap(c.x + now.x, pw), now.y - wrap(c.y + now.y, ph)), spring(0.85f, Spring.StiffnessMediumLow))
    }
    // Siren: "Surprise me" bumps this counter; glide to a random diamond
    LaunchedEffect(surprise) { if (surprise > 0) centreOn(cells.indices.random()) }
    BoxWithConstraints(
        modifier.fillMaxSize().pointerInput(albums) {
            val vt = VelocityTracker()
            detectDragGestures(
                onDragStart = { vt.resetTracking(); scope.launch { pan.stop() } },
                onDragEnd = {
                    val v = vt.calculateVelocity()
                    scope.launch {
                        pan.animateDecay(Offset(v.x / density.density, v.y / density.density), exponentialDecay(3f))
                        if (focus >= 0) centreOn(focus)
                    }
                },
            ) { ch, drag ->
                vt.addPosition(ch.uptimeMillis, ch.position)
                scope.launch { pan.snapTo(pan.value + Offset(drag.x / density.density, drag.y / density.density)) }
            }
        },
    ) {
        val mw = maxWidth.value; val mh = maxHeight.value
        val cx = mw / 2f; val cy = mh / 2f
        var best = Float.MAX_VALUE; var bi = 0
        // lattice layer fades to transparent at every edge, so the app's ambient ground (and the bars) continue seamlessly
        Box(
            Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.78f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.14f to Color.Black, 0.86f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
        ) {
        cells.forEachIndexed { i, c ->
            val px = wrap(c.x + pan.value.x, pw); val py = wrap(c.y + pan.value.y, ph); val dist = hypot(px, py)
            if (dist < best) { best = dist; bi = i }
            val f = 1f + 0.35f * exp(-dist / 70f)
            val sc = 0.85f + 0.45f * exp(-((dist / 45f) * (dist / 45f)))
            val x = cx + px * f; val y = cy + py * f
            if (x < -80 || x > mw + 80 || y < -80 || y > mh + 80) return@forEachIndexed
            val a = albums[i % albums.size]
            val isFocus = i == focus
            Box(
                Modifier.offset { IntOffset(((x - d / 2f) * density.density).roundToInt(), ((y - d / 2f) * density.density).roundToInt()) }
                    .size(d.dp).zIndex(100f - dist / 10f)
                    .graphicsLayer { scaleX = sc; scaleY = sc; alpha = maxOf(0.45f, 1f - dist / 620f) }
                    // Siren: bokeh, the further from the focused song the softer it gets
                    .then(if (isFocus) Modifier else Modifier.blur(minOf(7f, dist / 45f).dp))
                    .clip(itemShape).clickable { if (!isFocus) centreOn(i); onOpen(a) },   // Siren: one tap plays
            ) {
                AsyncImage(a.thumbnail, a.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    colorFilter = if (isFocus || a.title == currentTitle) null else ColorFilter.colorMatrix(grey))
            }
        }
        }
        if (bi != focus) { if (focus >= 0) haptics.perform(HapticEvent.SEGMENT_TICK); focus = bi }
        val fa = albums[focus.coerceAtLeast(0) % albums.size]
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().zIndex(200f)
                .padding(top = 46.dp, bottom = 16.dp + captionBottom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(fa.title, color = Paper, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            Text(when (fa) { is AlbumItem -> fa.artists; is com.metrolist.shared.model.SongItem -> fa.artists; else -> emptyList() }.joinToString { it.name }.uppercase(), color = Mute, fontSize = 10.sp, letterSpacing = 2.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 24.dp, end = 24.dp))
        }
    }
}

/** Playlists, Niagara style: straight list; slide a finger on the A-Z strip, letters bulge and the list jumps. */
@Composable
fun SirenPlaylistNiagara(playlists: List<PlaylistItem>, onOpen: (PlaylistItem) -> Unit, modifier: Modifier = Modifier) {
    if (playlists.isEmpty()) return
    val haptics = rememberMetrolistHaptics()
    val scope = rememberCoroutineScope()
    val sorted = remember(playlists) { playlists.sortedBy { it.title.lowercase() } }
    val pos = remember { Animatable(0f) }
    var azY by remember { mutableFloatStateOf(-1f) }          // finger y on the strip, -1 = idle
    var azLetter by remember { mutableStateOf<Char?>(null) }
    val abc = ('A'..'Z').toList()
    val rowH = 74f
    fun jumpTo(i: Int) = scope.launch { pos.animateTo(i.toFloat(), spring(0.85f, Spring.StiffnessMediumLow)) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val h = maxHeight.value
        val rowW = maxWidth - 70.dp
        // list
        Box(
            Modifier.fillMaxSize().pointerInput(sorted) {
                detectVerticalDragGestures(
                    onDragEnd = { jumpTo(pos.value.roundToInt().coerceIn(0, sorted.lastIndex)) },
                ) { _, dy -> scope.launch { pos.snapTo((pos.value - dy / density / rowH).coerceIn(-0.4f, sorted.lastIndex + 0.4f)) } }
            },
        ) {
            sorted.forEachIndexed { i, p ->
                val o = i - pos.value; val a = abs(o)
                val y = h / 2f - 35f + o * rowH
                if (y < -rowH || y > h + rowH) return@forEachIndexed
                val on = a < 0.5f
                val z = if (on && azY >= 0f) 1.12f else 1f
                Row(
                    Modifier.offset { IntOffset((18 * density).roundToInt(), (y * density).roundToInt()) }
                        .width(rowW).height(70.dp)
                        .graphicsLayer { scaleX = (if (on) 1f else 0.94f) * z; scaleY = scaleX; alpha = maxOf(0.35f, 1f - a * 0.12f); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.12f, 0.5f) }
                        .clip(RoundedCornerShape(40.dp))
                        .then(if (on) Modifier.background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.03f)))) else Modifier)
                        .clickable { if (on) onOpen(p) else jumpTo(i) }
                        .padding(start = 7.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AsyncImage(p.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp).clip(CircleShape).border(1.dp, Color(0xFF2A2D32), CircleShape))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, color = Paper, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((p.songCount ?: p.author ?: "").uppercase(), color = Mute, fontSize = 9.5.sp, letterSpacing = 2.sp, maxLines = 1)
                    }
                    if (on && azY < 0f) {
                        Text("OPEN", color = Color(0xFF0A0A0A), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp,
                            modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Paper).padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            }
        }
        // A-Z strip
        val has = remember(sorted) { sorted.mapNotNull { it.title.firstOrNull()?.uppercaseChar() }.toSet() }
        val stripTop = h / 2f - abc.size * 16f / 2f
        // Siren: the strip stays invisible until a finger is on it
        val stripAlpha by androidx.compose.animation.core.animateFloatAsState(if (azY >= 0f) 1f else 0f, label = "az")
        Column(
            Modifier.align(Alignment.CenterEnd).width(34.dp).zIndex(50f).graphicsLayer { alpha = stripAlpha }.pointerInput(sorted) {
                awaitEachGesture {
                    val down = awaitFirstDown(); var lastL: Char? = null
                    fun at(yPx: Float) {
                        val yDp = yPx / density
                        azY = yDp
                        val k = (yDp / 16f).toInt().coerceIn(0, abc.lastIndex)
                        val l = abc[k]; azLetter = l
                        if (l != lastL) {
                            lastL = l; haptics.perform(HapticEvent.SEGMENT_TICK)
                            val idx = sorted.indexOfFirst { (it.title.firstOrNull()?.uppercaseChar() ?: 'Z') >= l }.let { if (it < 0) sorted.lastIndex else it }
                            jumpTo(idx)
                        }
                    }
                    at(down.position.y); down.consume()
                    while (true) { val ev = awaitPointerEvent(); val c = ev.changes.first(); if (!c.pressed) break; at(c.position.y); c.consume() }
                    azY = -1f; azLetter = null
                }
            },
        ) {
            abc.forEachIndexed { n, l ->
                val c = n * 16f + 8f
                val g = if (azY >= 0f) exp(-(((azY - c) / 26f) * ((azY - c) / 26f))) else 0f
                Text(
                    l.toString(), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    color = when { l == azLetter -> SignalHi; l in has -> Color(0xFFD9D7D1); else -> Steel },
                    modifier = Modifier.fillMaxWidth().height(16.dp).graphicsLayer {
                        translationX = -g * 26f * density; scaleX = 1f + g * 1.3f; scaleY = scaleX
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                    },
                )
            }
        }
        // big letter bubble
        azLetter?.let { l ->
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = (-58).dp, y = (stripTop + azY - 27f).dp).size(54.dp).zIndex(60f).clip(Diamond).background(Paper),
                contentAlignment = Alignment.Center,
            ) { Text(l.toString(), color = Color(0xFF0A0A0A), fontSize = 28.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
