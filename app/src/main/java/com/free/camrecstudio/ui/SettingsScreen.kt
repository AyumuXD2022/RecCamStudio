package com.free.camrecstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.free.camrecstudio.R
import com.free.camrecstudio.capture.VideoOrientation
import com.free.camrecstudio.ui.theme.Background
import com.free.camrecstudio.ui.theme.Border
import com.free.camrecstudio.ui.theme.SelectionBlue
import com.free.camrecstudio.ui.theme.Surface
import com.free.camrecstudio.ui.theme.TextPrimary
import com.free.camrecstudio.ui.theme.TextSecondary

/**
 * Enlace de donaciones en Open Collective.
 * Mientras esté vacío, la sección "Apoya el proyecto" NO aparece en Ajustes.
 * Para activarla, pon aquí el enlace real, por ejemplo:
 * "https://opencollective.com/camrecstudio"
 */
const val OPEN_COLLECTIVE_URL = ""

@Composable
fun SettingsScreen(
    resolution: Int,
    fps: Int,
    bitrateKbps: Int,
    orientation: VideoOrientation,
    adaptiveBitrate: Boolean,
    micEnabled: Boolean,
    internalEnabled: Boolean,
    bubbleEnabled: Boolean,
    facecamEnabled: Boolean,
    resolutionOptions: List<Int>,
    fpsOptions: List<Int>,
    bitrateOptions: List<Int>,
    onResolution: (Int) -> Unit,
    onFps: (Int) -> Unit,
    onBitrate: (Int) -> Unit,
    onOrientation: (VideoOrientation) -> Unit,
    onAdaptiveChange: (Boolean) -> Unit,
    onMicChange: (Boolean) -> Unit,
    onInternalChange: (Boolean) -> Unit,
    onBubbleChange: (Boolean) -> Unit,
    onFacecamChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Background)
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("‹ " + stringResource(R.string.back), color = SelectionBlue, fontSize = 16.sp)
            }
        }
        Text(
            text = stringResource(R.string.settings),
            color = TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, bottom = 20.dp)
        )

        // Resolución.
        OptionGroup(stringResource(R.string.resolution)) {
            resolutionOptions.forEach { r ->
                Chip("${r}p", r == resolution) { onResolution(r) }
            }
        }

        // FPS.
        OptionGroup(stringResource(R.string.fps_label)) {
            fpsOptions.forEach { f ->
                Chip(f.toString(), f == fps) { onFps(f) }
            }
        }

        // Bitrate.
        OptionGroup(stringResource(R.string.bitrate_label)) {
            bitrateOptions.forEach { b ->
                Chip("${b / 1000} Mbps", b == bitrateKbps) { onBitrate(b) }
            }
        }

        // Orientación del vídeo.
        OptionGroup(stringResource(R.string.orientation_label)) {
            VideoOrientation.entries.forEach { o ->
                Chip(stringResource(o.labelRes), o == orientation) { onOrientation(o) }
            }
        }
        Text(
            text = stringResource(R.string.orientation_desc),
            color = TextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 4.dp, bottom = 16.dp)
        )

        // Bitrate adaptativo (solo afecta al transmitir).
        SwitchRow(
            title = stringResource(R.string.adaptive_bitrate_label),
            subtitle = stringResource(R.string.adaptive_bitrate_desc),
            checked = adaptiveBitrate,
            onChange = onAdaptiveChange
        )

        Spacer(Modifier.height(8.dp))

        // Audio.
        AudioOptions(
            micEnabled = micEnabled,
            internalEnabled = internalEnabled,
            onMicChange = onMicChange,
            onInternalChange = onInternalChange,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(20.dp))

        // Burbuja flotante.
        SwitchRow(
            title = stringResource(R.string.bubble_label),
            subtitle = stringResource(R.string.bubble_desc),
            checked = bubbleEnabled,
            onChange = onBubbleChange
        )

        Spacer(Modifier.height(4.dp))

        // Cámara frontal encima.
        SwitchRow(
            title = stringResource(R.string.facecam_label),
            subtitle = stringResource(R.string.facecam_desc),
            checked = facecamEnabled,
            onChange = onFacecamChange
        )

        // Apoya el proyecto (solo si hay enlace configurado).
        if (OPEN_COLLECTIVE_URL.isNotBlank()) {
            Spacer(Modifier.height(28.dp))
            SupportSection(url = OPEN_COLLECTIVE_URL)
        }
    }
}

@Composable
private fun SupportSection(url: String) {
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Surface)
            .border(1.dp, Border, RoundedCornerShape(12.dp))
            .clickable {
                // Si no hay navegador instalado, no hacemos nada (evita un cierre).
                runCatching { uriHandler.openUri(url) }
            }
            .padding(16.dp)
    ) {
        Text(stringResource(R.string.support_title), color = TextPrimary, fontSize = 16.sp)
        Text(stringResource(R.string.support_desc), color = TextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.support_link), color = SelectionBlue, fontSize = 14.sp)
    }
}

@Composable
private fun OptionGroup(title: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.padding(bottom = 16.dp)) {
        Text(title, color = TextSecondary, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) Color.White else TextPrimary,
        fontSize = 14.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) SelectionBlue else Surface)
            .border(1.dp, Border, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Surface)
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 16.sp)
            Text(subtitle, color = TextSecondary, fontSize = 13.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SelectionBlue,
                uncheckedTrackColor = Border
            )
        )
    }
}