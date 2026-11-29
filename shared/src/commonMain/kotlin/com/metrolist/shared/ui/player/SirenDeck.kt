package com.metrolist.shared.ui.player

import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import com.metrolist.shared.generated.resources.Res
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import com.metrolist.shared.ui.utils.nativeBlurCompat
import com.metrolist.shared.generated.resources.siren_vinyl_blank
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.togetherWith
import com.metrolist.shared.ui.siren.theme.sirenLiquidGlass
import com.metrolist.shared.ui.haptics.HapticEvent
import com.metrolist.shared.ui.haptics.rememberMetrolistHaptics
import com.metrolist.shared.viewmodels.PlayerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

// Siren v2 "Deck": cover carousel over a half black vinyl. Turn the record = browse the queue,
// drag the red needle = seek, hold then turn = scrub. Spec: siren/deck-build-plan.md.

private val Signal = Color(0xFFC1121F)
private val SignalHi = Color(0xFFFF5A60)
private val Paper = Color(0xFFF3F2EE)
private val Mute = Color(0xFFA3A7AD)
private val Bone = Color(0xFFC9C8C3)

private enum class WheelMode { NONE, BROWSE, SCRUB, SEEK }

/** Current audio output label (speaker / earphone / Bluetooth name), provided by the platform shell. */
val LocalSirenAudioOutput = androidx.compose.runtime.compositionLocalOf { "" }

/** Music volume actions for the output icon (mute toggle, up, down), provided by the platform shell. */
class SirenVolume(
    val isMuted: () -> Boolean = { false },
    val toggleMute: () -> Unit = {},
    val up: () -> Unit = {},
    val down: () -> Unit = {},
    /** 0..1 music volume */
    val level: () -> Float = { 0.5f },
    val setLevel: (Float) -> Unit = {},
)
val LocalSirenVolume = androidx.compose.runtime.staticCompositionLocalOf { SirenVolume() }

/** App-wide animated ground (topography), drawn by the platform shell; null = static fallback. */
val LocalSirenGround = androidx.compose.runtime.staticCompositionLocalOf<(@Composable (Modifier) -> Unit)?> { null }

