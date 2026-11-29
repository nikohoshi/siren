package com.metrolist.shared.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.graphicsLayer
import com.metrolist.shared.ui.siren.theme.sirenLiquidGlass
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.ui.icons.MetrolistIcons

// Siren Library chrome (spec: user's annotated screenshots, 2026-11-27):
// chips live in the app top bar, Songs/Playlists each get one rounded menu bar, playlists are stacked-cover rows.

private val BarBg = Color(0xFF16181B)
private val Bone = Color(0xFFF3F2EE)
private val Mute = Color(0xFFA3A7AD)

/** Shared between the Library screen and the app top bar, which draws the chips. */
object SirenLibraryState {
    var filter by mutableStateOf<LibraryFilter?>(LibraryFilter.PLAYLISTS)
    var onFilter: (LibraryFilter?) -> Unit = {}
    var explore by mutableStateOf(false)
    /** Explore lattice on screen: the app shell then drops its edge fade so the lattice is full-bleed. */
    val exploreOpen: Boolean get() = explore && filter == LibraryFilter.TRACKS
    /** Explore "surprise me" counter, bumped by the shuffle circle. */
    var surprise by mutableStateOf(0)
    var onSearch: () -> Unit = {}
    var searchOpen by mutableStateOf(false)
    /** Playlists actions, published by the Library screen for the top-bar icons. */
    var autos by mutableStateOf<List<LibraryAutoPlaylist>>(emptyList())
    var onAuto: (String) -> Unit = {}
    var onAdd: (() -> Unit)? = null
}

/** One button language: no containers. Text tabs (active = bright + bold) and plain icons, 40 dp touch targets. */
@Composable
fun SirenGlassPill(label: String, on: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 16.sp,
            color = if (on) Color(0xFFF3F2EE) else Mute,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
            // soft drop shadow keeps container-less labels readable over busy art
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.75f), Offset(0f, 2f), 10f)),
        )
    }
}

@Composable
fun SirenGlassCircle(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(40.dp).sirenIconShadow().clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}

/** Soft dark halo behind a plain icon (the "drop shadow" for container-less icons). */
fun Modifier.sirenIconShadow(): Modifier = this.drawBehind {
    drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent), center, size.minDimension * 0.55f), size.minDimension * 0.55f)
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) = SirenGlassPill(label, on, onClick)

/**
 * The whole Library toolbar in one row: Songs | Playlists ........ [view] [action].
 * Songs: view = Explore <-> list; action = shuffle (Explore) or search (list). Playlists: no extra buttons here.
 */
@Composable
fun SirenLibraryTopChips() {
    Row(Modifier.fillMaxWidth().padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Chip("Songs", SirenLibraryState.filter != LibraryFilter.PLAYLISTS) { SirenLibraryState.onFilter(LibraryFilter.TRACKS) }
        Chip("Playlists", SirenLibraryState.filter == LibraryFilter.PLAYLISTS) { SirenLibraryState.explore = false; SirenLibraryState.onFilter(LibraryFilter.PLAYLISTS) }
        Spacer(Modifier.weight(1f))
        if (SirenLibraryState.filter == LibraryFilter.TRACKS) {
            val explore = SirenLibraryState.explore
            SirenGlassCircle({ SirenLibraryState.explore = !explore }) {
                if (explore) Icon(MetrolistIcons.AutoMirrored.Filled.List, contentDescription = "List", tint = Bone, modifier = Modifier.size(20.dp))
                else CompassIcon(Modifier.size(20.dp))
            }
            if (explore) {
                SirenGlassCircle({ SirenLibraryState.surprise++ }) {
                    Icon(MetrolistIcons.Outlined.Shuffle, contentDescription = "Surprise me", tint = Bone, modifier = Modifier.size(20.dp))
                }
            } else {
                SirenGlassCircle({ SirenLibraryState.onSearch() }) {
                    Icon(if (SirenLibraryState.searchOpen) MetrolistIcons.Default.Close else MetrolistIcons.Default.Search, contentDescription = "Search", tint = Bone, modifier = Modifier.size(20.dp))
                }
            }
        } else if (SirenLibraryState.filter == LibraryFilter.PLAYLISTS) {
            // Playlists actions as icons in the same row: filter menu, Top 100, new playlist
            val autos = SirenLibraryState.autos
            Box {
                var open by remember { mutableStateOf(false) }
                SirenGlassCircle({ open = true }) { FilterIcon(Modifier.size(18.dp)) }
                androidx.compose.material3.DropdownMenu(
                    expanded = open,
                    onDismissRequest = { open = false },
                    containerColor = Color(0xE60A0A0A),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    autos.filter { it.type != "top100" }.forEach { a ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(a.title, fontSize = 14.sp, color = Bone) },
                            leadingIcon = { Icon(a.icon, null, tint = Bone, modifier = Modifier.size(18.dp)) },
                            onClick = { open = false; SirenLibraryState.onAuto(a.type) },
                        )
                    }
                }
            }
            autos.firstOrNull { it.type == "top100" }?.let { top ->
                SirenGlassCircle({ SirenLibraryState.onAuto("top100") }) { Icon(top.icon, top.title, tint = Bone, modifier = Modifier.size(20.dp)) }
            }
            SirenLibraryState.onAdd?.let { add ->
                SirenGlassCircle(add) { Icon(MetrolistIcons.Default.Add, "New playlist", tint = Bone, modifier = Modifier.size(22.dp)) }
            }
        }
    }
}

