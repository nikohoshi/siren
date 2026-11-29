/*
 * Siren (Nikohoshi fork of Metrolist) (C) 2026
 */

package com.metrolist.android.ui.siren

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Name of the device audio currently plays through: a Bluetooth name, "Earphone", "USB audio" or "Speaker". */
@Composable
fun rememberAudioOutputName(): String {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var name by remember { mutableStateOf(currentOutputName(audio)) }
    DisposableEffect(audio) {
        val callback =
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) { name = currentOutputName(audio) }

                override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) { name = currentOutputName(audio) }
            }
        audio.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { audio.unregisterAudioDeviceCallback(callback) }
    }
    return name
}

/**
 * Deck wheel detent: audible key-click + a direct vibrator tick (heavy = song step), so it is felt
 * even when the app's own haptics setting is off.
 */
@Composable
fun rememberSirenClick(): (Boolean) -> Unit {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val vibrator =
        remember(context) {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
            }
        }
    return remember(audio, vibrator) {
        { heavy ->
            audio.playSoundEffect(AudioManager.FX_KEY_CLICK, if (heavy) 1f else 0.7f)
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                vibrator.vibrate(
                    android.os.VibrationEffect.createPredefined(
                        if (heavy) android.os.VibrationEffect.EFFECT_HEAVY_CLICK else android.os.VibrationEffect.EFFECT_TICK,
                    ),
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(if (heavy) 30L else 10L)
            }
        }
    }
}

/** Music-stream volume actions for the Deck's output icon; the system volume panel shows the level. */
@Composable
fun rememberSirenVolume(): com.metrolist.shared.ui.player.SirenVolume {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    return remember(audio) {
        fun adjust(direction: Int) = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        com.metrolist.shared.ui.player.SirenVolume(
            isMuted = { audio.isStreamMute(AudioManager.STREAM_MUSIC) },
            toggleMute = { adjust(AudioManager.ADJUST_TOGGLE_MUTE) },
            up = { adjust(AudioManager.ADJUST_RAISE) },
            down = { adjust(AudioManager.ADJUST_LOWER) },
            level = {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
            },
            setLevel = { f ->
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (f * max).toInt().coerceIn(0, max), 0)
            },
        )
    }
}

// ponytail: priority guess (BT > wired > USB > speaker) mirrors Android's default routing; cast/remote output not covered.
private fun currentOutputName(audio: AudioManager): String {
    val outs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
        ?.let { return it.productName?.toString()?.takeIf(String::isNotBlank) ?: "Bluetooth" }
    if (outs.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }) return "Earphone"
    if (outs.any { it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_DEVICE }) return "USB audio"
    return "Speaker"
}