/** Wheel detent feedback (click + vibration; true = heavy song step), provided by the platform shell. */
val LocalSirenClickSound = androidx.compose.runtime.staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
fun SirenDeck(
    viewModel: PlayerViewModel,
    uiState: PlayerViewModel.PlayerUiState,
    isPlaying: Boolean,
    onOpenQueue: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberMetrolistHaptics()
    val click = LocalSirenClickSound.current
    val queue = uiState.queueItems
    val curId = uiState.currentSong?.id
    val cur = queue.indexOfFirst { it.id == curId }.takeIf { it >= 0 } ?: uiState.currentQueueIndex.coerceAtLeast(0)
    var sel by remember { mutableIntStateOf(cur) }
    var lastBrowse by remember { mutableIntStateOf(0) }
    LaunchedEffect(cur) { sel = cur }
    LaunchedEffect(lastBrowse) {               // browsing idles back to the playing song
        if (lastBrowse != 0) { delay(5000); sel = cur }
    }
    val shown = queue.getOrNull(sel)
    val scope = rememberCoroutineScope()
    val browseFrac = remember { Animatable(0f) }

    // live position, smooth between player updates
    var posMs by remember { mutableLongStateOf(viewModel.currentPositionMs()) }
    var mode by remember { mutableStateOf(WheelMode.NONE) }
    var localMs by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) { withFrameMillis { if (mode != WheelMode.SCRUB && mode != WheelMode.SEEK) posMs = viewModel.currentPositionMs() } }
    }
    val dur = uiState.duration.coerceAtLeast(1L)
    val shownMs = if (mode == WheelMode.SCRUB || mode == WheelMode.SEEK) localMs.toLong() else posMs
    val progress = (shownMs.toFloat() / dur).coerceIn(0f, 1f)
    // Lyric mode = the existing "show lyrics on player" setting, which also makes PlayerScreen load lyrics.
    val lyricMode = com.metrolist.shared.settings.Settings.shared.showLyricsOnPlayer

    Box(modifier.fillMaxSize().background(Color(0xFF040404))) {
        // same moving topography as the app shell when the platform provides it
        LocalSirenGround.current?.invoke(Modifier.fillMaxSize()) ?: SirenContourBackground(Modifier.fillMaxSize())
        Column(
            // Siren v2: clear a punch-hole camera even in immersive mode
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.statusBars).only(WindowInsetsSides.Top)).navigationBarsPadding().padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Siren v2: no header; the player menu lives in the ◇ popover ("More").
            Spacer(Modifier.height(20.dp))
            DeckCarousel(
                queue = queue, sel = sel, extra = browseFrac.value,
                onSelect = { i -> if (i in queue.indices) { sel = i; viewModel.uiState.value.queueEntryKeys.getOrNull(i)?.let(viewModel::playQueueEntry) } },
                modifier = Modifier.fillMaxWidth().height(250.dp).padding(top = 6.dp),
            )
            // title row (Apple Music style): title + artist left-aligned, two small filled round buttons on the right
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(shown?.title ?: "", color = Paper, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text(shown?.artists ?: "", color = Mute, fontSize = 13.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
                }
                RoundAction({ viewModel.toggleLike() }) { heartIcon(it, uiState.isLiked) }
                Spacer(Modifier.width(10.dp))
                Box {
                    var more by remember { mutableStateOf(false) }
                    RoundAction({ more = true }) { dotsIcon(it) }
                    // floating glass popover: translucent ink + specular rim
                    DropdownMenu(expanded = more, onDismissRequest = { more = false }, containerColor = Color(0xB80A0A0A),
                        shape = RoundedCornerShape(18.dp), tonalElevation = 0.dp, shadowElevation = 0.dp,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.45f), Color(0xFFC5A059).copy(alpha = 0.25f), Color.White.copy(alpha = 0.05f))),
                        )) {
                        MoreItem("Repeat", uiState.repeatMode != 0) { more = false; viewModel.toggleRepeat() }
                        MoreItem("Shuffle", uiState.isShuffleOn) { more = false; viewModel.toggleShuffle() }
                        MoreItem("Queue", false) { more = false; onOpenQueue() }
                        MoreItem("Lyrics", lyricMode) { more = false; com.metrolist.shared.settings.Settings.shared.showLyricsOnPlayer = !lyricMode }
                        MoreItem("More", false) { more = false; onOpenMenu() }
                    }
                }
            }
            // progress lives on the disk rim (diamond needle); only output + time stay up here
            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                // output as an icon only: speaker vs headphones (wired / Bluetooth / USB)
                // output icon = mute toggle; − / + step the music volume
                val vol = LocalSirenVolume.current
                var muted by remember { mutableStateOf(vol.isMuted()) }
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).clip(CircleShape).clickable { vol.toggleMute(); muted = vol.isMuted() }, contentAlignment = Alignment.CenterStart) {
                        OutputIcon(speaker = LocalSirenAudioOutput.current == "Speaker", muted = muted, modifier = Modifier.size(18.dp, 14.dp))
                    }
                    VolumeSlider(vol, onChanged = { muted = vol.isMuted() }, modifier = Modifier.padding(start = 6.dp).width(96.dp).height(24.dp))
                }
                Text(if (mode == WheelMode.SEEK) "${fmt(shownMs)} / ${fmt(dur)}" else fmt(dur - shownMs).let { "-$it" }, color = Mute, fontSize = 10.sp)
            }
            val hint = when {
                sel != cur -> "TAP ▶ TO PLAY"
                else -> ""
            }
            if (hint.isNotEmpty()) Text(hint, color = SignalHi, fontSize = 10.sp, letterSpacing = 2.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 6.dp))
            // middle zone: synced lyrics in lyric mode, otherwise empty space (wheel stays anchored at the bottom)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (lyricMode) {
                    DeckLyrics(
                        lines = uiState.lyrics,
                        loading = uiState.isLyricsLoading,
                        positionMs = posMs + uiState.lyricsOffsetMs,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // ---- full record; the red label is the play button
            Box(Modifier.size(300.dp)) {
                VinylHalf(
                    progress = progress,
                    labelTurnDeg = (shownMs / 1000f * 25f) % 360f,
                    onDown = { mode = WheelMode.NONE },
                    onNeedleGrab = { mode = WheelMode.SEEK; localMs = posMs.toFloat(); haptics.perform(HapticEvent.DRAG_START) },
                    onNeedleTo = { p ->
                        val ms = p * dur
                        if ((ms / (dur / 60f)).toInt() != (localMs / (dur / 60f)).toInt()) haptics.perform(HapticEvent.SEGMENT_TICK)
                        localMs = ms
                    },
                    onHold = { mode = WheelMode.SCRUB; localMs = posMs.toFloat(); haptics.perform(HapticEvent.LONG_PRESS) },
                    onTurn = { dd, ticks ->
                        if (mode == WheelMode.SCRUB) {
                            localMs = (localMs + dd / 12f * 1000f).coerceIn(0f, dur.toFloat())
                            repeat(ticks) { haptics.perform(HapticEvent.SEGMENT_TICK) }
                        }
                    },
                    onSongStep = { s ->
                        if (mode != WheelMode.SCRUB && queue.isNotEmpty()) {
                            mode = WheelMode.BROWSE
                            sel = (sel + s + queue.size) % queue.size
                            lastBrowse++
                            click(true)
                        }
                    },
                    onBrowseFrac = { f -> scope.launch { browseFrac.snapTo(f) } },
                    // detent feel while browsing: light tick + click every 7.5 deg
                    onDetent = { if (mode != WheelMode.SCRUB) click(false) },
                    onUp = {
                        scope.launch { browseFrac.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) }
                        if (mode == WheelMode.SCRUB || mode == WheelMode.SEEK) { viewModel.seekToPosition(localMs.toLong()); posMs = localMs.toLong() }
                        mode = WheelMode.NONE
                    },
                    modifier = Modifier.fillMaxSize(),
                    showProgress = true,
                )
                // red label = a physical 3D button (domed, bevelled, sinks when pressed)
                PhysicalPlayButton(
                    playing = isPlaying && sel == cur,
                    modifier = Modifier.align(Alignment.Center).size(118.dp),
                    onClick = {
                        if (sel != cur) viewModel.uiState.value.queueEntryKeys.getOrNull(sel)?.let(viewModel::playQueueEntry)
                        else viewModel.togglePlayPause()
                        haptics.perform(HapticEvent.PRESS)
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun DeckProgressBar(
    progress: Float,
    onSeekStart: () -> Unit,
    onSeekTo: (Float) -> Unit,
    onSeekEnd: () -> Unit,
    modifier: Modifier,
) {
    Canvas(
        modifier
            .height(28.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> onSeekStart(); onSeekTo((o.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = onSeekEnd,
                    onDragCancel = onSeekEnd,
                    onHorizontalDrag = { ch, _ -> ch.consume(); onSeekTo((ch.position.x / size.width).coerceIn(0f, 1f)) },
                )
            }.pointerInput(Unit) {
                detectTapGestures { o -> onSeekStart(); onSeekTo((o.x / size.width).coerceIn(0f, 1f)); onSeekEnd() }
            },
    ) {
        val y = size.height / 2f
        val x = size.width * progress.coerceIn(0f, 1f)
        val w = 2.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.18f), Offset(0f, y), Offset(size.width, y), w, StrokeCap.Round)
        drawLine(Signal, Offset(0f, y), Offset(x, y), w, StrokeCap.Round)
        val d = 7.dp.toPx()
        val thumb = Path().apply { moveTo(x, y - d); lineTo(x + d, y); lineTo(x, y + d); lineTo(x - d, y); close() }
        drawPath(thumb, Signal)
        drawPath(thumb, SignalHi, style = Stroke(1.dp.toPx()))
    }
}

/** Two-line synced lyrics: current (bright) + next (dim). */
@Composable
private fun DeckLyrics(lines: List<com.metrolist.shared.model.LyricsEntry>, loading: Boolean, positionMs: Long, modifier: Modifier) {
    val idx = lines.indexOfLast { it.time <= positionMs }
    Column(modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (lines.isEmpty()) {
            Text(if (loading) "Loading lyrics…" else "No lyrics", color = Mute, fontSize = 13.sp)
            return@Column
        }
        // new line springs up from below with a slight overshoot; the old one floats up and fades
        androidx.compose.animation.AnimatedContent(
            targetState = lines.getOrNull(idx)?.text ?: "♪",
            transitionSpec = {
                val bounce = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)
                (androidx.compose.animation.slideInVertically(bounce) { it } + androidx.compose.animation.fadeIn())
                    .togetherWith(androidx.compose.animation.slideOutVertically(spring(stiffness = Spring.StiffnessMediumLow)) { -it / 2 } + androidx.compose.animation.fadeOut())
                    .using(androidx.compose.animation.SizeTransform(clip = false)) // descenders + bounce never clipped
            },
            label = "deckLyric",
            // current line takes all leftover height so long lines can wrap instead of being cut
            modifier = Modifier.weight(1f, fill = false),
        ) { line ->
            // whole line always fits: font steps down 19sp -> 13sp, up to 3 lines
            androidx.compose.foundation.text.BasicText(
                line,
                style = androidx.compose.ui.text.TextStyle(color = Paper, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 1.3.em, lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None)),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = 19.sp, stepSize = 1.sp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            )
        }
        Text(lines.getOrNull(idx + 1)?.text.orEmpty(), color = Mute.copy(alpha = 0.7f), fontSize = 14.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

private fun fmt(ms: Long): String { val s = ms / 1000; return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }

// ---------------------------------------------------------------- carousel
@Composable
private fun DeckCarousel(queue: List<PlayerViewModel.QueueItemUiModel>, sel: Int, extra: Float, onSelect: (Int) -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val pos = remember { Animatable(sel.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(sel) { if (!dragging) pos.animateTo(sel.toFloat(), spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) }
    val grey = remember { ColorMatrix().apply { setToSaturation(0f) } }
    val sideBlurPx = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.toPx() }
    Box(
        modifier.pointerInput(queue.size, sel) {
            detectHorizontalDragGestures(
                onDragStart = { dragging = true },
                onDragEnd = {
                    dragging = false
                    val d = pos.value - sel
                    val target = (sel + (d + sign(d) * 0.3f).roundToInt()).coerceIn(0, queue.lastIndex)
                    if (target != sel) onSelect(target)
                    else scope.launch { pos.animateTo(sel.toFloat(), spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) }
                },
                onDragCancel = { dragging = false; scope.launch { pos.animateTo(sel.toFloat()) } },
                onHorizontalDrag = { _, dx -> scope.launch { pos.snapTo((pos.value - dx / 150f).coerceIn(-0.4f, queue.lastIndex + 0.4f)) } },
            )
        },
        contentAlignment = Alignment.TopCenter,
    ) {
        val p = pos.value + extra
        val base = p.roundToInt()
        val order = (-3..3).sortedByDescending { abs(it) }      // far ones first, centre drawn last
        for (kk in order) {
            val i = base + kk
            val item = queue.getOrNull(i) ?: continue
            val o = i - p
            val k = if (i == base) 0 else 1
            val a = abs(o).coerceAtMost(3f)
            val s = sign(o)
            val x = s * (if (a < 1f) a * 120f else 120f + (a - 1f) * 46f)
            val ry = -s * a.coerceAtMost(1f) * 58f
            val sc = 1f - a.coerceAtMost(1f) * 0.25f - (a - 1f).coerceAtLeast(0f) * 0.1f
            Box(
                Modifier.size(216.dp)
                    .graphicsLayer {
                        translationX = x.dp.toPx(); rotationY = ry; cameraDistance = 12f * density
                        scaleX = sc; scaleY = sc; alpha = if (a > 2.6f) 0f else 1f
                    }
                    .clickable(interactionSource = null, indication = null) { if (k != 0) onSelect(i) },
            ) {
                AsyncImage(
                    model = item.thumbnail, contentDescription = item.title, contentScale = ContentScale.Crop,
                    colorFilter = if (k == 0) null else ColorFilter.colorMatrix(grey),
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
                        // side covers soften with distance (RenderEffect blur on API 31+)
                        .then(if (k != 0) Modifier.nativeBlurCompat(a.coerceAtMost(1.5f) * sideBlurPx) else Modifier)
                        .drawWithContent { drawContent(); if (k != 0) drawRect(Color.Black.copy(alpha = 0.38f)) },
                )
                // floor reflection
                AsyncImage(
                    model = item.thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
                    colorFilter = if (k == 0) null else ColorFilter.colorMatrix(grey),
                    modifier = Modifier.fillMaxSize().offset(y = 218.dp).clip(RoundedCornerShape(16.dp))
                        .graphicsLayer { scaleY = -1f; compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.68f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.22f)), blendMode = BlendMode.DstIn)
                        },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- vinyl
@Composable
private fun VinylHalf(
    progress: Float,
    labelTurnDeg: Float,
    onDown: () -> Unit,
    onNeedleGrab: () -> Unit,
    onNeedleTo: (Float) -> Unit,
    onHold: () -> Unit,
    onTurn: (Float, Int) -> Unit,
    onSongStep: (Int) -> Unit,
    onBrowseFrac: (Float) -> Unit,
    onDetent: () -> Unit = {},
    onUp: () -> Unit,
    modifier: Modifier,
    showProgress: Boolean = true,
) {
    var spin by remember { mutableFloatStateOf(0f) }
    val vinyl = org.jetbrains.compose.resources.imageResource(Res.drawable.siren_vinyl_blank)
    var flash by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(flash) { if (flash > 0f) { delay(45); flash = 0f } }
    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.width * (124f / 260f)
                fun ang(p: Offset) = (atan2(p.y - c.y, p.x - c.x) * 180f / PI).toFloat()
                val dist = hypot(down.position.x - c.x, down.position.y - c.y)
                if (dist > r + 30f || dist < r * (63f / 124f)) return@awaitEachGesture   // label = play button
                onDown()
                // needle knob sits on the rim at the progress angle
                val na = (-90f + progress * 360f) * PI.toFloat() / 180f
                var lastP = progress
                val knob = Offset(c.x + (r + 12f) * cos(na), c.y + (r + 12f) * sin(na))
                val seeking = showProgress && hypot(down.position.x - knob.x, down.position.y - knob.y) < 28.dp.toPx()
                if (seeking) onNeedleGrab()
                var last = ang(down.position); var moved = 0f; var acc = 0f; var bacc = 0f; var dacc = 0f
                val t0 = down.uptimeMillis; var held = false
                while (true) {
                    val ev = awaitPointerEvent(); val ch = ev.changes.first()
                    if (!ch.pressed) break
                    if (!seeking && !held && moved < 4f && ch.uptimeMillis - t0 > 380) { held = true; onHold() }
                    if (ch.positionChange() == Offset.Zero) continue
                    ch.consume()
                    val a = ang(ch.position)
                    if (seeking) { var q = ((a + 90f + 360f) % 360f) / 360f; if (lastP > .75f && q < .25f) q = 1f else if (lastP < .25f && q > .75f) q = 0f; lastP = q; onNeedleTo(q); continue }
                    var dd = a - last; if (dd > 180f) dd -= 360f; if (dd < -180f) dd += 360f
                    last = a; moved += abs(dd); spin += dd
                    if (held) {
                        acc += dd; var ticks = 0
                        while (abs(acc) >= 7.5f) { acc -= sign(acc) * 7.5f; ticks++ }
                        if (ticks > 0) flash = 1f
                        onTurn(dd, ticks)
                    } else {
                        dacc += dd
                        while (abs(dacc) >= 7.5f) { dacc -= sign(dacc) * 7.5f; onDetent() }
                        bacc += dd
                        while (abs(bacc) >= 30f) { val s = sign(bacc).toInt(); bacc -= s * 30f; flash = 1f; onSongStep(s) }
                        onBrowseFrac(bacc / 30f)
                    }
                }
                onUp()
            }
        },
    ) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.width * (124f / 260f)
        val k = size.width / 260f
        // The user's vinyl artwork without the logo (siren/assets/vinyl-blank.png), turning as one piece;
        // a paper diamond on the plain red label makes the turn visible.
        // 3D disk: soft contact shadow underneath, the record turning, then FIXED light on top (sheen + rim catch)
        drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent), c.copy(y = c.y + 10 * k), r * 1.08f), r * 1.08f, c.copy(y = c.y + 10 * k))
        rotate(labelTurnDeg + spin, c) {
            drawImage(vinyl, dstOffset = androidx.compose.ui.unit.IntOffset((c.x - r).toInt(), (c.y - r).toInt()),
                dstSize = androidx.compose.ui.unit.IntSize((2 * r).toInt(), (2 * r).toInt()))
        }
        // two opposite light bands sweeping across the grooves (stay put while the record spins)
        drawCircle(
            Brush.sweepGradient(
                0f to Color.Transparent, 0.08f to Color.White.copy(alpha = 0.10f), 0.16f to Color.Transparent,
                0.5f to Color.Transparent, 0.58f to Color.White.copy(alpha = 0.07f), 0.66f to Color.Transparent,
                1f to Color.Transparent,
                center = c,
            ),
            r, c,
        )
        // edge falloff + top-left rim catch light
        drawCircle(Brush.radialGradient(0.82f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f), center = c, radius = r), r, c)
        drawArc(Color.White.copy(alpha = 0.35f), 200f, 70f, false, Offset(c.x - r + k, c.y - r + k), Size(2 * r - 2 * k, 2 * r - 2 * k), style = Stroke(1.4f * k))
        // rim, progress, needle, detent flash (progress/needle only when the wheel owns seeking)
        drawArc(Color(0xFF2E3135), 0f, 360f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(1.5f * k))
        // no progress arc: the diamond needle alone marks the position on the rim
        if (showProgress) rotate(progress * 360f - 270f, c) {
            // needle = small red skull just outside the rim, fangs pointing at the centre (local +x = toward centre)
            val hx = c.x - r - 4 * k   // head just outside the rim, fangs bite into the record
            drawCircle(Signal, 5f * k, Offset(hx, c.y))
            for (dy in listOf(-2.6f, 0f, 2.6f)) {
                val fang = Path().apply {
                    moveTo(hx + 2.5f * k, c.y + (dy - 1.2f) * k)
                    lineTo(hx + 2.5f * k, c.y + (dy + 1.2f) * k)
                    lineTo(hx + (if (dy == 0f) 9.5f else 8f) * k, c.y + dy * k)
                    close()
                }
                drawPath(fang, Signal)
            }
            val hole = Color(0xFF0A0A0A)
            drawCircle(hole, 1.35f * k, Offset(hx - 1.3f * k, c.y - 2f * k))   // eyes
            drawCircle(hole, 1.35f * k, Offset(hx - 1.3f * k, c.y + 2f * k))
            drawCircle(hole, 1.05f * k, Offset(hx + 1.6f * k, c.y))            // nose
        }
        if (flash > 0f) {
            val f = Path().apply { moveTo(c.x - 2 * k, c.y - r - 6 * k); lineTo(c.x + 2 * k, c.y - r - 6 * k); lineTo(c.x, c.y - r + 10 * k); close() }
            drawPath(f, SignalHi)
        }
    }
}


