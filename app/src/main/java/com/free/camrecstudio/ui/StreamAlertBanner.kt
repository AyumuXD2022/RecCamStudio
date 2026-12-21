package com.free.camrecstudio.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.free.camrecstudio.R
import com.free.camrecstudio.streaming.StreamProblem
import com.free.camrecstudio.ui.theme.Border
import com.free.camrecstudio.ui.theme.RecordRed
import com.free.camrecstudio.ui.theme.Surface
import com.free.camrecstudio.ui.theme.TextPrimary
import com.free.camrecstudio.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/** Un aviso en pantalla; [id] distinto = aviso nuevo (reinicia el tiempo). */
data class StreamAlert(val problem: StreamProblem, val id: Long = System.nanoTime())

/** Cuánto se queda el aviso si el usuario no lo cierra. */
private const val ALERT_VISIBLE_MS = 12_000L

/**
 * Aviso que baja desde arriba cuando una transmisión falla (p. ej. clave rechazada).
 * Se cierra con ✕, tocándolo, o solo a los 12 segundos.
 * El texto ya viene sin claves (SecretRedactor en el servicio).
 */
@Composable
fun StreamAlertBanner(alert: StreamAlert?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    // Guardamos el último aviso para que siga visible mientras se anima la salida.
    var shown by remember { mutableStateOf(alert) }
    if (alert != null) shown = alert

    LaunchedEffect(alert?.id) {
        if (alert != null) {
            delay(ALERT_VISIBLE_MS)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = alert != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        shown?.let { AlertCard(it.problem, onDismiss) }
    }
}

@Composable
private fun AlertCard(p: StreamProblem, onDismiss: () -> Unit) {
    val platform = p.platform?.let { stringResource(it.labelRes) }
    val title = when {
        p.keyRejected && platform != null -> stringResource(R.string.alert_key_rejected_for, platform)
        p.keyRejected -> stringResource(R.string.alert_key_rejected)
        platform != null -> stringResource(R.string.alert_stream_failed_for, platform)
        else -> stringResource(R.string.alert_stream_failed)
    }
    val shape = RoundedCornerShape(16.dp)
    val closeLabel = stringResource(R.string.alert_close)

    Row(
        modifier = Modifier
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .fillMaxWidth()
            .shadow(12.dp, shape)
            .clip(shape)
            .background(Surface)
            .border(1.dp, RecordRed.copy(alpha = 0.6f), shape)
            .clickable { onDismiss() }
            .height(IntrinsicSize.Min)
            // TalkBack lee el aviso en cuanto aparece.
            .semantics { liveRegion = LiveRegionMode.Assertive }
    ) {
        // Franja roja a la izquierda.
        Box(
            Modifier
                .width(5.dp)
                .fillMaxHeight()
                .background(RecordRed)
        )
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Círculo con "!".
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(RecordRed.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text("!", color = RecordRed, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(p.reason, color = TextSecondary, fontSize = 14.sp, lineHeight = 19.sp)
                if (p.othersContinue) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Border)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            stringResource(R.string.alert_others_continue),
                            color = TextPrimary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
            // Cerrar.
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = closeLabel) { onDismiss() }
                    .semantics { contentDescription = closeLabel },
                contentAlignment = Alignment.Center
            ) {
                Text("✕", color = TextSecondary, fontSize = 16.sp)
            }
        }
    }
}
