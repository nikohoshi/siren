package com.metrolist.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil3.compose.AsyncImage
import com.metrolist.shared.auth.AuthManager
import com.metrolist.shared.ui.siren.theme.SirenTokens
import com.metrolist.shared.ui.siren.theme.sirenLiquidGlass

/**
 * Siren v2 account menu: a small glass panel under the avatar, same list language as Settings
 * (label left, chevron right, crimson press bar). Replaces the Material account dialog.
 */
@Composable
fun AccountMenu(
    onClose: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onNavigateToTokenLogin: () -> Unit,
    onNavigateToSwitchChannel: () -> Unit,
    onNavigateToHistory: (() -> Unit)? = null,
    onNavigateToStatistics: () -> Unit,
    onNavigateToIntegrations: () -> Unit,
    onNavigateToImport: (() -> Unit)? = null,
    onNavigateToSettings: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val auth = remember(context) { AuthManager() }
    val signedIn = auth.isLoggedIn
    var confirmSignOut by remember { mutableStateOf(false) }
    fun go(action: () -> Unit) {
        onClose()
        action()
    }

    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, 140),
        onDismissRequest = onClose,
        properties = PopupProperties(focusable = true),
    ) {
        Column(
            Modifier
                .padding(end = 12.dp)
                .width(260.dp)
                .shadow(18.dp, RoundedCornerShape(20.dp), spotColor = Color.Black, ambientColor = Color.Black)
                // a popup can't sample the page behind it, so give the glass a dense ink base for legibility
                .background(Color(0xEB0C0C0D), RoundedCornerShape(20.dp))
                .sirenLiquidGlass(RoundedCornerShape(20.dp), tintAlpha = 0.40f)
                .padding(vertical = 6.dp),
        ) {
            // profile header
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = auth.accountThumbnail.takeIf { it.isNotBlank() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF26292E)),
                )
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(
                        if (signedIn) auth.accountName.ifBlank { "Account" } else "Not signed in",
                        color = SirenTokens.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val sub = auth.accountChannelHandle.ifBlank { auth.accountEmail }
                    if (signedIn && sub.isNotBlank()) {
                        Text(sub, color = SirenTokens.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Divider()
            onNavigateToHistory?.let { MenuRow("History") { go(it) } }
            MenuRow("Statistics") { go(onNavigateToStatistics) }
            MenuRow("Integrations") { go(onNavigateToIntegrations) }
            onNavigateToImport?.let { MenuRow("Import playlists") { go(it) } }
            MenuRow("Settings") { go(onNavigateToSettings) }
            Divider()
            if (signedIn) {
                MenuRow("Switch channel") { go(onNavigateToSwitchChannel) }
                MenuRow(if (confirmSignOut) "Tap again to sign out" else "Sign out", chevron = false, danger = true) {
                    if (confirmSignOut) go(onLogout) else confirmSignOut = true
                }
            } else {
                MenuRow("Sign in") { go(onNavigateToLogin) }
                MenuRow("Sign in with token") { go(onNavigateToTokenLogin) }
            }
        }
    }
}

@Composable
private fun Divider() {
    Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
}

@Composable
private fun MenuRow(label: String, chevron: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .background(if (pressed) Brush.verticalGradient(listOf(SirenTokens.Crimson, Color(0xFF8F1A1A))) else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (danger && !pressed) Color(0xFFFF5A60) else SirenTokens.TextPrimary,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f),
        )
        if (chevron) Text("›", color = if (pressed) SirenTokens.TextPrimary else SirenTokens.TextSecondary, fontSize = 20.sp)
    }
}