// ---------------------------------------------------------------- glass lens
@Composable
private fun GlassLens(playing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.shadow(6.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0x9E0E0F12), Color(0x9E0E0F12), Color(0x8C1E2126))))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val rr = w / 2f; val c = center
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent), c, rr), rr, c)
            val band = Brush.horizontalGradient(listOf(Color(0x47965BFF).copy(alpha = 0.28f), Color(0x6BE1E4EA), Color(0x4CC8CCD4), Color(0x6BE1E4EA), Color(0x3DFF9696)))
            // refraction crescents top and bottom
            drawArc(band, 200f, 140f, false, Offset(3f, 3f), Size(w - 6f, w - 6f), style = Stroke(w * 0.11f))
            drawArc(band, 20f, 140f, false, Offset(3f, 3f), Size(w - 6f, w - 6f), style = Stroke(w * 0.09f), alpha = 0.8f)
            drawCircle(Color.White.copy(alpha = 0.2f), rr - 0.5f, c, style = Stroke(1.2f))
            drawArc(Color.White.copy(alpha = 0.55f), 220f, 100f, false, Offset(1f, 1f), Size(w - 2f, w - 2f), style = Stroke(1.6f))
            drawCircle(Color(0x1F6EA0FF), rr, c, style = Stroke(0.8f))
        }
        IconCanvas(Modifier.size(28.dp)) { if (playing) pauseIcon(it) else playIcon(it) }
    }
}

