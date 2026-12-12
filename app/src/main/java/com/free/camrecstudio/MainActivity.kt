package com.free.camrecstudio

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.free.camrecstudio.capture.CaptureSettings
import com.free.camrecstudio.capture.MediaPrefs
import com.free.camrecstudio.recording.RecentRecordingsRepo
import com.free.camrecstudio.recording.ScreenRecordService
import com.free.camrecstudio.streaming.Platform
import com.free.camrecstudio.streaming.StreamPrefs
import com.free.camrecstudio.streaming.StreamService
import com.free.camrecstudio.streaming.StreamState
import com.free.camrecstudio.ui.AudioOptions
import com.free.camrecstudio.ui.qualitySummary
import com.free.camrecstudio.ui.LiveScreen
import com.free.camrecstudio.ui.RecentRecordingsRow
import com.free.camrecstudio.ui.SettingsScreen
import com.free.camrecstudio.ui.StreamScreen
import com.free.camrecstudio.ui.theme.Background
import com.free.camrecstudio.ui.theme.CamRecStudioTheme
import com.free.camrecstudio.ui.theme.RecordRed
import com.free.camrecstudio.ui.theme.SelectionBlue
import com.free.camrecstudio.ui.theme.Surface
import com.free.camrecstudio.ui.theme.TextPrimary
import com.free.camrecstudio.ui.theme.TextSecondary
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Pantallas de la app (navegación sencilla por estado). */
private enum class Screen { HOME, STREAM, LIVE, SETTINGS }

/** Para qué pedimos la captura de pantalla. */
private enum class CaptureMode { RECORD, STREAM }

class MainActivity : ComponentActivity() {


    private lateinit var projectionLauncher:
        androidx.activity.result.ActivityResultLauncher<Intent>
    private lateinit var permissionLauncher:
        androidx.activity.result.ActivityResultLauncher<Array<String>>
    private lateinit var overlayLauncher:
        androidx.activity.result.ActivityResultLauncher<Intent>

    // Se llama cuando vuelve del permiso de superposición (para activar la burbuja).
    private var onOverlayResult: (() -> Unit)? = null

