/*
 * Siren (Nikohoshi fork of Metrolist) (C) 2026
 */

package com.metrolist.android.ui.siren.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metrolist.android.onboarding.OnboardingDestination
import com.metrolist.android.ui.siren.sirenTopography
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.siren_logo
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.siren.theme.SirenAmbientBackdrop
import com.metrolist.shared.ui.siren.theme.SirenTokens
import com.metrolist.shared.ui.siren.theme.rememberSirenBackdrop
import com.metrolist.shared.ui.siren.theme.sirenBackdropSource
import com.metrolist.shared.ui.siren.theme.sirenLiquidGlass
import org.jetbrains.compose.resources.painterResource

/** One-screen SIREN entry: emblem, connect or skip, straight into the app. */
@Composable
internal fun SirenOnboardingScreen(onComplete: (OnboardingDestination) -> Unit) {
    val backdrop = rememberSirenBackdrop()
    val pending = remember { arrayOf(OnboardingDestination.HOME) }
    val notifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            Settings.shared.updateNotifications = granted
            onComplete(pending[0])
        }

    fun go(destination: OnboardingDestination) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pending[0] = destination
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onComplete(destination)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().sirenBackdropSource(backdrop)) {
            Box(Modifier.fillMaxSize().sirenTopography())
            // S-wave mark, wordmark, label (brand board layout)
            Column(Modifier.align(Alignment.Center).padding(bottom = 140.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    androidx.compose.ui.res.painterResource(com.metrolist.android.R.drawable.siren_icon_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(200.dp),
                )
                Image(
                    androidx.compose.ui.res.painterResource(com.metrolist.android.R.drawable.siren_wordmark_wide),
                    contentDescription = "SIREN",
                    modifier = Modifier.height(24.dp),
                )
                Text("by Nikohoshi", color = SirenTokens.TextSecondary, fontSize = 12.sp, letterSpacing = 2.sp, modifier = Modifier.padding(top = 12.dp))
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GlassButton("Connect YouTube Music", Color.White, backdrop) { go(OnboardingDestination.LOGIN) }
            GlassButton("Start listening", Color.White, backdrop) { go(OnboardingDestination.HOME) }
            Text(
                "Restore a backup",
                color = SirenTokens.TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.clickable { go(OnboardingDestination.BACKUP_RESTORE) }.padding(8.dp),
            )
        }
    }
}

@Composable
private fun GlassButton(
    label: String,
    tint: Color,
    backdrop: com.metrolist.shared.ui.siren.theme.SirenBackdrop,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .sirenLiquidGlass(RoundedCornerShape(50), backdrop, tint = tint, tintAlpha = 0.25f)   // neutral, colourless glass
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = SirenTokens.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
    }
}