// ---------------------------------------------------------------- background
@Composable
private fun SirenContourBackground(modifier: Modifier) {
    // ponytail: plain near-black with a faint top glow; the blurred contour WebP comes later
    Canvas(modifier) {
        drawRect(Brush.radialGradient(listOf(Color(0xFF101113), Color(0xFF040404)), Offset(size.width / 2f, 0f), size.height * 0.55f))
    }
}

// ---------------------------------------------------------------- icons
@Composable
private fun IconButtonCanvas(onClick: () -> Unit, glyph: Int = 22, draw: DrawScope.(Float) -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        IconCanvas(Modifier.size(glyph.dp), draw)
    }
}

/** Small round liquid-glass button used beside the Deck title (same language as the mini player). */
@Composable
private fun GlassIconButton(onClick: () -> Unit, draw: DrawScope.(Float) -> Unit) {
    Box(
        Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { IconCanvas(Modifier.size(20.dp), draw) }
}
@Composable
private fun IconCanvas(modifier: Modifier, draw: DrawScope.(Float) -> Unit) {
    Canvas(modifier) { draw(size.minDimension / 24f) }
}
private fun DrawScope.ico(path: Path, col: Color = Bone, fill: Boolean = false, u: Float) {
    val dx = (size.width - 24 * u) / 2f; val dy = (size.height - 24 * u) / 2f
    drawContext.canvas.save(); drawContext.canvas.translate(dx, dy)
    if (fill) drawPath(path, col) else drawPath(path, col, style = Stroke(1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawContext.canvas.restore()
}
private fun p(u: Float, vararg pts: Float, close: Boolean = false) = Path().apply {
    moveTo(pts[0] * u, pts[1] * u); var i = 2; while (i < pts.size) { lineTo(pts[i] * u, pts[i + 1] * u); i += 2 }; if (close) close()
}
@Composable
private fun MoreItem(label: String, on: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label.uppercase(), color = if (on) SignalHi else Paper, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold) },
        onClick = onClick,
    )
}
private fun DrawScope.dotsIcon(u: Float) { for (x in listOf(6f, 12f, 18f)) drawCircle(Paper, 1.6f * u, Offset((size.width - 24 * u) / 2f + x * u, size.height / 2f)) }
private fun DrawScope.diamondIcon(u: Float) = ico(p(u, 12f, 4f, 20f, 12f, 12f, 20f, 4f, 12f, close = true), Paper, u = u)
private fun DrawScope.menuIcon(u: Float) = ico(Path().apply { addPath(p(u, 3f, 6f, 21f, 6f)); addPath(p(u, 3f, 12f, 21f, 12f)); addPath(p(u, 3f, 18f, 21f, 18f)) }, Paper, u = u)
private fun DrawScope.prevIcon(u: Float) = ico(Path().apply { addPath(p(u, 6f, 5f, 8f, 5f, 8f, 19f, 6f, 19f, close = true)); addPath(p(u, 20f, 5f, 20f, 19f, 9f, 12f, close = true)) }, Bone, true, u)
private fun DrawScope.nextIcon(u: Float) = ico(Path().apply { addPath(p(u, 16f, 5f, 18f, 5f, 18f, 19f, 16f, 19f, close = true)); addPath(p(u, 4f, 5f, 4f, 19f, 15f, 12f, close = true)) }, Bone, true, u)
private fun DrawScope.playIcon(u: Float) = ico(p(u, 8f, 5f, 8f, 19f, 19f, 12f, close = true), Paper, true, u)
private fun DrawScope.pauseIcon(u: Float) = ico(Path().apply { addPath(p(u, 8f, 5f, 10.5f, 5f, 10.5f, 19f, 8f, 19f, close = true)); addPath(p(u, 13.5f, 5f, 16f, 5f, 16f, 19f, 13.5f, 19f, close = true)) }, Paper, true, u)
private fun DrawScope.queueIcon(u: Float) = ico(Path().apply { addPath(p(u, 3f, 6f, 16f, 6f)); addPath(p(u, 3f, 11f, 16f, 11f)); addPath(p(u, 3f, 16f, 11f, 16f)); addPath(p(u, 15f, 15f, 18f, 18f, 21f, 15f)); addPath(p(u, 18f, 12f, 18f, 18f)) }, u = u)
private fun DrawScope.shuffleIcon(u: Float, on: Boolean) = ico(Path().apply { addPath(p(u, 3f, 7f, 7f, 7f, 17f, 17f, 21f, 17f)); addPath(p(u, 3f, 17f, 7f, 17f, 17f, 7f, 21f, 7f)); addPath(p(u, 18f, 4f, 21f, 7f, 18f, 10f)); addPath(p(u, 18f, 14f, 21f, 17f, 18f, 20f)) }, if (on) SignalHi else Bone, u = u)
private fun DrawScope.repeatIcon(u: Float, on: Boolean) = ico(Path().apply { addPath(p(u, 4f, 11f, 4f, 9f, 7f, 6f, 19f, 6f)); addPath(p(u, 16f, 3f, 19f, 6f, 16f, 9f)); addPath(p(u, 20f, 13f, 20f, 15f, 17f, 18f, 5f, 18f)); addPath(p(u, 8f, 21f, 5f, 18f, 8f, 15f)) }, if (on) SignalHi else Bone, u = u)
private fun DrawScope.heartIcon(u: Float, on: Boolean) {
    val h = Path().apply {
        moveTo(12f * u, 20.5f * u); lineTo(4f * u, 12.6f * u)
        cubicTo(1f * u, 9f * u, 4f * u, 4.5f * u, 8f * u, 6f * u); cubicTo(10f * u, 6.6f * u, 11.4f * u, 8f * u, 12f * u, 9f * u)
        cubicTo(12.6f * u, 8f * u, 14f * u, 6.6f * u, 16f * u, 6f * u); cubicTo(20f * u, 4.5f * u, 23f * u, 9f * u, 20f * u, 12.6f * u); close()
    }
    ico(h, if (on) Signal else Bone, on, u)
}