    // Qué acción está pendiente cuando el usuario conceda la captura.
    private var captureMode = CaptureMode.RECORD
    private var pendingEndpoint: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        projectionLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                if (captureMode == CaptureMode.RECORD) {
                    startRecordingService(result.resultCode, result.data!!)
                } else {
                    startStreamingService(result.resultCode, result.data!!)
                }
            } else {
                Toast.makeText(this, R.string.capture_denied, Toast.LENGTH_SHORT).show()
            }
        }

        overlayLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {
            // Al volver de Ajustes del sistema, avisamos para refrescar la burbuja.
            onOverlayResult?.invoke()
            onOverlayResult = null
        }

        permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { grants ->
            val micGranted = grants[Manifest.permission.RECORD_AUDIO] != false
            if (micGranted) {
                requestScreenCapture()
            } else {
                Toast.makeText(this, R.string.need_mic_permission, Toast.LENGTH_LONG).show()
            }
        }

        enableEdgeToEdge()
        setContent {
            CamRecStudioTheme {
                AppNavigation()
            }
        }
    }

    @Composable
    private fun AppNavigation() {
        val context = LocalContext.current
        val prefs = remember { StreamPrefs(context) }
        val mediaPrefs = remember { MediaPrefs(context) }
        val captureSettings = remember { CaptureSettings(context) }

        var screen by remember { mutableStateOf(Screen.HOME) }
        var micEnabled by remember { mutableStateOf(mediaPrefs.micEnabled) }
        var internalEnabled by remember { mutableStateOf(mediaPrefs.internalAudioEnabled) }
        var resolution by remember { mutableStateOf(captureSettings.resolution) }
        var fps by remember { mutableStateOf(captureSettings.fps) }
        var bitrateKbps by remember { mutableStateOf(captureSettings.videoBitrateKbps) }
        var bubbleEnabled by remember { mutableStateOf(captureSettings.bubbleEnabled) }
        var facecamEnabled by remember { mutableStateOf(captureSettings.facecamEnabled) }

        val isRecording by ScreenRecordService.isRecording.collectAsState()
        val streamState by StreamService.state.collectAsState()
        val bitrate by StreamService.bitrateKbps.collectAsState()
        val dropped by StreamService.droppedFrames.collectAsState()
        val muted by StreamService.isMuted.collectAsState()
        val streamError by StreamService.errorMessage.collectAsState()

        val failedMsg = stringResource(R.string.stream_failed, streamError ?: "")

        // La navegación de "En vivo" sigue el estado del servicio de streaming.
        LaunchedEffect(streamState) {
            when (streamState) {
                StreamState.CONNECTING, StreamState.LIVE -> screen = Screen.LIVE
                StreamState.FAILED -> {
                    Toast.makeText(context, failedMsg, Toast.LENGTH_LONG).show()
                    if (screen == Screen.LIVE) screen = Screen.STREAM
                }
                StreamState.STOPPED -> {
                    if (screen == Screen.LIVE) screen = Screen.HOME
                }
                StreamState.IDLE -> {}
            }
        }

        val onMicChange: (Boolean) -> Unit = { micEnabled = it; mediaPrefs.micEnabled = it }
        val onInternalChange: (Boolean) -> Unit =
            { internalEnabled = it; mediaPrefs.internalAudioEnabled = it }

        // Resumen de calidad según los ajustes reales (p. ej. "1080p · 60 FPS · micrófono").
        val summary = qualitySummary(resolution, fps, micEnabled, internalEnabled)

        // Al activar la burbuja, si falta el permiso de superposición, lo pedimos.
        val onBubbleChange: (Boolean) -> Unit = { enabled ->
            if (enabled && !android.provider.Settings.canDrawOverlays(context)) {
                onOverlayResult = {
                    val granted = android.provider.Settings.canDrawOverlays(context)
                    bubbleEnabled = granted
                    captureSettings.bubbleEnabled = granted
                }
                requestOverlayPermission()
            } else {
                bubbleEnabled = enabled
                captureSettings.bubbleEnabled = enabled
            }
        }

        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            val pad = Modifier.padding(innerPadding)
            when (screen) {
                Screen.HOME -> HomeScreen(
                    isRecording = isRecording,
                    micEnabled = micEnabled,
                    internalEnabled = internalEnabled,
                    onMicChange = onMicChange,
                    onInternalChange = onInternalChange,
                    onToggleRecording = {
                        if (isRecording) stopRecordingService() else startCapture(CaptureMode.RECORD)
                    },
                    onGoLive = { screen = Screen.STREAM },
                    onOpenSettings = { screen = Screen.SETTINGS },
                    onPlayRecording = { playRecording(it) },
                    qualitySummary = summary,
                    modifier = pad
                )

                Screen.SETTINGS -> SettingsScreen(
                    resolution = resolution,
                    fps = fps,
                    bitrateKbps = bitrateKbps,
                    micEnabled = micEnabled,
                    internalEnabled = internalEnabled,
                    bubbleEnabled = bubbleEnabled,
                    facecamEnabled = facecamEnabled,
                    resolutionOptions = CaptureSettings.RESOLUTIONS,
                    fpsOptions = CaptureSettings.FPS_OPTIONS,
                    bitrateOptions = CaptureSettings.BITRATE_OPTIONS,
                    onResolution = { resolution = it; captureSettings.resolution = it },
                    onFps = { fps = it; captureSettings.fps = it },
                    onBitrate = { bitrateKbps = it; captureSettings.videoBitrateKbps = it },
                    onMicChange = onMicChange,
                    onInternalChange = onInternalChange,
                    onBubbleChange = onBubbleChange,
                    onFacecamChange = { facecamEnabled = it; captureSettings.facecamEnabled = it },
                    onBack = { screen = Screen.HOME },
                    modifier = pad
                )

                Screen.STREAM -> StreamScreen(
                    initialPlatform = prefs.platform,
                    initialServer = prefs.customServer,
                    initialKey = prefs.streamKey,
                    initialRemember = prefs.rememberKey,
                    micEnabled = micEnabled,
                    internalEnabled = internalEnabled,
                    onMicChange = onMicChange,
                    onInternalChange = onInternalChange,
                    qualitySummary = summary,
                    onBack = { screen = Screen.HOME },
                    onStart = { platform, server, key, remember ->
                        // Guardamos la configuración solo en el teléfono.
                        prefs.platform = platform
                        if (platform == Platform.CUSTOM) prefs.customServer = server
                        prefs.rememberKey = remember
                        prefs.streamKey = key

                        pendingEndpoint = Platform.buildEndpoint(server, key)
                        startCapture(CaptureMode.STREAM)
                    },
                    modifier = pad
                )

                Screen.LIVE -> LiveScreen(
                    state = streamState,
                    bitrateKbps = bitrate,
                    droppedFrames = dropped,
                    fps = fps,
                    muted = muted,
                    onMute = { sendStreamAction(StreamService.ACTION_MUTE_TOGGLE) },
                    onStop = { stopStreamingService() },
                    modifier = pad
                )
            }
        }
    }

    /** Pide permisos (micrófono/notificaciones) y luego lanza la captura. */
    private fun startCapture(mode: CaptureMode) {
        captureMode = mode
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Cámara frontal: pedimos permiso de cámara si está activada en Ajustes.
        if (CaptureSettings(this).facecamEnabled &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.CAMERA)
        }

        if (needed.isEmpty()) {
            requestScreenCapture()
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun requestScreenCapture() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(manager.createScreenCaptureIntent())
    }

    /** Abre los Ajustes del sistema para conceder "Mostrar sobre otras apps". */
    private fun requestOverlayPermission() {
        val intent = Intent(
            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            android.net.Uri.parse("package:$packageName")
        )
        overlayLauncher.launch(intent)
    }

    /** Envía una acción (silenciar, etc.) al servicio de transmisión en curso. */
    private fun sendStreamAction(action: String) {
        startService(Intent(this, StreamService::class.java).apply { this.action = action })
    }

    /** Abre una grabación en el reproductor de vídeo del sistema. */
    private fun playRecording(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.no_player, Toast.LENGTH_SHORT).show()
        }
    }

    private fun startRecordingService(resultCode: Int, data: Intent) {
        val m = screenMetrics()
        val intent = Intent(this, ScreenRecordService::class.java).apply {
            action = ScreenRecordService.ACTION_START
            putExtra(ScreenRecordService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenRecordService.EXTRA_DATA, data)
            putExtra(ScreenRecordService.EXTRA_WIDTH, m.first)
            putExtra(ScreenRecordService.EXTRA_HEIGHT, m.second)
            putExtra(ScreenRecordService.EXTRA_DPI, m.third)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopRecordingService() {
        startService(Intent(this, ScreenRecordService::class.java).apply {
            action = ScreenRecordService.ACTION_STOP
        })
    }

    private fun startStreamingService(resultCode: Int, data: Intent) {
        val m = screenMetrics()
        val intent = Intent(this, StreamService::class.java).apply {
            action = StreamService.ACTION_START
            putExtra(StreamService.EXTRA_RESULT_CODE, resultCode)
            putExtra(StreamService.EXTRA_DATA, data)
            putExtra(StreamService.EXTRA_ENDPOINT, pendingEndpoint)
            putExtra(StreamService.EXTRA_WIDTH, m.first)
            putExtra(StreamService.EXTRA_HEIGHT, m.second)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopStreamingService() {
        startService(Intent(this, StreamService::class.java).apply {
            action = StreamService.ACTION_STOP
        })
    }

    /** Tamaño real de la pantalla (ancho, alto, densidad en dpi). */
    @Suppress("DEPRECATION")
    private fun screenMetrics(): Triple<Int, Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            Triple(bounds.width(), bounds.height(), resources.configuration.densityDpi)
        } else {
            val dm = DisplayMetrics()
            windowManager.defaultDisplay.getRealMetrics(dm)
            Triple(dm.widthPixels, dm.heightPixels, dm.densityDpi)
        }
    }
}

@Composable
fun HomeScreen(
    isRecording: Boolean,
    micEnabled: Boolean,
    internalEnabled: Boolean,
    onMicChange: (Boolean) -> Unit,
    onInternalChange: (Boolean) -> Unit,
    onToggleRecording: () -> Unit,
    onGoLive: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayRecording: (Uri) -> Unit,
    qualitySummary: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Grabaciones recientes: se recargan al terminar una grabación.
    val recents by produceState(
        initialValue = emptyList<RecentRecordingsRepo.Item>(),
        isRecording
    ) {
        value = withContext(Dispatchers.IO) { RecentRecordingsRepo.query(context) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        // Botón de Ajustes (engranaje) arriba a la derecha.
        if (!isRecording) {
            Text(
                text = "⚙  ${stringResource(R.string.settings)}",
                color = TextSecondary,
                fontSize = 14.sp,
                modifier = Modifier
                    .align(Alignment.End)
                    .clickable { onOpenSettings() }
                    .padding(8.dp)
            )
        }
        Text(
            text = stringResource(R.string.home_title),
            color = TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.home_subtitle),
            color = TextSecondary,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 48.dp)
        )

        // Botón redondo de grabar / detener.
        Box(
            modifier = Modifier
                .size(140.dp)
                .clip(CircleShape)
                .background(if (isRecording) Surface else RecordRed)
                .clickable { onToggleRecording() },
            contentAlignment = Alignment.Center
        ) {
            if (isRecording) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(RecordRed)
                )
            } else {
                Text(
                    text = stringResource(R.string.record_screen),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (isRecording) {
            RecordingTimer()
        } else {
            Text(
                text = qualitySummary,
                color = TextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 32.dp)
            )

            Spacer48()

            AudioOptions(
                micEnabled = micEnabled,
                internalEnabled = internalEnabled,
                onMicChange = onMicChange,
                onInternalChange = onInternalChange,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer48()

            // Botón "Transmitir en vivo".
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Surface)
                    .border(1.dp, SelectionBlue, RoundedCornerShape(14.dp))
                    .clickable { onGoLive() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.go_live),
                    color = SelectionBlue,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer48()

            RecentRecordingsRow(
                items = recents,
                onPlay = onPlayRecording,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun Spacer48() {
    Box(modifier = Modifier.height(48.dp))
}

@Composable
private fun RecordingTimer() {
    var seconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            seconds += 1
        }
    }
    val text = "%02d:%02d".format(seconds / 60, seconds % 60)
    Text(
        text = "● ${stringResource(R.string.recording)}  $text",
        color = RecordRed,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 32.dp)
    )
}