@Composable
private fun BarSlot(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}

/** Songs (list mode): Explore pill on the left, search circle on the right; same glass language as the chips. */
@Composable
fun SirenSongsMenuBar(isSearchOpen: Boolean, onSearch: () -> Unit, onExplore: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.height(40.dp).sirenLiquidGlass(RoundedCornerShape(50), tintAlpha = 0.28f).clickable(onClick = onExplore).padding(start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompassIcon(Modifier.size(20.dp))
            Text("Explore", fontSize = 13.sp, color = Bone, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
        }
        Spacer(Modifier.weight(1f))
        SirenGlassCircle(onSearch) {
            Icon(if (isSearchOpen) MetrolistIcons.Default.Close else MetrolistIcons.Default.Search, "Search", tint = Bone, modifier = Modifier.size(20.dp))
        }
    }
}

/** Playlists: three actions only. Filter (auto playlists menu) | Top 100 ........ + new playlist. */
@Composable
fun SirenPlaylistsMenuBar(autos: List<LibraryAutoPlaylist>, onAuto: (String) -> Unit, onAdd: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            var open by remember { mutableStateOf(false) }
            SirenGlassPill("Filter  ▾", onClick = { open = true })
            androidx.compose.material3.DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                containerColor = Color(0xE60A0A0A),
                shape = RoundedCornerShape(16.dp),
            ) {
                autos.filter { it.type != "top100" }.forEach { a ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(a.title, fontSize = 14.sp, color = Bone) },
                        leadingIcon = { Icon(a.icon, null, tint = Bone, modifier = Modifier.size(18.dp)) },
                        onClick = { open = false; onAuto(a.type) },
                    )
                }
            }
        }
        if (autos.any { it.type == "top100" }) SirenGlassPill("Top 100", onClick = { onAuto("top100") })
        Spacer(Modifier.weight(1f))
        if (onAdd != null) {
            SirenGlassCircle(onAdd) { Icon(MetrolistIcons.Default.Add, "New playlist", tint = Bone, modifier = Modifier.size(22.dp)) }
        }
    }
}

