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
import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.free.camrecstudio.capture.AudioSources
import com.free.camrecstudio.capture.CaptureSettings
import com.free.camrecstudio.capture.MediaPrefs
import com.free.camrecstudio.capture.CaptureService
import com.free.camrecstudio.capture.DeviceHealth
import com.free.camrecstudio.recording.GalleryAccess
import com.free.camrecstudio.recording.RecentRecordingsRepo
import com.free.camrecstudio.security.SecretRedactor
import com.free.camrecstudio.streaming.Platform
import com.free.camrecstudio.streaming.StreamKeyStore
import com.free.camrecstudio.streaming.StreamPrefs
import com.free.camrecstudio.streaming.StreamState
import com.free.camrecstudio.streaming.StreamTarget
import com.free.camrecstudio.ui.rememberElapsedText
import com.free.camrecstudio.ui.AudioOptions
import com.free.camrecstudio.ui.DeviceWarningBanner
import com.free.camrecstudio.ui.qualitySummary
import com.free.camrecstudio.ui.LiveScreen
import com.free.camrecstudio.ui.RecentRecordingsRow
import com.free.camrecstudio.ui.SettingsScreen
import com.free.camrecstudio.ui.StreamRequest
import com.free.camrecstudio.ui.StreamScreen
import com.free.camrecstudio.ui.StreamAlert
import com.free.camrecstudio.ui.StreamAlertBanner
import com.free.camrecstudio.ui.theme.Background
import com.free.camrecstudio.ui.theme.CamRecStudioTheme
import com.free.camrecstudio.ui.theme.RecordRed
import com.free.camrecstudio.ui.theme.SelectionBlue
import com.free.camrecstudio.ui.theme.Surface
import com.free.camrecstudio.ui.theme.TextPrimary
import com.free.camrecstudio.ui.theme.TextSecondary
import android.net.Uri
import androidx.compose.runtime.rememberCoroutineScope
import android.app.RecoverableSecurityException
import android.provider.MediaStore
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pantallas de la app (navegación sencilla por estado). */
private enum class Screen { HOME, STREAM, LIVE, SETTINGS }

class MainActivity : ComponentActivity() {


    private lateinit var projectionLauncher:
        androidx.activity.result.ActivityResultLauncher<Intent>
    private lateinit var permissionLauncher:
        androidx.activity.result.ActivityResultLauncher<Array<String>>
    private lateinit var overlayLauncher:
        androidx.activity.result.ActivityResultLauncher<Intent>

    // Pantalla del sistema para confirmar el borrado de un vídeo que ya no es "nuestro".
    private lateinit var deleteLauncher:
        androidx.activity.result.ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>
    private var pendingSystemDelete: Uri? = null

    // Cambia cada vez que se borra un vídeo, para recargar "Grabaciones recientes".
    private var recentsVersion by mutableIntStateOf(0)

    // Permiso de galería para ver grabaciones de instalaciones anteriores.
    private lateinit var galleryLauncher:
        androidx.activity.result.ActivityResultLauncher<Array<String>>
    private var galleryAccess by mutableStateOf(GalleryAccess.NONE)

    // Se llama cuando vuelve del permiso de superposición (para activar la burbuja).
    private var onOverlayResult: (() -> Unit)? = null

