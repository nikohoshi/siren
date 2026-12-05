package com.metrolist.shared.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.ui.haptics.HapticEvent
import com.metrolist.shared.ui.haptics.rememberMetrolistHaptics
import com.metrolist.shared.viewmodels.PlayerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

// Siren v2 "Deck": cover carousel over a donut click wheel. Turn the wheel = browse the queue,
// hold then turn = scrub, drag the top knob = volume, the red centre = play/pause, the corner
// button swaps the wheel for lyrics. Spec: siren/preview-v2-deck.html.

private val Signal = Color(0xFFC1121F)
private val SignalHi = Color(0xFFFF5A60)
private val Paper = Color(0xFFF3F2EE)
private val Mute = Color(0xFFA3A7AD)
private val Bone = Color(0xFFC9C8C3)
private val CtlOff = Color(0xFF8D9096)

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
    var frameSec by remember { mutableFloatStateOf(0f) }      // drives the waveform motion
    LaunchedEffect(Unit) {
        while (true) { withFrameMillis { t -> frameSec = t / 1000f; if (mode != WheelMode.SCRUB && mode != WheelMode.SEEK) posMs = viewModel.currentPositionMs() } }
    }
    val dur = uiState.duration.coerceAtLeast(1L)
    val shownMs = if (mode == WheelMode.SCRUB || mode == WheelMode.SEEK) localMs.toLong() else posMs
    val progress = (shownMs.toFloat() / dur).coerceIn(0f, 1f)

    // lyrics panel + wheel volume
    val click = LocalSirenClickSound.current
    val vol = LocalSirenVolume.current
    var lyricsOn by remember { mutableStateOf(com.metrolist.shared.settings.Settings.shared.showLyricsOnPlayer) }
    var hintOverride by remember { mutableStateOf<String?>(null) }
    var lastVolStep by remember { mutableIntStateOf(-1) }
    var volume by remember { mutableFloatStateOf(vol.level()) }
    LaunchedEffect(Unit) { while (true) { volume = vol.level(); delay(500) } }
    val lyricPositionMs = posMs + uiState.lyricsOffsetMs
    val lyricLines = remember(uiState.lyrics) {
        uiState.lyrics.filter { it.text.isNotBlank() && !it.isBackground }
    }
    val activeLyric = remember(lyricLines, lyricPositionMs) {
        lyricLines.indexOfLast { it.time <= lyricPositionMs }.coerceAtLeast(0)
    }
    LaunchedEffect(lyricsOn, uiState.currentSong?.id) {
        if (lyricsOn) uiState.currentSong?.let(viewModel::loadLyrics)
    }
    LaunchedEffect(hintOverride) {
        if (hintOverride != null) { delay(1200); hintOverride = null }
    }

    Box(modifier.fillMaxSize().background(Color(0xFF040404))) {
        SirenContourBackground(Modifier.fillMaxSize())
        Column(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.statusBars).only(WindowInsetsSides.Top))
                .navigationBarsPadding().padding(horizontal = 11.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ---- GBA-style glass bezel: album-art screen on top, labels + waveform + controls on the black bezel
            val cardShape = RoundedCornerShape(22.dp)
            val cardMod = if (lyricsOn) Modifier.height(430.dp) else Modifier.weight(1f)
            Column(
                Modifier.padding(top = 6.dp).fillMaxWidth().then(cardMod)
                    .shadow(14.dp, cardShape, ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(cardShape)
                    .background(Color(0xFF07080A))
                    .background(Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.07f), 0.40f to Color.White.copy(alpha = 0.02f),
                        0.75f to Color.White.copy(alpha = 0.01f), 1f to Color.White.copy(alpha = 0.035f),
                    ))
                    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.06f))), cardShape)
                    .padding(10.dp),
            ) {
                // screen: album art on top, caption band inside the same screen (art never covered)
                Box(
                    Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF050506))
                        .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(14.dp))
                        .drawWithContent {
                            drawContent()
                            // recessed screen: the bezel casts a shadow inward, the bottom lip catches light
                            drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.70f), 0.09f to Color.Transparent))
                            drawRect(
                                Brush.horizontalGradient(
                                    0f to Color.Black.copy(alpha = 0.45f), 0.07f to Color.Transparent,
                                    0.93f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f),
                                ),
                            )
                            drawRect(Brush.verticalGradient(0.93f to Color.Transparent, 1f to Color.White.copy(alpha = 0.07f)))
                        },
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            DeckCarousel(
                                queue = queue, sel = sel, extra = browseFrac.value,
                                onSelect = { i -> if (i in queue.indices) { sel = i; viewModel.uiState.value.queueEntryKeys.getOrNull(i)?.let(viewModel::playQueueEntry) } },
                                modifier = Modifier.fillMaxSize().padding(top = 8.dp),
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .background(Brush.verticalGradient(0f to Color.Transparent, 0.32f to Color.Black.copy(alpha = 0.86f), 1f to Color.Black))
                                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    shown?.title ?: "", color = Paper, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 2f), 8f)),
                                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                                )
                                Text(
                                    shown?.artists ?: "", color = Color(0xFFE4E2DD), fontSize = 14.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 2f), 8f)),
                                    modifier = Modifier.padding(top = 3.dp).basicMarquee(iterations = Int.MAX_VALUE),
                                )
                            }
                            Box(
                                Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).clickable { viewModel.toggleLike() },
                                contentAlignment = Alignment.Center,
                            ) { IconCanvas(Modifier.size(20.dp)) { heartIcon(it, uiState.isLiked) } }
                        }
                    }
                }
                // waveform seek on the bezel; time stays static at the right
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 2.dp).height(46.dp)
                        .pointerInput(dur) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                mode = WheelMode.SEEK; haptics.perform(HapticEvent.DRAG_START)
                                localMs = (down.position.x / size.width).coerceIn(0f, 1f) * dur
                                while (true) {
                                    val c = awaitPointerEvent().changes.firstOrNull() ?: break
                                    if (!c.pressed) break
                                    localMs = (c.position.x / size.width).coerceIn(0f, 1f) * dur
                                    c.consume()
                                }
                                viewModel.seekToPosition(localMs.toLong()); posMs = localMs.toLong(); mode = WheelMode.NONE
                            }
                        },
                ) {
                    WaveLine(progress, if (isPlaying) frameSec else 0f, Modifier.fillMaxSize())
                }
                // repeat · shuffle · dropdown ....... elapsed time
                Row(
                    Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CtlIcon({ viewModel.toggleRepeat() }) { repeatIcon(it, uiState.repeatMode != 0) }
                    CtlIcon({ viewModel.toggleShuffle() }) { diceIcon(it, uiState.isShuffleOn) }
                    Box {
                        var more by remember { mutableStateOf(false) }
                        CtlIcon({ more = true }) { chevronDownIcon(it) }
                        DropdownMenu(expanded = more, onDismissRequest = { more = false }, containerColor = Color(0xFF0D0E10),
                            shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(alpha = 0.12f))) {
                            MoreItem("Queue", false) { more = false; onOpenQueue() }
                            MoreItem("More", false) { more = false; onOpenMenu() }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(fmt(shownMs), color = Color(0xFFE4E2DD), fontSize = 12.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(end = 6.dp))
                }
            }
            val hint = hintOverride ?: when {
                mode == WheelMode.SEEK || mode == WheelMode.SCRUB -> "${fmt(shownMs)} / ${fmt(dur)}"
                sel != cur -> "TAP \u25B6 TO PLAY"
                else -> ""
            }
            if (!lyricsOn) {
                Text(hint, color = SignalHi, fontSize = 10.sp, letterSpacing = 2.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 6.dp).height(20.dp))
                Spacer(Modifier.height(6.dp))

                // ---- donut click wheel; the red centre is the play button, the top knob is volume
                Box(Modifier.size(340.dp)) {
                    SirenWheel(
                        progress = progress,
                        labelTurnDeg = (shownMs / 1000f * 25f) % 360f,
                        volume = volume,
                        onVolume = { v ->
                            volume = v
                            vol.setLevel(v)
                            val st = (v * 20f).roundToInt()
                            if (st != lastVolStep) { lastVolStep = st; haptics.perform(HapticEvent.DRAG_SNAP) }
                            hintOverride = "Volume ${(v * 100f).roundToInt()}%"
                        },
                        onDown = { mode = WheelMode.NONE },
                        onHold = { mode = WheelMode.SCRUB; localMs = posMs.toFloat(); haptics.perform(HapticEvent.LONG_PRESS) },
                        onTurn = { dd, ticks ->
                            if (mode == WheelMode.SCRUB) {
                                localMs = (localMs + dd / 12f * 1000f).coerceIn(0f, dur.toFloat())
                                repeat(ticks) { haptics.perform(HapticEvent.SEGMENT_TICK); click(false) }
                            }
                        },
                        onSongStep = { s ->
                            if (mode != WheelMode.SCRUB && queue.isNotEmpty()) {
                                mode = WheelMode.BROWSE
                                sel = (sel + s + queue.size) % queue.size
                                lastBrowse++
                                haptics.perform(HapticEvent.DRAG_SNAP)
                                click(true)
                            }
                        },
                        onBrowseFrac = { f -> scope.launch { browseFrac.snapTo(f) } },
                        onUp = {
                            scope.launch { browseFrac.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) }
                            if (mode == WheelMode.SCRUB || mode == WheelMode.SEEK) { viewModel.seekToPosition(localMs.toLong()); posMs = localMs.toLong() }
                            mode = WheelMode.NONE
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        Modifier.align(Alignment.Center).size(118.dp).clip(CircleShape).clickable {
                            if (sel != cur) viewModel.uiState.value.queueEntryKeys.getOrNull(sel)?.let(viewModel::playQueueEntry)
                            else viewModel.togglePlayPause()
                            haptics.perform(HapticEvent.PRESS)
                        },
                        contentAlignment = Alignment.Center,
                    ) { IconCanvas(Modifier.size(38.dp)) { if (isPlaying && sel == cur) pauseIcon(it) else playIcon(it) } }
                }
                Spacer(Modifier.height(4.dp))
            } else {
                Spacer(Modifier.height(4.dp))
                DeckLyrics(
                    lines = lyricLines,
                    active = activeLyric,
                    loading = uiState.isLyricsLoading,
                    onSeek = { t -> viewModel.seekToPosition(t); posMs = t },
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 7.dp, vertical = 4.dp),
                )
                Spacer(Modifier.height(54.dp))
            }
        }
        // lyrics toggle, bottom right, like the preview .lyb button
        Box(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 18.dp, bottom = 22.dp)
                .size(48.dp).shadow(10.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(CircleShape).background(Color(0xFF020203))
                .clickable {
                    lyricsOn = !lyricsOn
                    com.metrolist.shared.settings.Settings.shared.showLyricsOnPlayer = lyricsOn
                    if (lyricsOn) uiState.currentSong?.let(viewModel::loadLyrics)
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(42.dp).clip(CircleShape)
                    .background(
                        if (lyricsOn) Brush.radialGradient(0f to Color(0xFF8F141E), 0.62f to Color(0xFF6A0B12), 1f to Color(0xFF43070C))
                        else Brush.radialGradient(0f to Color(0xFF141517), 0.58f to Color(0xFF070708), 1f to Color(0xFF020203))
                    )
                    .border(0.5.dp, Color.White.copy(alpha = 0.10f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    drawArc(Color.White.copy(alpha = 0.12f), 200f, 110f, false, Offset(2f, 2f), Size(w - 4f, w - 4f), style = Stroke(1.2.dp.toPx()))
                    drawArc(Color.Black.copy(alpha = 0.45f), 20f, 110f, false, Offset(2f, 2f), Size(w - 4f, w - 4f), style = Stroke(1.2.dp.toPx()))
                }
                IconCanvas(Modifier.size(20.dp)) { lyricsIcon(it, lyricsOn) }
            }
        }
    }
}

