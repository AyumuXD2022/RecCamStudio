package com.free.camrecstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.free.camrecstudio.R
import com.free.camrecstudio.capture.AudioSources
import com.free.camrecstudio.ui.theme.Border
import com.free.camrecstudio.ui.theme.SelectionBlue
import com.free.camrecstudio.ui.theme.Surface
import com.free.camrecstudio.ui.theme.TextPrimary
import com.free.camrecstudio.ui.theme.TextSecondary

/**
 * Construye el resumen de calidad según los ajustes reales,
 * p. ej. "1080p · 60 FPS · micrófono". Se usa en Inicio y en Transmitir.
 */
@Composable
fun qualitySummary(
    resolution: Int,
    fps: Int,
    micEnabled: Boolean,
    internalEnabled: Boolean
): String {
    val audio = when {
        micEnabled && internalEnabled && AudioSources.internalAudioSupported -> stringResource(R.string.audio_mic_internal)
        micEnabled -> stringResource(R.string.mic_label)
        internalEnabled && AudioSources.internalAudioSupported ->
            stringResource(R.string.internal_audio_label)
        else -> stringResource(R.string.audio_none)
    }
    return "${resolution}p · $fps FPS · $audio"
}

/**
 * Dos "pastillas" para activar/desactivar el micrófono y el audio interno.
 * Se usa igual en Inicio (grabar) y en Transmitir.
 */
@Composable
fun AudioOptions(
    micEnabled: Boolean,
    internalEnabled: Boolean,
    onMicChange: (Boolean) -> Unit,
    onInternalChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(stringResource(R.string.audio), color = TextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TogglePill(
                label = stringResource(R.string.mic_label),
                checked = micEnabled,
                onClick = { onMicChange(!micEnabled) }
            )
            // El audio interno solo existe en Android 10+: en versiones viejas no se muestra.
            if (AudioSources.internalAudioSupported) {
                TogglePill(
                    label = stringResource(R.string.internal_audio_label),
                    checked = internalEnabled,
                    onClick = { onInternalChange(!internalEnabled) }
                )
            }
        }
    }
}

@Composable
private fun TogglePill(label: String, checked: Boolean, onClick: () -> Unit) {
    val bg = if (checked) SelectionBlue else Surface
    Text(
        text = label,
        color = if (checked) Color.White else TextPrimary,
        fontSize = 13.sp,
        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .border(1.dp, Border, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}