    // Qué hacer cuando el usuario conceda la captura de pantalla.
    // Las URLs con clave viven solo en memoria y se borran en cuanto se usan.
    //
    // pendingRecord y pendingIsStream se guardan si Android recrea la pantalla
    // (p. ej. al girar el teléfono con el aviso de captura abierto). La URL con
    // la clave NO se guarda nunca: si se pierde, pedimos volver a intentarlo
    // en vez de empezar algo distinto de lo que el usuario pidió.
    private var pendingRecord = true
    private var pendingIsStream = false
    private var pendingTargets: List<StreamTarget> = emptyList()

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_PENDING_RECORD, pendingRecord)
        outState.putBoolean(STATE_PENDING_IS_STREAM, pendingIsStream)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            pendingRecord = it.getBoolean(STATE_PENDING_RECORD, true)
            pendingIsStream = it.getBoolean(STATE_PENDING_IS_STREAM, false)
        }

        projectionLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                if (pendingIsStream && pendingTargets.isEmpty()) {
                    // La pantalla se recreó y la clave (que solo vive en memoria) se perdió.
                    Toast.makeText(this, R.string.stream_retry, Toast.LENGTH_LONG).show()
                } else {
                    startCaptureService(result.resultCode, result.data!!)
                }
            } else {
                Toast.makeText(this, R.string.capture_denied, Toast.LENGTH_SHORT).show()
            }
            pendingTargets = emptyList()
        }

        overlayLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {
            // Al volver de Ajustes del sistema, avisamos para refrescar la burbuja.
            onOverlayResult?.invoke()
            onOverlayResult = null
        }

        deleteLauncher = registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            val uri = pendingSystemDelete
            pendingSystemDelete = null
            if (result.resultCode == Activity.RESULT_OK && uri != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // Android 11+: el sistema ya lo borró.
                    onRecordingDeleted()
                } else {
                    // Android 10: ahora tenemos permiso, lo borramos nosotros.
                    deleteRecording(uri)
                }
            }
        }

        galleryLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            galleryAccess = GalleryAccess.current(this)
            if (galleryAccess == GalleryAccess.NONE) {
                Toast.makeText(this, R.string.gallery_denied, Toast.LENGTH_LONG).show()
            }
            recentsVersion++ // recargar la lista con los vídeos que ahora vemos
        }

        permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { grants ->
            val micGranted = grants[Manifest.permission.RECORD_AUDIO] != false
            // Android 9 o menor: sin este permiso no se puede escribir en Movies/CamRecStudio.
            val storageGranted = grants[Manifest.permission.WRITE_EXTERNAL_STORAGE] != false
            if (!storageGranted) {
                pendingTargets = emptyList()
                Toast.makeText(this, R.string.need_storage_permission, Toast.LENGTH_LONG).show()
            } else if (micGranted) {
                requestScreenCapture()
            } else {
                pendingTargets = emptyList()
                Toast.makeText(this, R.string.need_mic_permission, Toast.LENGTH_LONG).show()
            }
        }

        galleryAccess = GalleryAccess.current(this)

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
        val keyStore = remember { StreamKeyStore(context) }
        val scope = rememberCoroutineScope()
        val mediaPrefs = remember { MediaPrefs(context) }
        val captureSettings = remember { CaptureSettings(context) }

        // rememberSaveable: al girar el teléfono no se vuelve a Inicio.
        var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
        var toDelete by remember { mutableStateOf<Uri?>(null) }
        var micEnabled by remember { mutableStateOf(mediaPrefs.micEnabled) }
        var internalEnabled by remember { mutableStateOf(mediaPrefs.internalAudioEnabled) }
        var resolution by remember { mutableStateOf(captureSettings.resolution) }
        var fps by remember { mutableStateOf(captureSettings.fps) }
        var bitrateKbps by remember { mutableStateOf(captureSettings.videoBitrateKbps) }
        var orientation by remember { mutableStateOf(captureSettings.orientation) }
        var adaptiveBitrate by remember { mutableStateOf(captureSettings.adaptiveBitrate) }
        var bubbleEnabled by remember { mutableStateOf(captureSettings.bubbleEnabled) }
        var facecamEnabled by remember { mutableStateOf(captureSettings.facecamEnabled) }

        val isRecording by CaptureService.isRecording.collectAsState()
        val streamingSession by CaptureService.isStreamingSession.collectAsState()
        val streamState by CaptureService.streamState.collectAsState()
        val bitrate by CaptureService.bitrateKbps.collectAsState()
        val dropped by CaptureService.droppedFrames.collectAsState()
        val realFps by CaptureService.realFps.collectAsState()
        val reducedKbps by CaptureService.reducedBitrateKbps.collectAsState()
        val deviceHealth by CaptureService.deviceHealth.collectAsState()
        val muted by CaptureService.isMuted.collectAsState()
        val micActive by CaptureService.micActive.collectAsState()
        val streamError by CaptureService.errorMessage.collectAsState()
        val liveClock by CaptureService.liveClock.collectAsState()
        val destinationStatus by CaptureService.destinationStatus.collectAsState()

        // Una sola vez: pasar la clave antigua (texto plano) al almacén cifrado.
        LaunchedEffect(Unit) { keyStore.migrateLegacy(prefs) }

        // Aviso arriba cuando una transmisión falla (clave rechazada, conexión caída...).
        // Son avisos de un solo uso: al girar el teléfono no se repiten.
        var streamAlert by remember { mutableStateOf<StreamAlert?>(null) }
        LaunchedEffect(Unit) {
            CaptureService.problems.collect { p ->
                // El motivo ya viene sin claves; aun así lo filtramos otra vez.
                streamAlert = StreamAlert(p.copy(reason = SecretRedactor.redact(p.reason)))
            }
        }

        // La pantalla "En vivo" sigue el estado del servicio de captura.
        LaunchedEffect(streamState, streamingSession) {
            val streamActive =
                streamState == StreamState.CONNECTING || streamState == StreamState.LIVE
            when {
                streamActive -> screen = Screen.LIVE
                // Se cayó la transmisión pero la grabación sigue: nos quedamos aquí.
                screen == Screen.LIVE && streamingSession -> {}
                screen == Screen.LIVE ->
                    screen = if (streamState == StreamState.FAILED) Screen.STREAM else Screen.HOME
            }
        }

        // Tecla o gesto "atrás" del sistema: desde Transmitir o Ajustes vuelve a Inicio,
        // igual que el enlace "‹ Atrás". En Inicio y En vivo, Android hace lo normal
        // (salir o mandar la app al fondo; la grabación/transmisión sigue en el servicio).
        BackHandler(enabled = screen == Screen.STREAM || screen == Screen.SETTINGS) {
            screen = Screen.HOME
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

        // Confirmación antes de borrar un vídeo.
        toDelete?.let { uri ->
            AlertDialog(
                onDismissRequest = { toDelete = null },
                title = { Text(stringResource(R.string.delete_title)) },
                text = { Text(stringResource(R.string.delete_message)) },
                confirmButton = {
                    TextButton(onClick = { toDelete = null; deleteRecording(uri) }) {
                        Text(stringResource(R.string.delete), color = RecordRed)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { toDelete = null }) {
                        Text(stringResource(R.string.cancel), color = SelectionBlue)
                    }
                },
                containerColor = Surface,
                titleContentColor = TextPrimary,
                textContentColor = TextSecondary
            )
        }

        Box(Modifier.fillMaxSize()) {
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
                        if (isRecording) stopCaptureService()
                        else startCapture(record = true, targets = emptyList())
                    },
                    onGoLive = { screen = Screen.STREAM },
                    onOpenSettings = { screen = Screen.SETTINGS },
                    onPlayRecording = { playRecording(it) },
                    onShareRecording = { shareRecording(it) },
                    onDeleteRecording = { toDelete = it },
                    recentsVersion = recentsVersion,
                    galleryAccess = galleryAccess,
                    onRequestGallery = { requestGalleryAccess() },
                    qualitySummary = summary,
                    deviceHealth = deviceHealth,
                    modifier = pad
                )

                Screen.SETTINGS -> SettingsScreen(
                    resolution = resolution,
                    fps = fps,
                    bitrateKbps = bitrateKbps,
                    orientation = orientation,
                    adaptiveBitrate = adaptiveBitrate,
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
                    onOrientation = { orientation = it; captureSettings.orientation = it },
                    onAdaptiveChange = {
                        adaptiveBitrate = it; captureSettings.adaptiveBitrate = it
                    },
                    onMicChange = onMicChange,
                    onInternalChange = onInternalChange,
                    onBubbleChange = onBubbleChange,
                    onFacecamChange = { facecamEnabled = it; captureSettings.facecamEnabled = it },
                    onBack = { screen = Screen.HOME },
                    modifier = pad
                )

                Screen.STREAM -> StreamScreen(
                    prefs = prefs,
                    keyStore = keyStore,
                    micEnabled = micEnabled,
                    internalEnabled = internalEnabled,
                    onMicChange = onMicChange,
                    onInternalChange = onInternalChange,
                    qualitySummary = summary,
                    onBack = { screen = Screen.HOME },
                    onStart = { req: StreamRequest ->
                        // Configuración no secreta: solo en el teléfono.
                        prefs.platforms = req.destinations.map { it.platform }
                        prefs.platform = req.destinations.first().platform
                        req.destinations.forEach { prefs.setServer(it.platform, it.server) }
                        prefs.rememberKey = req.rememberKey
                        prefs.alsoRecord = req.alsoRecord

                        // A partir de aquí las claves se ocultan en cualquier log o error.
                        req.destinations.forEach { SecretRedactor.register(it.key) }
                        // Cada clave: cifrada si "Recordar" está marcado; si no, se borra.
                        scope.launch {
                            var saveFailed = false
                            req.destinations.forEach { d ->
                                if (req.rememberKey) {
                                    if (!keyStore.save(d.platform, d.key)) saveFailed = true
                                } else {
                                    keyStore.clear(d.platform)
                                }
                            }
                            if (saveFailed) {
                                Toast.makeText(
                                    context, R.string.key_save_failed, Toast.LENGTH_LONG
                                ).show()
                            }
                        }

                        startCapture(
                            record = req.alsoRecord,
                            targets = req.destinations.map {
                                StreamTarget(it.platform, Platform.buildEndpoint(it.server, it.key))
                            }
                        )
                    },
                    modifier = pad
                )

                Screen.LIVE -> LiveScreen(
                    state = streamState,
                    bitrateKbps = bitrate,
                    droppedFrames = dropped,
                    fps = realFps,
                    muted = muted,
                    micActive = micActive,
                    isRecording = isRecording,
                    errorMessage = streamError,
                    reducedBitrateKbps = reducedKbps,
                    deviceHealth = deviceHealth,
                    liveClock = liveClock,
                    destinations = destinationStatus,
                    onMute = { sendCaptureAction(CaptureService.ACTION_MUTE_TOGGLE) },
                    onStop = { stopCaptureService() },
                    modifier = pad
                )
            }
        }

        // Encima de todo, pegado arriba.
        StreamAlertBanner(
            alert = streamAlert,
            onDismiss = { streamAlert = null },
            modifier = Modifier.align(Alignment.TopCenter)
        )
        }
    }

    /**
     * Pide permisos (micrófono/notificaciones) y luego lanza la captura.
     * record = grabar MP4; targets = destinos con su URL con clave (vacío = no transmitir).
     * Solo grabar, solo transmitir (a 1 o 2 plataformas) o ambos.
     */
    private fun startCapture(record: Boolean, targets: List<StreamTarget>) {
        pendingRecord = record
        pendingIsStream = targets.isNotEmpty()
        pendingTargets = targets
        val needed = mutableListOf<String>()
        // El micrófono solo hace falta si se captura audio (micrófono o interno).
        if (AudioSources.wantsAudio(MediaPrefs(this)) &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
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
        // Android 7–9: para guardar el MP4 en Movies/CamRecStudio hace falta este permiso.
        if (record && Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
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

    /** Envía una acción (silenciar, etc.) al servicio de captura en curso. */
    private fun sendCaptureAction(action: String) {
        startService(Intent(this, CaptureService::class.java).apply { this.action = action })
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

    override fun onResume() {
        super.onResume()
        // El usuario pudo cambiar el permiso de galería en los Ajustes del sistema.
        val now = GalleryAccess.current(this)
        if (now != galleryAccess) {
            galleryAccess = now
            recentsVersion++
        }
    }

    /** Pide el permiso de galería (solo cuando el usuario toca el enlace). */
    private fun requestGalleryAccess() {
        galleryLauncher.launch(GalleryAccess.permissions())
    }

    /** Abre el menú "Compartir" de Android con el vídeo (solo se da permiso de lectura). */
    private fun shareRecording(uri: Uri) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            // ClipData hace que el permiso de lectura llegue también al menú de
            // compartir, que así muestra el nombre y la miniatura del vídeo.
            clipData = android.content.ClipData.newUri(contentResolver, "video", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(send, getString(R.string.share_chooser)))
        } catch (e: Exception) {
            Toast.makeText(this, R.string.no_share_app, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Borra un vídeo de Movies/CamRecStudio.
     * Si Android no nos deja (el vídeo ya no es "nuestro", p. ej. tras reinstalar
     * la app), pedimos confirmación con la pantalla del sistema.
     */
    private fun deleteRecording(uri: Uri) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    if (contentResolver.delete(uri, null, null) > 0) DeleteResult.Deleted
                    else DeleteResult.Failed
                } catch (e: SecurityException) {
                    DeleteResult.NeedsSystem(e)
                }
            }
            when (result) {
                DeleteResult.Deleted -> onRecordingDeleted()
                DeleteResult.Failed ->
                    Toast.makeText(this@MainActivity, R.string.delete_failed, Toast.LENGTH_SHORT).show()
                is DeleteResult.NeedsSystem -> askSystemToDelete(uri, result.error)
            }
        }
    }

    private fun askSystemToDelete(uri: Uri, error: SecurityException) {
        val sender = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                MediaStore.createDeleteRequest(contentResolver, listOf(uri)).intentSender
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && error is RecoverableSecurityException ->
                error.userAction.actionIntent.intentSender
            else -> null
        }
        if (sender == null) {
            Toast.makeText(this, R.string.delete_failed, Toast.LENGTH_SHORT).show()
            return
        }
        pendingSystemDelete = uri
        deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    private fun onRecordingDeleted() {
        recentsVersion++
        Toast.makeText(this, R.string.deleted_toast, Toast.LENGTH_SHORT).show()
    }

    private sealed interface DeleteResult {
        data object Deleted : DeleteResult
        data object Failed : DeleteResult
        data class NeedsSystem(val error: SecurityException) : DeleteResult
    }

    private fun startCaptureService(resultCode: Int, data: Intent) {
        val m = screenMetrics()
        val intent = Intent(this, CaptureService::class.java).apply {
            action = CaptureService.ACTION_START
            putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(CaptureService.EXTRA_DATA, data)
            putExtra(CaptureService.EXTRA_WIDTH, m.first)
            putExtra(CaptureService.EXTRA_HEIGHT, m.second)
            putExtra(CaptureService.EXTRA_RECORD, pendingRecord)
            if (pendingTargets.isNotEmpty()) {
                putStringArrayListExtra(
                    CaptureService.EXTRA_PLATFORMS,
                    ArrayList(pendingTargets.map { it.platform.name })
                )
                putStringArrayListExtra(
                    CaptureService.EXTRA_ENDPOINTS,
                    ArrayList(pendingTargets.map { it.endpoint })
                )
            }
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopCaptureService() {
        sendCaptureAction(CaptureService.ACTION_STOP)
    }

    private companion object {
        const val STATE_PENDING_RECORD = "pending_record"
        const val STATE_PENDING_IS_STREAM = "pending_is_stream"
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
    onShareRecording: (Uri) -> Unit,
    onDeleteRecording: (Uri) -> Unit,
    recentsVersion: Int,
    galleryAccess: GalleryAccess,
    onRequestGallery: () -> Unit,
    qualitySummary: String,
    deviceHealth: DeviceHealth?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Grabaciones recientes: se recargan al terminar una grabación o al borrar una.
    val recents by produceState(
        initialValue = emptyList<RecentRecordingsRepo.Item>(),
        isRecording,
        recentsVersion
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
            Box(Modifier.height(24.dp))
            DeviceWarningBanner(deviceHealth)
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
                onShare = onShareRecording,
                onDelete = onDeleteRecording,
                modifier = Modifier.fillMaxWidth()
            )

            // Ver grabaciones de instalaciones anteriores (pide permiso de galería).
            if (galleryAccess != GalleryAccess.FULL) {
                Text(
                    text = stringResource(
                        if (galleryAccess == GalleryAccess.PARTIAL) R.string.gallery_choose_more
                        else R.string.gallery_show_older
                    ),
                    color = SelectionBlue,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .align(Alignment.Start)
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onRequestGallery() }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun Spacer48() {
    Box(modifier = Modifier.height(48.dp))
}

@Composable
private fun RecordingTimer() {
    // El tiempo sale del reloj del servicio: no se reinicia al salir y volver a la app.
    val clock by CaptureService.recordingClock.collectAsState()
    val text = rememberElapsedText(clock)
    val paused by CaptureService.isPaused.collectAsState()
    Text(
        text = if (paused) {
            "❚❚ ${stringResource(R.string.paused)}  $text"
        } else {
            "● ${stringResource(R.string.recording)}  $text"
        },
        color = if (paused) TextSecondary else RecordRed,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 32.dp)
    )
}