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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.free.camrecstudio.R
import com.free.camrecstudio.streaming.Platform
import com.free.camrecstudio.ui.theme.Background
import com.free.camrecstudio.ui.theme.Border
import com.free.camrecstudio.ui.theme.RecordRed
import com.free.camrecstudio.ui.theme.SelectionBlue
import com.free.camrecstudio.ui.theme.Surface
import com.free.camrecstudio.ui.theme.TextPrimary
import com.free.camrecstudio.ui.theme.TextSecondary

@Composable
fun StreamScreen(
    initialPlatform: Platform,
    initialServer: String,
    initialKey: String,
    initialRemember: Boolean,
    micEnabled: Boolean,
    internalEnabled: Boolean,
    onMicChange: (Boolean) -> Unit,
    onInternalChange: (Boolean) -> Unit,
    qualitySummary: String,
    onBack: () -> Unit,
    onStart: (platform: Platform, server: String, key: String, remember: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var platform by remember { mutableStateOf(initialPlatform) }
    var customServer by remember { mutableStateOf(initialServer) }
    var key by remember { mutableStateOf(initialKey) }
    var remember by remember { mutableStateOf(initialRemember) }
    var error by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val serverMissingMsg = stringResource(R.string.need_server)
    val keyMissingMsg = stringResource(R.string.need_key)

    // Servidor mostrado: el por defecto de la plataforma o el personalizado.
    val serverText = if (platform == Platform.CUSTOM) customServer else platform.defaultServer

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Background)
            .padding(20.dp)
    ) {
        // Barra superior con "Atrás".
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("‹ " + stringResource(R.string.back), color = SelectionBlue, fontSize = 16.sp)
            }
        }
        Text(
            text = stringResource(R.string.stream_title),
            color = TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, bottom = 20.dp)
        )

        // Selector de plataforma.
        Text(stringResource(R.string.platform), color = TextSecondary, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Platform.entries.forEach { p ->
                PlatformChip(
                    label = stringResource(p.labelRes),
                    selected = p == platform,
                    onClick = { platform = p; error = null }
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // URL del servidor (editable solo si es "Personalizado").
        Text(stringResource(R.string.server_url), color = TextSecondary, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = serverText,
            onValueChange = { customServer = it },
            readOnly = platform != Platform.CUSTOM,
            singleLine = true,
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(16.dp))

        // Clave de transmisión + botón Pegar.
        Text(stringResource(R.string.stream_key), color = TextSecondary, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = key,
                onValueChange = { key = it; error = null },
                singleLine = true,
                colors = fieldColors(),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val pasted = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                    if (!pasted.isNullOrBlank()) {
                        key = pasted.trim()
                        error = null
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Surface),
            ) {
                Text(stringResource(R.string.paste), color = TextPrimary)
            }
        }

        Spacer(Modifier.height(16.dp))

        // Recordar clave.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { remember = !remember }
        ) {
            Checkbox(
                checked = remember,
                onCheckedChange = { remember = it },
                colors = CheckboxDefaults.colors(
                    checkedColor = SelectionBlue,
                    uncheckedColor = Border
                )
            )
            Text(stringResource(R.string.remember_key), color = TextSecondary, fontSize = 14.sp)
        }

        Spacer(Modifier.height(16.dp))

        AudioOptions(
            micEnabled = micEnabled,
            internalEnabled = internalEnabled,
            onMicChange = onMicChange,
            onInternalChange = onInternalChange,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(16.dp))
        Text(
            text = qualitySummary,
            color = TextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 4.dp)
        )

        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = RecordRed, fontSize = 14.sp)
        }

        Spacer(Modifier.height(24.dp))

        // Iniciar transmisión.
        Button(
            onClick = {
                val server = if (platform == Platform.CUSTOM) customServer else platform.defaultServer
                when {
                    server.isBlank() -> error = serverMissingMsg
                    key.isBlank() -> error = keyMissingMsg
                    else -> onStart(platform, server, key, remember)
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = RecordRed),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text(
                stringResource(R.string.start_stream),
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun PlatformChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) SelectionBlue else Surface
    Text(
        text = label,
        color = if (selected) Color.White else TextPrimary,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, Border, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = SelectionBlue,
    unfocusedBorderColor = Border,
    focusedContainerColor = Surface,
    unfocusedContainerColor = Surface,
    cursorColor = SelectionBlue
)