/** Speaker (cone + waves) or headphones (band + cups + waves), drawn to match the Deck's muted labels. */
@Composable
private fun OutputIcon(speaker: Boolean, modifier: Modifier, muted: Boolean = false) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val bar = (w * 0.07f).coerceAtLeast(1.2f)
        fun wave(x0: Float, heights: List<Float>) = heights.forEachIndexed { i, f ->
            val x = x0 + i * bar * 2f
            drawLine(Mute, Offset(x, h / 2f - h * f / 2f), Offset(x, h / 2f + h * f / 2f), bar, StrokeCap.Round)
        }
        if (speaker) {
            val box = Path().apply { moveTo(0f, h * 0.36f); lineTo(w * 0.16f, h * 0.36f); lineTo(w * 0.42f, h * 0.08f); lineTo(w * 0.42f, h * 0.92f); lineTo(w * 0.16f, h * 0.64f); lineTo(0f, h * 0.64f); close() }
            drawPath(box, Mute)
            wave(w * 0.56f, listOf(0.35f, 0.65f, 0.45f, 0.85f))
        } else {
            val stroke = Stroke(bar * 1.3f, cap = StrokeCap.Round)
            drawArc(Mute, 180f, 180f, false, Offset(w * 0.08f, h * 0.04f), Size(w * 0.84f, h * 1.1f), style = stroke)
            drawRoundRect(Mute, Offset(0f, h * 0.5f), Size(w * 0.16f, h * 0.48f), androidx.compose.ui.geometry.CornerRadius(bar, bar))
            drawRoundRect(Mute, Offset(w * 0.84f, h * 0.5f), Size(w * 0.16f, h * 0.48f), androidx.compose.ui.geometry.CornerRadius(bar, bar))
            wave(w * 0.30f, listOf(0.25f, 0.5f, 0.8f, 0.5f, 0.3f))
        }
        // muted: a red slash across the glyph
        if (muted) drawLine(SignalHi, Offset(0f, h), Offset(w, 0f), bar * 1.4f, StrokeCap.Round)
    }
}

