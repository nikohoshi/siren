/**
 * Siren (Nikohoshi fork of Metrolist) (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.lyrics
import com.metrolist.shared.generated.resources.queue
import com.metrolist.shared.generated.resources.repeat
import com.metrolist.shared.generated.resources.shuffle
import org.jetbrains.compose.resources.stringResource

private val SignalLight = Color(0xFFFF5A60)

/**
 * Siren's slim player bar (from the Siren preview): small text actions instead of the button row.
 * Active toggles (shuffle, repeat, liked, lyrics) turn Signal red.
 */
@Composable
internal fun SirenBottomBar(
    isShuffleOn: Boolean,
    onToggleShuffle: () -> Unit,
    repeatMode: Int,
    onToggleRepeat: () -> Unit,
    isLiked: Boolean,
    onToggleLike: () -> Unit,
    isLyricsVisible: Boolean,
    onToggleLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onShowPlayerMenu: () -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        BarAction("⇄ " + stringResource(Res.string.shuffle), isShuffleOn, color, onToggleShuffle)
        BarAction(stringResource(Res.string.lyrics), isLyricsVisible, color, onToggleLyrics)
        BarAction(if (isLiked) "♥" else "♡", isLiked, color, onToggleLike)
        BarAction(stringResource(Res.string.queue), false, color, onOpenQueue)
        // Media3 repeat modes: 0 off, 1 one, 2 all.
        BarAction(if (repeatMode == 1) "↻1 " + stringResource(Res.string.repeat) else "↻ " + stringResource(Res.string.repeat), repeatMode != 0, color, onToggleRepeat)
        BarAction("⋯", false, color, onShowPlayerMenu)
    }
}

@Composable
private fun BarAction(
    label: String,
    active: Boolean,
    color: Color,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (active) SignalLight else color.copy(alpha = 0.6f),
        modifier =
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 8.dp),
    )
}