private fun fmt(ms: Long): String { val s = ms / 1000; return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }

// ---------------------------------------------------------------- lyrics panel
@Composable
private fun DeckLyrics(
    lines: List<LyricsEntry>,
    active: Int,
    loading: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier,
) {
    val state = rememberLazyListState()
    var viewportH by remember { mutableIntStateOf(0) }
    val centrePad = androidx.compose.ui.platform.LocalDensity.current.run {
        (viewportH / 2).toDp() - 22.dp
    }.coerceAtLeast(0.dp)

    LaunchedEffect(active, lines.size, viewportH) {
        if (lines.isNotEmpty() && viewportH > 0) {
            val target = active.coerceIn(0, lines.lastIndex)
            state.animateScrollToItem(target)
        }
    }

    Box(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0f to Color.Transparent, 0.2f to Color.Black, 0.8f to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        if (lines.isEmpty()) {
            Text(
                if (loading) "Loading lyrics…" else "No lyrics",
                color = Mute, fontSize = 13.sp, letterSpacing = 1.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            LazyColumn(
                state = state,
                modifier = Modifier.fillMaxSize().onSizeChanged { viewportH = it.height },
                contentPadding = PaddingValues(vertical = centrePad),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(lines) { i, line ->
                    Text(
                        line.text,
                        color = if (i == active) Paper else Color(0xFF4B4F55),
                        fontSize = 20.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp).clickable { onSeek(line.time) },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- carousel
@Composable
private fun DeckCarousel(queue: List<PlayerViewModel.QueueItemUiModel>, sel: Int, extra: Float, onSelect: (Int) -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val pos = remember { Animatable(sel.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(sel) { if (!dragging) pos.animateTo(sel.toFloat(), spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) }
    val grey = remember { ColorMatrix().apply { setToSaturation(0f) } }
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
                Modifier.size(204.dp)
                    .graphicsLayer {
                        translationX = x.dp.toPx(); rotationY = ry; cameraDistance = 12f * density
                        scaleX = sc; scaleY = sc; alpha = if (a > 2.6f) 0f else 1f
                    }
                    .clickable(interactionSource = null, indication = null) { if (k != 0) onSelect(i) },
            ) {
                AsyncImage(
                    model = item.thumbnail, contentDescription = item.title, contentScale = ContentScale.Crop,
                    colorFilter = if (k == 0) null else ColorFilter.colorMatrix(grey),
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp))
                        .drawWithContent { drawContent(); if (k != 0) drawRect(Color.Black.copy(alpha = 0.38f)) },
                )
                // floor reflection
                AsyncImage(
                    model = item.thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
                    colorFilter = if (k == 0) null else ColorFilter.colorMatrix(grey),
                    modifier = Modifier.fillMaxSize().offset(y = 206.dp)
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

// ---------------------------------------------------------------- donut click wheel
@Composable
private fun SirenWheel(
    progress: Float,
    labelTurnDeg: Float,
    volume: Float,
    onVolume: (Float) -> Unit,
    onDown: () -> Unit,
    onHold: () -> Unit,
    onTurn: (Float, Int) -> Unit,
    onSongStep: (Int) -> Unit,
    onBrowseFrac: (Float) -> Unit,
    onUp: () -> Unit,
    modifier: Modifier,
) {
    var spin by remember { mutableFloatStateOf(0f) }
    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val c = Offset(size.width / 2f, size.height / 2f)
                val unit = 300.dp.toPx() / 260f
                val ro = 124f * unit
                fun ang(p: Offset) = (atan2(p.y - c.y, p.x - c.x) * 180f / PI).toFloat()
                val dist = hypot(down.position.x - c.x, down.position.y - c.y)
                // volume band: outside the wheel body, under the top arc
                if (dist > ro + 4f * unit) {
                    if (dist <= 153f * unit) {
                        fun volAt(a: Float): Float = when {
                            a > 90f || a < -165f -> 0f
                            a > -15f -> 1f
                            else -> ((a + 155f) / 130f).coerceIn(0f, 1f)
                        }
                        onVolume(volAt(ang(down.position)))
                        while (true) {
                            val ev = awaitPointerEvent(); val ch = ev.changes.firstOrNull() ?: break
                            if (!ch.pressed) break
                            ch.consume()
                            onVolume(volAt(ang(ch.position)))
                        }
                    }
                    return@awaitEachGesture
                }
                if (dist < 54f * unit) return@awaitEachGesture           // centre button = play
                onDown()
                var last = ang(down.position); var moved = 0f; var acc = 0f; var bacc = 0f
                val t0 = down.uptimeMillis; var held = false
                while (true) {
                    val ev = awaitPointerEvent(); val ch = ev.changes.first()
                    if (!ch.pressed) break
                    if (!held && moved < 4f && ch.uptimeMillis - t0 > 380) { held = true; onHold() }
                    if (ch.positionChange() == Offset.Zero) continue
                    ch.consume()
                    val a = ang(ch.position)
                    var dd = a - last; if (dd > 180f) dd -= 360f; if (dd < -180f) dd += 360f
                    last = a; moved += abs(dd); spin += dd
                    if (held) {
                        acc += dd; var ticks = 0
                        while (abs(acc) >= 7.5f) { acc -= sign(acc) * 7.5f; ticks++ }
                        onTurn(dd, ticks)
                    } else {
                        bacc += dd
                        while (abs(bacc) >= 30f) { val s = sign(bacc).toInt(); bacc -= s * 30f; onSongStep(s) }
                        onBrowseFrac(bacc / 30f)
                    }
                }
                onUp()
            }
        },
    ) {
        val k = 300.dp.toPx() / 260f
        val c = center
        val ro = 124f * k
        val rb = 116f * k
        val btn = 50f * k
        val lipIn = Brush.linearGradient(listOf(Color.Black, Color(0xFF050506), Color(0xFF232427)))
        val lipOut = Brush.linearGradient(listOf(Color.Black, Color(0xFF0B0B0D), Color(0xFF2A2B2F)))

        // sunken channel round the donut
        drawCircle(Color.Black, ro, c)
        drawCircle(lipOut, ro - 0.8f * k, c, style = Stroke(1.6f * k))
        drawCircle(Brush.linearGradient(listOf(Color.Black, Color(0xFF050506))), rb + 3f * k, c, style = Stroke(6f * k))
        // shadow the donut casts into the channel
        drawCircle(Color.Black.copy(alpha = 0.55f), rb + 4f * k, c + Offset(0f, 9f * k))
        // raised torus body
        drawCircle(
            Brush.radialGradient(
                0.45f to Color(0xFF010101), 0.56f to Color(0xFF050506),
                0.72f to Color(0xFF0D0E10), 0.86f to Color(0xFF060607),
                0.95f to Color(0xFF020203), 1f to Color.Black,
                center = c, radius = rb,
            ),
            rb, c,
        )
        // light on the crest, shade on its far side
        drawCircle(
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.11f), Color.White.copy(alpha = 0.015f), Color.Transparent, Color.Black.copy(alpha = 0.55f))),
            rb * 0.72f, c, style = Stroke(26f * k),
        )
        drawCircle(lipIn, rb - 0.7f * k, c, style = Stroke(1.4f * k))
        // small dimple that turns with the wheel (initial donut look)
        rotate(labelTurnDeg + spin, c) {
            drawCircle(Color.Black, 2.6f * k, c + Offset(0f, -82f * k))
            drawCircle(Color.White.copy(alpha = 0.14f), 2.6f * k, c + Offset(-0.6f * k, -83.4f * k), style = Stroke(0.6f * k))
        }
        // occlusion + recess round the centre button
        drawCircle(Brush.radialGradient(0.8f to Color.Black, 1f to Color.Transparent, center = c, radius = 74f * k), 74f * k, c)
        drawCircle(lipIn, 55f * k, c, style = Stroke(4f * k))
        drawCircle(Color(0xFF020202), 54f * k, c)
        // red centre button
        drawCircle(Brush.linearGradient(listOf(Color(0xFF8A0F18), Color(0xFFA5131E))), btn, c)
        drawCircle(Brush.radialGradient(0.7f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f), center = c, radius = btn), btn, c)
        drawCircle(Color.White.copy(alpha = 0.10f), btn - 0.6f * k, c, style = Stroke(1.2f * k))

        // volume knob on the top arc
        val va = (-155f + volume.coerceIn(0f, 1f) * 130f) * PI.toFloat() / 180f
        val vr = ro + 14f * k
        val knob = Offset(c.x + vr * cos(va), c.y + vr * sin(va))
        drawCircle(Color.Black.copy(alpha = 0.45f), 12f * k, knob + Offset(0f, 4f * k))
        drawCircle(Color.Black.copy(alpha = 0.8f), 8f * k, knob + Offset(0f, 3f * k))
        drawCircle(Color(0xFF020203), 10f * k, knob)
        drawCircle(Brush.radialGradient(0f to Color(0xFF1D1E21), 0.6f to Color(0xFF0A0A0B), 1f to Color(0xFF030304), center = knob, radius = 8f * k), 8f * k, knob)
        drawCircle(Color.White.copy(alpha = 0.13f), 7.5f * k, knob, style = Stroke(1f * k))
        drawArc(Color.White.copy(alpha = 0.10f), 200f, 110f, false, topLeft = knob - Offset(7f * k, 7f * k), size = Size(14f * k, 14f * k), style = Stroke(1.1f * k))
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
        // dark top fade: the punch-hole area blends into black instead of glowing
        drawRect(Brush.verticalGradient(0f to Color(0xFF000000), 0.18f to Color(0xFF030304), 1f to Color(0xFF040404)))
    }
}

// ---------------------------------------------------------------- icons
@Composable
private fun IconButtonCanvas(onClick: () -> Unit, glyph: Int = 22, draw: DrawScope.(Float) -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        IconCanvas(Modifier.size(glyph.dp), draw)
    }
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
private fun DrawScope.diamondIcon(u: Float) = ico(p(u, 12f, 4f, 20f, 12f, 12f, 20f, 4f, 12f, close = true), Paper, u = u)
private fun DrawScope.menuIcon(u: Float) = ico(Path().apply { addPath(p(u, 3f, 6f, 21f, 6f)); addPath(p(u, 3f, 12f, 21f, 12f)); addPath(p(u, 3f, 18f, 21f, 18f)) }, Paper, u = u)
private fun DrawScope.prevIcon(u: Float) = ico(Path().apply { addPath(p(u, 6f, 5f, 8f, 5f, 8f, 19f, 6f, 19f, close = true)); addPath(p(u, 20f, 5f, 20f, 19f, 9f, 12f, close = true)) }, Bone, true, u)
private fun DrawScope.nextIcon(u: Float) = ico(Path().apply { addPath(p(u, 16f, 5f, 18f, 5f, 18f, 19f, 16f, 19f, close = true)); addPath(p(u, 4f, 5f, 4f, 19f, 15f, 12f, close = true)) }, Bone, true, u)
private fun DrawScope.playIcon(u: Float) = ico(p(u, 8f, 5f, 8f, 19f, 19f, 12f, close = true), Paper, true, u)
private fun DrawScope.pauseIcon(u: Float) = ico(Path().apply { addPath(p(u, 8f, 5f, 10.5f, 5f, 10.5f, 19f, 8f, 19f, close = true)); addPath(p(u, 13.5f, 5f, 16f, 5f, 16f, 19f, 13.5f, 19f, close = true)) }, Paper, true, u)
private fun DrawScope.queueIcon(u: Float) = ico(Path().apply { addPath(p(u, 3f, 6f, 16f, 6f)); addPath(p(u, 3f, 11f, 16f, 11f)); addPath(p(u, 3f, 16f, 11f, 16f)); addPath(p(u, 15f, 15f, 18f, 18f, 21f, 15f)); addPath(p(u, 18f, 12f, 18f, 18f)) }, u = u)
private fun DrawScope.shuffleIcon(u: Float, on: Boolean) = ico(Path().apply { addPath(p(u, 3f, 7f, 7f, 7f, 17f, 17f, 21f, 17f)); addPath(p(u, 3f, 17f, 7f, 17f, 17f, 7f, 21f, 7f)); addPath(p(u, 18f, 4f, 21f, 7f, 18f, 10f)); addPath(p(u, 18f, 14f, 21f, 17f, 18f, 20f)) }, if (on) SignalHi else Bone, u = u)
private fun DrawScope.repeatIcon(u: Float, on: Boolean) = ico(Path().apply { addPath(p(u, 4f, 11f, 4f, 9f, 7f, 6f, 19f, 6f)); addPath(p(u, 16f, 3f, 19f, 6f, 16f, 9f)); addPath(p(u, 20f, 13f, 20f, 15f, 17f, 18f, 5f, 18f)); addPath(p(u, 8f, 21f, 5f, 18f, 8f, 15f)) }, if (on) Signal else CtlOff, u = u)
private fun DrawScope.diceIcon(u: Float, on: Boolean) {
    val col = if (on) Signal else CtlOff
    ico(Path().apply { addRoundRect(RoundRect(3.5f * u, 3.5f * u, 20.5f * u, 20.5f * u, CornerRadius(4f * u))) }, col, u = u)
    ico(Path().apply { for ((x, y) in listOf(8.5f to 8.5f, 15.5f to 8.5f, 12f to 12f, 8.5f to 15.5f, 15.5f to 15.5f)) addOval(Rect(Offset(x * u, y * u), 1.4f * u)) }, col, true, u)
}
private fun DrawScope.dotsIcon(u: Float) = ico(Path().apply { for (x in listOf(5.5f, 12f, 18.5f)) addOval(Rect(Offset(x * u, 12f * u), 1.8f * u)) }, CtlOff, true, u)
private fun DrawScope.chevronDownIcon(u: Float) = ico(Path().apply { addPath(p(u, 5f, 9f, 12f, 16f, 19f, 9f)) }, CtlOff, u = u)
private fun DrawScope.lyricsIcon(u: Float, on: Boolean) {
    val col = if (on) Paper else Color(0xFFC8C8C3)
    ico(Path().apply { addPath(p(u, 4f, 5f, 20f, 5f, 20f, 16f, 10f, 16f, 5.5f, 19.5f, 5.5f, 16f, 4f, 16f, close = true)); addPath(p(u, 8f, 9f, 16f, 9f)); addPath(p(u, 8f, 12.2f, 13f, 12.2f)) }, col, u = u)
}

@Composable
private fun CtlIcon(onClick: () -> Unit, draw: DrawScope.(Float) -> Unit) {
    Box(Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        IconCanvas(Modifier.size(20.dp), draw)
    }
}

// ---------------------------------------------------------------- waveform seek (preview v2 drawBars)
@Composable
private fun WaveLine(progress: Float, t: Float, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val cy = size.height / 2f; val px = progress * w; val step = 2f * density; val k0 = density
        fun wave(x: Float, ph: Float, k: Float): Float {
            val d = (x - px) / (w * 0.13f); val env = exp(-d * d); val u = x / w * PI.toFloat() * 2f
            val calm = 2.2f * sin(u * 5 + ph + t * 1.6f) + 1.4f * sin(u * 11 - ph * 1.3f + t * 2.3f)
            val pulse = env * (15f * sin(u * 9 + ph + t * 4.2f) + 6f * sin(u * 17 - t * 5.1f + ph)) * (0.85f + 0.15f * sin(t * 3 + ph))
            return cy + k * k0 * (calm + pulse)
        }
        fun line(ph: Float, k: Float, sw: Float, a: Float) {
            val path = Path(); var x = 0f
            while (x <= w) { val y = wave(x, ph, k); if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y); x += step }
            clipRect(0f, 0f, px, size.height) { drawPath(path, Paper.copy(alpha = a), style = Stroke(sw * density, join = StrokeJoin.Round)) }
            clipRect(px, 0f, w, size.height) { drawPath(path, Paper.copy(alpha = a * 0.3f), style = Stroke(sw * density, join = StrokeJoin.Round)) }
        }
        line(1.7f, -0.8f, 1.3f, 0.55f)   // back line, softer
        line(0f, 1f, 1.7f, 1f)           // front line
    }
}
private fun DrawScope.heartIcon(u: Float, on: Boolean) {
    val h = Path().apply {
        moveTo(12f * u, 20.5f * u); lineTo(4f * u, 12.6f * u)
        cubicTo(1f * u, 9f * u, 4f * u, 4.5f * u, 8f * u, 6f * u); cubicTo(10f * u, 6.6f * u, 11.4f * u, 8f * u, 12f * u, 9f * u)
        cubicTo(12.6f * u, 8f * u, 14f * u, 6.6f * u, 16f * u, 6f * u); cubicTo(20f * u, 4.5f * u, 23f * u, 9f * u, 20f * u, 12.6f * u); close()
    }
    ico(h, if (on) Signal else Bone, on, u)
}
