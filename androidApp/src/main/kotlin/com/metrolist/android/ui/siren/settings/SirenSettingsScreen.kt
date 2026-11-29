/*
 * Siren (Nikohoshi fork of Metrolist) (C) 2026
 */

package com.metrolist.android.ui.siren.settings

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.siren.theme.SirenTokens

/** One row of the iPod-style list: label left, value right, chevron when it opens something. */
data class SirenSettingRow(val label: String, val value: String? = null, val opens: Boolean = true, val onClick: () -> Unit)

/**
 * Siren settings: one short iPod-style list. Everything else from Metrolist sits behind "Advanced".
 */
@Composable
fun SirenSettingsScreen(
    onBack: () -> Unit,
    onAccount: () -> Unit,
    onContent: () -> Unit,
    onStorage: () -> Unit,
    onBackup: () -> Unit,
    onImport: () -> Unit,
    onAbout: () -> Unit,
    onAdvanced: () -> Unit,
    bottomPadding: androidx.compose.ui.unit.Dp,
) {
    val s = Settings.shared
    val quality = mapOf("LOW" to "Low", "AUTO" to "Auto", "HIGH" to "High")
    val sections =
        listOf(
            "Music" to
                listOf(
                    SirenSettingRow("Audio quality", quality[s.audioQuality] ?: "Auto", opens = false) {
                        val order = listOf("AUTO", "HIGH", "LOW")
                        s.audioQuality = order[(order.indexOf(s.audioQuality) + 1).mod(order.size)]
                    },
                    SirenSettingRow("Lyrics on player", if (s.showLyricsOnPlayer) "On" else "Off", opens = false) {
                        s.showLyricsOnPlayer = !s.showLyricsOnPlayer
                    },
                    SirenSettingRow("Haptics", if (s.enableHapticFeedback) "On" else "Off", opens = false) {
                        s.enableHapticFeedback = !s.enableHapticFeedback
                    },
                    SirenSettingRow("Animated background", if (s.sirenAnimatedBackground) "On" else "Off", opens = false) {
                        s.sirenAnimatedBackground = !s.sirenAnimatedBackground
                    },
                    SirenSettingRow("Region & language", onClick = onContent),
                ),
            "Library" to
                listOf(
                    SirenSettingRow("Account", onClick = onAccount),
                    SirenSettingRow("Storage", onClick = onStorage),
                    SirenSettingRow("Import playlists", "Spotify & more", onClick = onImport),
                    SirenSettingRow("Backup & restore", onClick = onBackup),
                ),
            "SIREN" to
                listOf(
                    SirenSettingRow("About", onClick = onAbout),
                    SirenSettingRow("Advanced", onClick = onAdvanced),
                ),
        )

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.statusBars).only(WindowInsetsSides.Top))) {
        // iPod title bar
        Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
            // back, iPod style: chevron + label on the left
            Text(
                "‹  Back",
                color = SirenTokens.TextSecondary,
                fontSize = 15.sp,
                modifier = Modifier.align(Alignment.CenterStart).clickable(onClick = onBack).padding(horizontal = 16.dp, vertical = 12.dp),
            )
            Text("Settings", color = SirenTokens.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomPadding)) {
            sections.forEach { (title, rows) ->
                Text(
                    title.uppercase(),
                    color = SirenTokens.TextSecondary,
                    fontSize = 11.sp,
                    letterSpacing = 1.5.sp,
                    modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 6.dp),
                )
                rows.forEachIndexed { i, row ->
                    SettingRow(row)
                    if (i < rows.lastIndex) Box(Modifier.padding(start = 20.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
                }
            }
        }
    }
}

@Composable
private fun SettingRow(row: SirenSettingRow) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            // iPod selection bar, in Siren crimson
            .background(
                if (pressed) Brush.verticalGradient(listOf(SirenTokens.Crimson, Color(0xFF8F1A1A))) else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)),
            ).clickable(interactionSource = source, indication = null, onClick = row.onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(row.label, color = SirenTokens.TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
        row.value?.let { Text(it, color = if (pressed) SirenTokens.TextPrimary else SirenTokens.TextSecondary, fontSize = 15.sp) }
        if (row.opens) Text("  ›", color = if (pressed) SirenTokens.TextPrimary else SirenTokens.TextSecondary, fontSize = 20.sp)
    }
}
