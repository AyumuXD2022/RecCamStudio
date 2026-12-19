package com.free.camrecstudio.ui

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.free.camrecstudio.R
import com.free.camrecstudio.security.SecretRedactor
import com.free.camrecstudio.streaming.Platform
import com.free.camrecstudio.streaming.StreamKeyStore
import com.free.camrecstudio.streaming.StreamPrefs
import com.free.camrecstudio.ui.theme.Background
import com.free.camrecstudio.ui.theme.Border
import com.free.camrecstudio.ui.theme.RecordRed
import com.free.camrecstudio.ui.theme.SelectionBlue
import com.free.camrecstudio.ui.theme.Surface
import com.free.camrecstudio.ui.theme.TextPrimary
import com.free.camrecstudio.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** Lo que el usuario eligió al pulsar "Iniciar transmisión". */
data class StreamRequest(
    val platform: Platform,
    val server: String,
    val key: String,
    val rememberKey: Boolean,
    val alsoRecord: Boolean
) {
    // Evita que la clave aparezca si alguien imprime este objeto.
    override fun toString() = "StreamRequest(platform=$platform, alsoRecord=$alsoRecord)"
}

@Composable
fun StreamScreen(
    prefs: StreamPrefs,
    keyStore: StreamKeyStore,
    micEnabled: Boolean,
    internalEnabled: Boolean,
    onMicChange: (Boolean) -> Unit,
    onInternalChange: (Boolean) -> Unit,
    qualitySummary: String,
    onBack: () -> Unit,
    onStart: (StreamRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    // En esta pantalla se ve/escribe la clave: prohibimos capturas y grabaciones.
    SecureWindow()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // rememberSaveable: al girar el teléfono se conserva la plataforma elegida.
    // La clave NO se guarda así (iría al estado guardado de Android).
    var platform by rememberSaveable { mutableStateOf(prefs.platform) }
    // Valores por plataforma, solo en memoria mientras la pantalla está abierta.
    val servers = remember { mutableStateMapOf<Platform, String>() }
    val keys = remember { mutableStateMapOf<Platform, String>() }
    var showKey by remember { mutableStateOf(false) }
    var rememberKey by remember { mutableStateOf(prefs.rememberKey) }
    var alsoRecord by remember { mutableStateOf(prefs.alsoRecord) }
    var error by remember { mutableStateOf<String?>(null) }
    val saved by keyStore.savedPlatforms.collectAsState(initial = emptySet())

    // Al cambiar de plataforma: ocultar la clave y cargar (descifrar) la guardada.
    LaunchedEffect(platform) {
        showKey = false
        val p = platform
        if (p !in servers) servers[p] = prefs.server(p)
        if (p !in keys) {
            // Descifrar tarda un momento. Si mientras tanto el usuario pegó o
            // escribió una clave (o pulsó "Borrar clave"), respetamos lo suyo y
            // no la reemplazamos con la guardada.
            val loaded = keyStore.load(p).orEmpty()
            if (p !in keys) keys[p] = loaded
        }
    }

    val server = servers[platform] ?: prefs.server(platform)
    val key = keys[platform].orEmpty()

    val serverMissingMsg = stringResource(R.string.need_server)
    val keyMissingMsg = stringResource(R.string.need_key)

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
            text = stringResource(R.string.stream_title),
            color = TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, bottom = 20.dp)
        )

        // Selector de plataforma.
        Text(stringResource(R.string.platform), color = TextSecondary, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Platform.entries.forEach { p ->
                PlatformChip(
                    label = stringResource(p.labelRes),
                    selected = p == platform,
                    onClick = { platform = p; error = null }
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // URL del servidor (editable en Kick y Personalizado).
        Text(stringResource(R.string.server_url), color = TextSecondary, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = server,
            onValueChange = { servers[platform] = it; error = null },
            readOnly = !platform.serverEditable,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                autoCorrectEnabled = false
            ),
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        if (platform == Platform.KICK) {
            Hint(stringResource(R.string.kick_server_hint), TextSecondary)
        }
        if (server.isNotBlank() && Platform.isUnencrypted(server)) {
            Hint(stringResource(R.string.unencrypted_warning), RecordRed)
        }

        Spacer(Modifier.height(16.dp))

        // Clave de transmisión: enmascarada salvo los últimos 4 caracteres.
        Text(stringResource(R.string.stream_key), color = TextSecondary, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = key,
                onValueChange = { keys[platform] = it.trim(); error = null },
                singleLine = true,
                visualTransformation =
                    if (showKey) VisualTransformation.None else LastFourVisible,
                // Tipo contraseña: el teclado no aprende ni sugiere la clave.
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done
                ),
                trailingIcon = {
                    TextButton(onClick = { showKey = !showKey }) {
                        Text(
                            stringResource(if (showKey) R.string.hide_key else R.string.show_key),
                            color = SelectionBlue,
                            fontSize = 13.sp
                        )
                    }
                },
                colors = fieldColors(),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val pasted = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                    if (!pasted.isNullOrBlank()) {
                        keys[platform] = pasted.trim()
                        error = null
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Surface),
            ) {
                Text(stringResource(R.string.paste), color = TextPrimary)
            }
        }

        // Borrar la clave de ESTA plataforma (del teléfono y del campo).
        if (platform in saved || key.isNotEmpty()) {
            TextButton(
                onClick = {
                    val p = platform
                    SecretRedactor.unregister(keys[p])
                    keys[p] = ""
                    showKey = false
                    scope.launch { keyStore.clear(p) }
                }
            ) {
                Text(
                    stringResource(R.string.clear_key, stringResource(platform.labelRes)),
                    color = RecordRed,
                    fontSize = 14.sp
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        CheckRow(
            checked = rememberKey,
            label = stringResource(R.string.remember_key),
            onChange = { rememberKey = it }
        )
        CheckRow(
            checked = alsoRecord,
            label = stringResource(R.string.also_record),
            onChange = { alsoRecord = it }
        )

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

        Button(
            onClick = {
                when {
                    server.isBlank() -> error = serverMissingMsg
                    key.isBlank() -> error = keyMissingMsg
                    else -> onStart(
                        StreamRequest(platform, server.trim(), key, rememberKey, alsoRecord)
                    )
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = RecordRed),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text(
                stringResource(
                    if (alsoRecord) R.string.start_stream_and_record else R.string.start_stream
                ),
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * Activa FLAG_SECURE mientras esta parte de la interfaz esté en pantalla:
 * Android no deja hacer capturas, grabar la pantalla (¡ni nuestra propia
 * grabación!) ni mostrar la vista previa en "apps recientes".
 *
 * También ignora los toques si otra app tapa la pantalla con una ventana
 * encima (tapjacking): así no pueden engañar al usuario para que pulse
 * "Iniciar transmisión" o "Pegar" sin verlo.
 */
@Composable
fun SecureWindow() {
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(context, view) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val filteredBefore = view.filterTouchesWhenObscured
        view.filterTouchesWhenObscured = true
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            view.filterTouchesWhenObscured = filteredBefore
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Muestra "••••••abcd": todo oculto menos los últimos 4 caracteres. */
private object LastFourVisible : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        // La máscara tiene el mismo largo que el texto, así que el cursor no se mueve.
        TransformedText(AnnotatedString(SecretRedactor.mask(text.text)), OffsetMapping.Identity)
}

@Composable
private fun Hint(text: String, color: Color) {
    Text(
        text,
        color = color,
        fontSize = 12.sp,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp)
    )
}

@Composable
private fun CheckRow(checked: Boolean, label: String, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable { onChange(!checked) }
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(
                checkedColor = SelectionBlue,
                uncheckedColor = Border
            )
        )
        Text(label, color = TextSecondary, fontSize = 14.sp)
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