/** Playlist rows: a fanned stack of cover art, name, song count, chevron. */
@Composable
fun SirenPlaylistStack(playlists: List<PlaylistItem>, onOpen: (PlaylistItem) -> Unit, modifier: Modifier = Modifier, bottom: Dp = 0.dp) {
    LazyColumn(modifier, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom + 16.dp)) {
        items(playlists, key = { it.id }) { p ->
            // front-to-back: the playlist cover, then covers of songs inside it (each card different when available).
            // YT playlists often have no songs stored locally yet: fetch their first page once and cache the covers.
            val fetched by androidx.compose.runtime.produceState(SirenPlaylistCovers.cache[p.id].orEmpty(), p.id) {
                if (p.isLocal || p.artworkThumbnails.size >= 3 || SirenPlaylistCovers.cache.containsKey(p.id)) return@produceState
                value = SirenPlaylistCovers.load(p.id)
            }
            val covers = (fetched + p.artworkThumbnails + listOfNotNull(p.thumbnail)).distinct().take(3).let { c -> if (c.size in 1..2) List(3) { c[it % c.size] } else c }
            Row(Modifier.fillMaxWidth().clickable { onOpen(p) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(120.dp).height(76.dp)) {
                    // back cards first, fanned to the left, the front cover last
                    covers.indices.reversed().forEach { k ->
                        AsyncImage(
                            covers[k], null, contentScale = ContentScale.Crop,
                            colorFilter = if (k > 0) androidx.compose.ui.graphics.ColorFilter.tint(Color.Black.copy(alpha = 0.3f * k), androidx.compose.ui.graphics.BlendMode.SrcAtop) else null,
                            modifier = Modifier.align(Alignment.CenterEnd).offset(x = (-20 * k).dp).graphicsLayer { rotationZ = -4f * k }.size((72 - 8 * k).dp)
                                .clip(RoundedCornerShape(8.dp)).background(Color(0xFF26292E))
                                .border(1.dp, Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp)),
                        )
                    }
                    if (covers.isEmpty()) Box(Modifier.align(Alignment.CenterEnd).size(72.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF26292E)))
                }
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(p.title, color = Bone, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    p.songCount?.let { Text("$it songs", color = Mute, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)) }
                }
                Icon(MetrolistIcons.Default.ChevronRight, null, tint = Mute)
            }
        }
    }
}

/** Compass glyph for Explore (no compass in the icon set). */
@Composable
fun CompassIcon(modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        drawCircle(Bone, r - 1.2.dp.toPx(), style = Stroke(1.8.dp.toPx()))
        rotate(45f) {
            val c = center
            val n = Path().apply { moveTo(c.x, c.y - r * 0.55f); lineTo(c.x + r * 0.2f, c.y); lineTo(c.x, c.y + r * 0.55f); lineTo(c.x - r * 0.2f, c.y); close() }
            drawPath(n, Bone)
        }
    }
}

/** Song covers for remote playlists' stacks: first page fetched once per playlist, kept for the session. */
object SirenPlaylistCovers {
    val cache = mutableMapOf<String, List<String>>()

    // ponytail: in-memory session cache only; persist if cold-start fetches ever feel slow
    suspend fun load(playlistId: String): List<String> {
        val covers =
            runCatching {
                com.metrolist.shared.state.GlobalYouTubeRepository.instance
                    .getPlaylist(playlistId)
                    .values
                    .flatten()
                    .filterIsInstance<com.metrolist.shared.model.SongItem>()
                    .mapNotNull { it.thumbnail?.takeIf(String::isNotBlank) }
                    .distinct()
                    .take(3)
            }.getOrDefault(emptyList())
        cache[playlistId] = covers
        return covers
    }
}

/** YouTube system playlists already reachable from the Playlists "Filter" menu. */
val SirenSystemPlaylistIds = setOf("LM", "VLLM", "SE", "VLSE")
val SirenSystemPlaylistTitles = setOf("liked music", "liked songs", "episodes for later")

/** Filter glyph: three lines narrowing downward. */
@Composable
private fun FilterIcon(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val s = 1.8.dp.toPx()
        drawLine(Bone, Offset(0f, h * 0.2f), Offset(w, h * 0.2f), s, StrokeCap.Round)
        drawLine(Bone, Offset(w * 0.2f, h * 0.5f), Offset(w * 0.8f, h * 0.5f), s, StrokeCap.Round)
        drawLine(Bone, Offset(w * 0.38f, h * 0.8f), Offset(w * 0.62f, h * 0.8f), s, StrokeCap.Round)
    }
}