/** Small filled round action (Apple Music style): 28 dp soft-white disc, 16 dp glyph. */
@Composable
private fun RoundAction(onClick: () -> Unit, draw: DrawScope.(Float) -> Unit) {
    Box(
        Modifier.size(28.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { IconCanvas(Modifier.size(16.dp), draw) }
}

/** The red label as a real button: a concave dish like an iPod centre key; pressed = sinks a little deeper. */
@Composable
private fun PhysicalPlayButton(playing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val depth by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0f else 1f, label = "btnDepth")
    Box(
        modifier
            .graphicsLayer { scaleX = 0.97f + 0.03f * depth; scaleY = scaleX }
            .clip(CircleShape)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .drawBehind {
                val r = size.minDimension / 2f; val c = center
                val sink = 1f - depth   // 0 = resting, 1 = pressed deeper
                // concave dish (iPod centre key): dark where the upper-left lip shades it, lit toward lower-right
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFF3A3B3F), Color(0xFF232427), Color(0xFF111113)),   // dark charcoal dish
                        center = Offset(c.x + r * (0.30f + 0.1f * sink), c.y + r * (0.35f + 0.1f * sink)),
                        radius = r * 1.45f,
                    ),
                    r * 0.94f, c,
                )
                // inner shadow along the top edge (the dish wall), stronger when pressed
                drawCircle(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f + 0.2f * sink), Color.Transparent), startY = c.y - r, endY = c.y),
                    r * 0.94f, c,
                )
                // rim bevel: dark upper-left lip, light lower-right lip
                drawCircle(Brush.linearGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.White.copy(alpha = 0.28f)), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)), r * 0.94f, c, style = Stroke(2.dp.toPx()))
            },
        contentAlignment = Alignment.Center,
    ) { IconCanvas(Modifier.size(36.dp).graphicsLayer { translationY = (1f - depth) * 1.5f }) { if (playing) pauseIcon(it) else playIcon(it) } }
}

/** Thin music-volume slider (drag or tap); polls the system level so hardware keys are reflected too. */
@Composable
private fun VolumeSlider(vol: SirenVolume, onChanged: () -> Unit, modifier: Modifier) {
    var level by remember { mutableFloatStateOf(vol.level()) }
    LaunchedEffect(vol) { while (true) { level = vol.level(); delay(800) } }
    fun set(x: Float, w: Float) {
        level = (x / w).coerceIn(0f, 1f)
        vol.setLevel(level)
        onChanged()
    }
    Canvas(
        modifier
            .pointerInput(vol) { detectTapGestures { o -> set(o.x, size.width.toFloat()) } }
            .pointerInput(vol) { detectHorizontalDragGestures { ch, _ -> ch.consume(); set(ch.position.x, size.width.toFloat()) } },
    ) {
        val y = size.height / 2f
        val x = size.width * level
        drawLine(Color.White.copy(alpha = 0.18f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round)
        drawLine(Mute, Offset(0f, y), Offset(x, y), 2.dp.toPx(), StrokeCap.Round)
        drawCircle(Paper, 5.dp.toPx(), Offset(x, y))
    }
}