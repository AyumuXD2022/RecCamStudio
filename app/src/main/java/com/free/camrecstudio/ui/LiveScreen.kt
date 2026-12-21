package com.free.camrecstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.free.camrecstudio.R
import com.free.camrecstudio.streaming.DestinationStatus
import com.free.camrecstudio.streaming.StreamState
import com.free.camrecstudio.ui.theme.Background
import com.free.camrecstudio.ui.theme.Border
import com.free.camrecstudio.ui.theme.RecordRed
import com.free.camrecstudio.ui.theme.SelectionBlue
import com.free.camrecstudio.ui.theme.Surface
import com.free.camrecstudio.ui.theme.TextPrimary
import com.free.camrecstudio.ui.theme.TextSecondary

@Composable
fun LiveScreen(
    state: StreamState,
    bitrateKbps: Int,
    droppedFrames: Int,
    fps: Int,
    muted: Boolean,
    micActive: Boolean,
    isRecording: Boolean,
    errorMessage: String?,
    reducedBitrateKbps: Int?,
    deviceHealth: com.free.camrecstudio.capture.DeviceHealth?,
    liveClock: com.free.camrecstudio.capture.ElapsedClock?,
    destinations: List<DestinationStatus>,
    onMute: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLive = state == StreamState.LIVE
    // La transmisión se cayó pero la grabación sigue en el teléfono.
    val streamLost = state == StreamState.FAILED && isRecording

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Background)
            // Con scroll: en pantallas pequeñas o en horizontal no se corta "Detener".
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (isLive) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(RecordRed)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.live),
                    color = RecordRed,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(12.dp))
            LiveTimer(liveClock)
        } else if (streamLost) {
            Text(
                stringResource(R.string.stream_lost_title),
                color = RecordRed,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.stream_lost_recording_continues),
                color = TextPrimary,
                fontSize = 15.sp
            )
            // El mensaje ya viene sin claves (SecretRedactor en el servicio).
            errorMessage?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = TextSecondary, fontSize = 12.sp)
            }
        } else {
            Text(
                stringResource(R.string.connecting),
                color = TextSecondary,
                fontSize = 18.sp
            )
        }

        // Con varias plataformas: cómo va cada una (una puede caerse y la otra seguir).
        if (destinations.size > 1) {
            Spacer(Modifier.height(20.dp))
            destinations.forEach { d ->
                DestinationRow(d)
                Spacer(Modifier.height(8.dp))
            }
        }

        // Bitrate adaptativo: la red va lenta y bajamos la calidad.
        if (isLive && reducedBitrateKbps != null) {
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.network_slow_reduced, reducedBitrateKbps),
                color = TextSecondary,
                fontSize = 14.sp
            )
        }

        if (isRecording) {
            Spacer(Modifier.height(16.dp))
            Text(
                "● " + stringResource(R.string.recording_to_phone),
                color = RecordRed,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Batería baja / teléfono caliente.
        if (deviceHealth?.hasWarning == true) {
            Spacer(Modifier.height(20.dp))
            DeviceWarningBanner(deviceHealth)
        }

        Spacer(Modifier.height(40.dp))

        // Panel de estadísticas.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StatBox(stringResource(R.string.stat_bitrate), "$bitrateKbps kbps")
            StatBox(stringResource(R.string.stat_fps), fps.toString())
            StatBox(stringResource(R.string.stat_dropped), droppedFrames.toString())
        }

        Spacer(Modifier.height(32.dp))

        // Silenciar / activar micrófono (solo si esta sesión graba el micrófono).
        if (micActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (muted) RecordRed else Surface)
                    .border(
                        1.dp, if (muted) RecordRed else SelectionBlue, RoundedCornerShape(14.dp)
                    )
                    .clickable { onMute() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(if (muted) R.string.unmute_mic else R.string.mute_mic),
                    color = if (muted) Color.White else SelectionBlue,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(12.dp))
        }

        // Detener.
        Button(
            onClick = onStop,
            colors = ButtonDefaults.buttonColors(containerColor = RecordRed),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text(
                stringResource(R.string.stop_stream),
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/** Una plataforma: punto de color, nombre, estado y (si se cayó) el motivo. */
@Composable
private fun DestinationRow(d: DestinationStatus) {
    val (dotColor, label) = when (d.state) {
        StreamState.LIVE -> RecordRed to stringResource(R.string.live)
        StreamState.FAILED -> TextSecondary to stringResource(R.string.stream_lost_title)
        else -> SelectionBlue to stringResource(R.string.connecting)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Surface)
            .border(1.dp, Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(d.platform.labelRes),
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (d.state == StreamState.LIVE) "$label · ${d.kbps} kbps" else label,
                color = if (d.state == StreamState.LIVE) RecordRed else TextSecondary,
                fontSize = 13.sp
            )
        }
        // El motivo ya viene sin claves (SecretRedactor en el servicio).
        if (d.state == StreamState.FAILED && d.error != null) {
            Spacer(Modifier.height(4.dp))
            Text(d.error, color = TextSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun StatBox(label: String, value: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Surface)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(value, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(label, color = TextSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun LiveTimer(clock: com.free.camrecstudio.capture.ElapsedClock?) {
    val text = rememberElapsedText(clock)
    Text(text, color = TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.Bold)
}