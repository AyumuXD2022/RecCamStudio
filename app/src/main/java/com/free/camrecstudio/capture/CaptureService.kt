package com.free.camrecstudio.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.free.camrecstudio.MainActivity
import com.free.camrecstudio.R
import com.free.camrecstudio.recording.RecordingConfig
import com.free.camrecstudio.recording.RecordingOutput
import com.free.camrecstudio.security.SafeLog
import com.free.camrecstudio.security.SecretRedactor
import com.free.camrecstudio.streaming.ConnectionErrors
import com.free.camrecstudio.streaming.DestinationStatus
import com.free.camrecstudio.streaming.Destinations
import com.free.camrecstudio.streaming.Platform
import com.free.camrecstudio.streaming.StreamProblem
import com.free.camrecstudio.streaming.StreamState
import com.free.camrecstudio.streaming.StreamTarget
import com.pedro.common.ConnectChecker
import com.pedro.common.StreamingStatsReport
import com.pedro.encoder.TimestampMode
import com.pedro.encoder.input.sources.audio.AudioSource
import com.pedro.encoder.input.sources.video.NoVideoSource
import com.pedro.library.multiple.MultiStream
import com.pedro.library.multiple.MultiType
import com.pedro.library.util.QueueAwareBitrateAdapter
import com.pedro.library.util.streamclient.RtmpStreamClient
import com.pedro.library.util.streamclient.StreamBaseClient
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Servicio en primer plano que captura la pantalla y el audio UNA sola vez
 * (H.264 + AAC por hardware con RootEncoder) y reparte lo codificado a:
 *  - un MP4 en Movies/CamRecStudio (si se pidió grabar), y/o
 *  - hasta [Destinations.MAX_DESTINATIONS] transmisiones RTMP/RTMPS a la vez
 *    (p. ej. YouTube y Twitch), cada una con su propia conexión ([MultiStream]).
 *
 * Cada destino es independiente: si uno se cae, los demás y la grabación
 * siguen. RootEncoder mantiene los codificadores encendidos mientras quede
 * un destino o una grabación, así que el MP4 sigue sin cortes.
 *
 * Bitrate adaptativo: cada destino tiene su [QueueAwareBitrateAdapter], que mira
 * su cola de envío; si se acumulan datos (la red no da abasto) pide bajar el
 * bitrate, y subirlo poco a poco cuando la red mejora. Como hay UNA sola
 * codificación, se usa lo que pide el destino más lento (y el MP4 también baja
 * mientras tanto); si se caen todos, el bitrate vuelve al máximo para que la
 * grabación siga a calidad completa.
 *
 * Batería y calor: [DeviceHealthMonitor] vigila el teléfono durante la sesión.
 * Avisa en pantalla y con una notificación silenciosa (para que no salga en el
 * vídeo ni se oiga), y si la batería llega al 3 % sin cargador detiene y guarda
 * la grabación antes de que el teléfono se apague y el MP4 quede dañado.
 *
 * Pausa (solo al grabar sin transmitir): se detienen la captura de pantalla
 * ([PausableScreenSource]) y el audio ([PausableAudioSource]). Sin cuadros ni
 * sonido, los codificadores no trabajan y el micrófono se apaga. Al reanudar,
 * RootEncoder resta el tiempo pausado, así que el MP4 sigue sin hueco.
 *
 * Orden obligatorio en Android 14+: primero pasar a primer plano y luego
 * crear el MediaProjection.
 */
class CaptureService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())

    private var multiStream: MultiStream? = null
    // Los destinos de esta sesión (vacío si solo se graba).
    private var destinations: List<Destination> = emptyList()
    private var audioSource: AudioSource? = null
    // Envoltorios que permiten pausar sin cortar la grabación.
    private var screenSource: PausableScreenSource? = null
    private var pausableAudio: PausableAudioSource? = null
    private var bubble: FloatingBubbleController? = null
    private var facecam: FaceCamController? = null
    private var output: RecordingOutput? = null
    private var stopping = false

    // Bitrate del ajuste y el que tiene ahora el codificador.
    private var maxBitrateBps = 0
    private var currentBitrateBps = 0
    // Cuándo llegó el último dato de FPS (para saber si la pantalla está quieta).
    @Volatile private var lastFpsAtMs = 0L

    /**
     * El contador de FPS solo avisa cuando llega un cuadro. Si la pantalla está
     * quieta (o en pausa) y no sale ninguno en 2 s, de verdad son 0 FPS.
     * Se revisa cada segundo mientras dura la sesión.
     */
    private val fpsWatchdog = object : Runnable {
        override fun run() {
            if (stopping || multiStream == null) return
            if (SystemClock.elapsedRealtime() - lastFpsAtMs > FPS_STALE_MS) _realFps.value = 0
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    // Batería y calor.
    private var healthMonitor: DeviceHealthMonitor? = null
    private var alertedLowBattery = false
    private var alertedHeat = HeatLevel.NORMAL

    /** Android cortó la captura de pantalla por su cuenta (llega en otro hilo). */
    private val projectionStoppedCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            mainHandler.post {
                if (!stopping && multiStream != null) {
                    SafeLog.w(TAG, "El sistema detuvo la captura de pantalla")
                    stopAll(keepFailedState = false)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val data = getProjectionData(intent)
                val record = intent.getBooleanExtra(EXTRA_RECORD, false)
                // Las URLs con clave solo viven en memoria: nunca se guardan ni se registran.
                val targets = readTargets(intent)
                if (data != null && (record || targets.isNotEmpty()) && multiStream == null) {
                    start(
                        resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0),
                        data = data,
                        width = intent.getIntExtra(EXTRA_WIDTH, 720),
                        height = intent.getIntExtra(EXTRA_HEIGHT, 1280),
                        record = record,
                        targets = targets
                    )
                } else if (multiStream == null) {
                    stopSelf()
                }
            }
            ACTION_STOP -> stopAll(keepFailedState = false)
            ACTION_MUTE_TOGGLE -> toggleMute()
            ACTION_PAUSE_TOGGLE -> togglePause()
        }
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun getProjectionData(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_DATA)
        }
    }

    /**
     * Destinos que mandó la pantalla: dos listas paralelas (plataforma y URL con
     * clave). Nunca más de [Destinations.MAX_DESTINATIONS], ni repetidos.
     */
    private fun readTargets(intent: Intent): List<StreamTarget> {
        val platforms = intent.getStringArrayListExtra(EXTRA_PLATFORMS).orEmpty()
        val endpoints = intent.getStringArrayListExtra(EXTRA_ENDPOINTS).orEmpty()
        return platforms.zip(endpoints)
            .mapNotNull { (name, url) ->
                val p = runCatching { Platform.valueOf(name) }.getOrNull()
                if (p == null || url.isBlank()) null else StreamTarget(p, url)
            }
            .distinctBy { it.platform }
            .take(Destinations.MAX_DESTINATIONS)
    }

    // ---------------------------------------------------------------- inicio

    private fun start(
        resultCode: Int,
        data: Intent,
        width: Int,
        height: Int,
        record: Boolean,
        targets: List<StreamTarget>
    ) {
        val settings = CaptureSettings(this)
        val useFacecam = settings.facecamEnabled && hasCameraPermission()
        val useAudio = AudioSources.wantsAudio(MediaPrefs(this))
        val streaming = targets.isNotEmpty()
        stopping = false

        startForegroundWithNotification(useFacecam, useAudio, notificationText(record, streaming))

        destinations = targets.mapIndexed { i, t -> Destination(i, t.platform) }
        publishDestinations()
        _streamState.value = if (streaming) StreamState.CONNECTING else StreamState.IDLE
        _errorMessage.value = null
        _bitrateKbps.value = 0
        _droppedFrames.value = 0
        _realFps.value = 0
        lastFpsAtMs = 0L
        _isStreamingSession.value = streaming

        try {
            // Primero la orientación elegida (solo intercambia lados) y luego la resolución.
            val (oWidth, oHeight) = settings.orientation.apply(width, height)
            val (vWidth, vHeight) =
                RecordingConfig.scaleToTarget(oWidth, oHeight, settings.resolution)

            val projectionManager =
                getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, data)
                ?: run {
                    fail(getString(R.string.capture_denied), streaming)
                    return
                }

            // Fuente de audio según las opciones (mic / interno / mezcla / ninguno).
            val audio = AudioSources.build(MediaPrefs(this), projection)
            audioSource = audio.source // la fuente real: para silenciar el micrófono
            _micActive.value = audio.usesMic
            val audioWrapper = PausableAudioSource(audio.source)
            pausableAudio = audioWrapper

            // Un único MultiStream = una única codificación para el MP4 y para
            // cada destino RTMP (uno por plataforma, cada uno con su conexión).
            // MultiStream (y no GenericStream) porque deja activar la verificación
            // del servidor en RTMPS en cada destino (ver más abajo).
            // Exige al menos un "oyente": si solo se graba, va uno que no hace nada.
            val checkers: Array<ConnectChecker> =
                if (destinations.isEmpty()) arrayOf(NoStreamChecker)
                else destinations.toTypedArray()
            val stream = MultiStream(
                applicationContext, checkers, null, null, null, NoVideoSource(), audioWrapper
            )
            multiStream = stream
            // RTMPS: comprobar que el certificado sea DEL servidor al que nos
            // conectamos (no solo que sea válido). Sin esto, en una red wifi hostil
            // alguien con un certificado de otro dominio podría hacerse pasar por
            // YouTube y quedarse con la clave. RootEncoder lo trae apagado.
            // Conversión estricta (as): si fallara, mejor no transmitir que hacerlo
            // sin verificar.
            destinations.forEach { d ->
                (stream.getStreamClient(MultiType.RTMP, d.index) as RtmpStreamClient)
                    .setTlsHostVerification(true)
            }
            // Tiempos según el reloj real (es el valor por defecto; lo fijamos por si
            // cambia): así, tras una pausa, audio y vídeo siguen sincronizados.
            stream.setTimestampMode(TimestampMode.CLOCK, TimestampMode.CLOCK)
            // FPS reales: RootEncoder cuenta cada segundo los cuadros que salen
            // del codificador (llega desde su hilo; StateFlow lo admite).
            stream.setFpsListener { fps ->
                lastFpsAtMs = SystemClock.elapsedRealtime()
                _realFps.value = fps
            }
            lastFpsAtMs = SystemClock.elapsedRealtime()
            mainHandler.removeCallbacks(fpsWatchdog)
            mainHandler.postDelayed(fpsWatchdog, FPS_STALE_MS)
            // Si Android corta la captura (botón "Dejar de compartir" de la barra de
            // estado, bloquear el teléfono en Android 14+...), lo detenemos todo y
            // guardamos el vídeo; si no, seguiría "grabando" una imagen congelada.
            val screen = PausableScreenSource(applicationContext, projection, projectionStoppedCallback)
            screenSource = screen
            stream.changeVideoSource(screen)

            val videoReady = stream.prepareVideo(
                vWidth, vHeight, settings.videoBitrateBps,
                fps = settings.fps, rotation = 0
            )
            // Siempre: RootEncoder arranca el codificador de audio aunque se elija
            // "sin audio" (en ese caso la fuente es SilentAudioSource).
            val audioReady = stream.prepareAudio(
                RecordingConfig.AUDIO_SAMPLE_RATE, true, RecordingConfig.AUDIO_BITRATE,
                echoCanceler = true, noiseSuppressor = true
            )

            if (!videoReady || !audioReady) {
                fail(getString(R.string.record_error), streaming)
                return
            }

            if (useFacecam) {
                facecam = FaceCamController(this).also { it.attach(stream.getGlInterface()) }
            }

            if (record) {
                val out = RecordingOutput(this)
                output = out
                out.startRecording(stream)
                _recordingClock.value = ElapsedClock.startedNow()
                _isRecording.value = true
            }

            maxBitrateBps = settings.videoBitrateBps
            currentBitrateBps = maxBitrateBps
            // Cada destino se conecta por su cuenta. El primero enciende los
            // codificadores; los demás solo abren su conexión.
            targets.forEachIndexed { i, target ->
                val d = destinations[i]
                if (settings.adaptiveBitrate) {
                    d.adapter = QueueAwareBitrateAdapter(
                        maxBitrateBps,
                        minAdaptiveBitrate(maxBitrateBps)
                    ) { bps ->
                        d.wantedBps = bps
                        applyEncoderBitrate()
                    }
                }
                d.client()?.setReTries(MAX_RETRIES)
                stream.startStream(MultiType.RTMP, d.index, target.endpoint)
            }

            _isMuted.value = false
            _isPaused.value = false
            showBubbleIfEnabled(
                settings,
                canPause = record && !streaming,
                canMute = audio.usesMic
            )
            alertedLowBattery = false
            alertedHeat = HeatLevel.NORMAL
            healthMonitor = DeviceHealthMonitor(this) { onDeviceHealth(it) }.also { it.start() }
        } catch (e: Exception) {
            SafeLog.e(TAG, "No se pudo iniciar la captura", e)
            fail(e.message ?: getString(R.string.record_error), streaming)
        }
    }

    // ------------------------------------------------------- caída / parada

    /** Falla total al arrancar: se detiene todo. */
    private fun fail(message: String, streaming: Boolean) {
        _errorMessage.value = SecretRedactor.redact(message)
        if (streaming) {
            _problems.tryEmit(StreamProblem(null, false, _errorMessage.value.orEmpty()))
            _streamState.value = StreamState.FAILED
        } else {
            Toast.makeText(this, R.string.record_error, Toast.LENGTH_LONG).show()
        }
        stopAll(keepFailedState = true)
    }

    /**
     * Un destino se cayó (o rechazó la clave): solo se corta ESE destino.
     * Los demás siguen. Si era el último: con grabación, el MP4 sigue;
     * sin grabación, se detiene todo.
     * Debe llamarse en el hilo principal.
     */
    private fun onDestinationLost(dest: Destination, reason: String, keyRejected: Boolean = false) {
        val stream = multiStream ?: return
        if (stopping || dest.stopped) return

        dest.stopped = true
        dest.state = StreamState.FAILED
        dest.error = SecretRedactor.redact(reason)
        dest.kbps = 0
        dest.adapter = null
        dest.wantedBps = 0
        _errorMessage.value = dest.error
        _problems.tryEmit(
            StreamProblem(
                platform = dest.platform,
                keyRejected = keyRejected,
                reason = dest.error.orEmpty(),
                othersContinue = destinations.any { it !== dest && !it.stopped }
            )
        )
        SafeLog.w(TAG, "Transmisión caída (${dest.platform.name}): $reason")
        try {
            // Si es el último destino y se graba, RootEncoder NO apaga los codificadores.
            stream.stopStream(MultiType.RTMP, dest.index)
        } catch (e: Exception) {
            SafeLog.w(TAG, "Error al cortar la transmisión", e)
        }

        if (destinations.any { !it.stopped }) {
            // Quedan otros destinos: ya no hay que esperar al que se cayó.
            applyEncoderBitrate()
            publishDestinations()
            return
        }

        // Se cayeron todos.
        _liveClock.value = null
        publishDestinations() // estado general: FAILED
        if (_isRecording.value) {
            // Sin transmisión ya no hace falta ahorrar: la grabación vuelve a calidad completa.
            applyEncoderBitrate()
            updateNotification(getString(R.string.notif_stream_lost_recording))
        } else {
            stopAll(keepFailedState = true)
        }
    }

    /** Publica cómo va cada destino y el resumen general, para la interfaz. */
    private fun publishDestinations() {
        val list = destinations.map { DestinationStatus(it.platform, it.state, it.kbps, it.error) }
        _destinations.value = list
        if (list.isNotEmpty()) _streamState.value = Destinations.overall(list.map { it.state })
        // Bitrate total que sale del teléfono y cuadros perdidos sumando todos los destinos.
        _bitrateKbps.value = destinations.filter { it.state == StreamState.LIVE }.sumOf { it.kbps }
        _droppedFrames.value = destinations.sumOf { it.dropped }
    }

    /**
     * Detiene todo (transmisión + grabación) y guarda el MP4.
     * @param keepFailedState deja el estado FAILED para que la interfaz
     *   muestre el error; si es una parada normal, el estado pasa a STOPPED.
     */
    private fun stopAll(keepFailedState: Boolean) {
        if (stopping) return
        stopping = true
        mainHandler.removeCallbacks(fpsWatchdog)
        healthMonitor?.stop()
        healthMonitor = null

        bubble?.hide()
        bubble = null
        facecam?.release() // cerrar la cámara antes de liberar el stream
        facecam = null
        multiStream?.let { stream ->
            // Cada destino por separado: stopStream() sin número no desconecta a nadie.
            destinations.filter { !it.stopped }.forEach { d ->
                d.stopped = true
                try {
                    stream.stopStream(MultiType.RTMP, d.index)
                } catch (e: Exception) {
                    SafeLog.w(TAG, "Error al cortar ${d.platform.name}", e)
                }
            }
            try {
                if (stream.isRecording) stream.stopRecord()
                stream.release()
            } catch (e: Exception) {
                SafeLog.w(TAG, "Error al detener la captura", e)
            }
        }
        multiStream = null
        destinations = emptyList()
        _destinations.value = emptyList()
        audioSource = null
        screenSource = null
        pausableAudio = null

        // Guardamos el archivo ANTES de avisar que terminó, para que la lista
        // de "grabaciones recientes" lo encuentre al instante.
        if (output?.publish() == true) {
            Toast.makeText(this, R.string.saved_toast, Toast.LENGTH_LONG).show()
        }
        output = null

        _isRecording.value = false
        _isPaused.value = false
        _isMuted.value = false
        _micActive.value = false
        _recordingClock.value = null
        _liveClock.value = null
        _bitrateKbps.value = 0
        _droppedFrames.value = 0
        _realFps.value = 0
        _isStreamingSession.value = false
        _reducedBitrateKbps.value = null
        _deviceHealth.value = null
        notificationManager().cancel(ALERT_NOTIFICATION_ID)
        if (!keepFailedState && _streamState.value != StreamState.IDLE) {
            _streamState.value = StreamState.STOPPED
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ------------------------------------------------------ bitrate adaptativo

    /**
     * Pone en el codificador lo que pide el destino EN VIVO más lento
     * (o el máximo si ninguno pide menos). Hilo principal.
     */
    private fun applyEncoderBitrate() {
        val wanted = destinations
            .filter { it.state == StreamState.LIVE && it.adapter != null }
            .map { it.wantedBps }
        applyBitrate(Destinations.encoderBitrate(wanted, maxBitrateBps))
    }

    /** Cambia el bitrate del codificador sin detenerlo (afecta a MP4 y transmisión). */
    private fun applyBitrate(bps: Int) {
        val stream = multiStream ?: return
        if (bps <= 0 || bps == currentBitrateBps) return
        try {
            stream.setVideoBitrateOnFly(bps)
            currentBitrateBps = bps
        } catch (e: Exception) {
            SafeLog.w(TAG, "No se pudo cambiar el bitrate", e)
            return
        }
        // Avisamos en pantalla solo si bajó de forma notable.
        _reducedBitrateKbps.value =
            if (bps < maxBitrateBps * REDUCED_THRESHOLD) bps / 1000 else null
    }

    /** Mínimo al que puede bajar: 1/5 del máximo, pero no menos de 500 kbps. */
    private fun minAdaptiveBitrate(max: Int): Int =
        maxOf(max / 5, MIN_ADAPTIVE_BPS).coerceAtMost(max)

    // ------------------------------------------------------ batería y calor

    /** Llega en el hilo principal cada vez que cambia la batería o la temperatura. */
    private fun onDeviceHealth(health: DeviceHealth) {
        if (stopping) return
        _deviceHealth.value = health

        // Batería casi agotada: guardar la grabación antes de que el teléfono se apague.
        if (health.criticalBattery && output != null) {
            SafeLog.w(TAG, "Batería al ${health.batteryPercent} %: se detiene y guarda la grabación")
            Toast.makeText(this, R.string.battery_critical_saved, Toast.LENGTH_LONG).show()
            stopAll(keepFailedState = false)
            return
        }

        // Un aviso por cada nivel nuevo (se vuelve a avisar si mejora y luego empeora).
        if (health.lowBattery && !alertedLowBattery) {
            showAlert(getString(R.string.battery_low_warning, health.batteryPercent))
        }
        alertedLowBattery = health.lowBattery

        if (health.heat > alertedHeat) {
            showAlert(
                getString(
                    if (health.heat == HeatLevel.HOT) R.string.heat_hot_warning
                    else R.string.heat_warm_warning
                )
            )
        }
        alertedHeat = health.heat
    }

    /** Notificación silenciosa y sin ventana emergente, para no salir en el vídeo. */
    private fun showAlert(text: String) {
        val manager = notificationManager()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                ALERT_CHANNEL_ID,
                getString(R.string.notif_alerts_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
        val contentIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentIntent(contentIntent)
            .setSilent(true)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(ALERT_NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // Sin permiso de notificaciones: queda el aviso dentro de la app.
            SafeLog.w(TAG, "No se pudo mostrar el aviso", e)
        }
    }

    private fun notificationManager() =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    // ------------------------------------------------------ controles en vivo

    private fun toggleMute() {
        // Sin micrófono en esta sesión (o sin sesión) no hay nada que silenciar.
        if (multiStream == null || !_micActive.value) return
        val muted = !_isMuted.value
        AudioSources.setMuted(audioSource, muted)
        _isMuted.value = muted
        bubble?.update(muted, _isPaused.value)
    }

    /**
     * Pausar solo existe al grabar sin transmitir (una transmisión no se pausa).
     * En pausa se detienen la pantalla, el audio y la cámara frontal: los
     * codificadores no trabajan.
     */
    private fun togglePause() {
        val stream = multiStream ?: return
        if (!stream.isRecording || stream.isStreaming) return
        try {
            if (_isPaused.value) {
                // Primero el MP4 (resta el tiempo pausado) y luego las fuentes.
                stream.resumeRecord()
                screenSource?.resume()
                pausableAudio?.resume()
                facecam?.resume()
                // Al reanudar, el MP4 espera un cuadro completo para seguir:
                // lo pedimos ya para no perder hasta 2 segundos.
                stream.requestKeyframe()
            } else {
                stream.pauseRecord()
                screenSource?.pause()
                pausableAudio?.pause()
                facecam?.pause()
            }
            _isPaused.value = !_isPaused.value
            // El contador se detiene durante la pausa.
            _recordingClock.value = _recordingClock.value?.let {
                if (_isPaused.value) it.paused() else it.resumed()
            }
            bubble?.update(_isMuted.value, _isPaused.value)
            // Pausar solo existe al grabar sin transmitir: al reanudar vuelve "Grabando".
            updateNotification(
                getString(if (_isPaused.value) R.string.notif_paused else R.string.notif_recording)
            )
        } catch (e: Exception) {
            SafeLog.w(TAG, "No se pudo pausar/reanudar", e)
        }
    }

    private fun showBubbleIfEnabled(
        settings: CaptureSettings,
        canPause: Boolean,
        canMute: Boolean
    ) {
        if (!settings.bubbleEnabled) return
        if (!android.provider.Settings.canDrawOverlays(this)) return
        val controller = FloatingBubbleController(
            context = this,
            onMuteToggle = { toggleMute() },
            onPauseToggle = { togglePause() },
            onStop = { stopAll(keepFailedState = false) }
        )
        controller.show(showPause = canPause, showMute = canMute)
        bubble = controller
    }

    // ------------------------------- eventos de RootEncoder (otros hilos)

    /**
     * Un destino de la transmisión (p. ej. YouTube) y el "oyente" de SU conexión.
     * RootEncoder avisa desde otros hilos; todo se pasa al hilo principal y en
     * orden, así un "conectando" atrasado nunca pisa un "en vivo".
     */
    private inner class Destination(val index: Int, val platform: Platform) : ConnectChecker {
        var state = StreamState.CONNECTING
        /** Llegó a estar en vivo en esta sesión (la clave funciona). */
        var everConnected = false
        /** Ya lo desconectamos nosotros (se cayó o se detuvo todo). */
        var stopped = false
        var kbps = 0
        var dropped = 0
        var error: String? = null
        var adapter: QueueAwareBitrateAdapter? = null
        /** Bitrate que pide su adaptador (0 = no pide bajar). */
        var wantedBps = 0

        fun client(): StreamBaseClient? = multiStream?.getStreamClient(MultiType.RTMP, index)

        /**
         * true si un aviso ya no sirve: el servicio se detiene o este destino
         * ya se cortó. Los avisos pueden llegar TARDE; si los aplicáramos, la
         * pantalla podría quedarse en "Conectando…" sin transmisión.
         */
        private fun stale() = stopping || multiStream == null || stopped

        override fun onConnectionStarted(url: String) {
            // No usamos "url": lleva la clave dentro.
            mainHandler.post {
                if (stale()) return@post
                state = StreamState.CONNECTING
                publishDestinations()
            }
        }

        override fun onConnectionSuccess() {
            mainHandler.post {
                if (stale()) return@post
                state = StreamState.LIVE
                everConnected = true
                error = null
                // El tiempo "en vivo" empieza con el primer destino que conecta;
                // una reconexión no lo reinicia.
                _liveClock.compareAndSet(null, ElapsedClock.startedNow())
                // RootEncoder gasta un reintento en cada reconexión y no los devuelve
                // al conectar: sin esto, tras 3 caídas superadas la 4.ª sería definitiva.
                client()?.setReTries(MAX_RETRIES)
                // Tras conectar (o reconectar) su adaptador empieza de cero, al máximo.
                adapter?.reset()
                wantedBps = 0
                applyEncoderBitrate()
                publishDestinations()
                if (_isRecording.value) {
                    updateNotification(getString(R.string.notif_streaming_recording))
                }
            }
        }

        override fun onConnectionFailed(reason: String) {
            mainHandler.post {
                if (stale()) return@post
                // Si el servidor colgó al recibir la clave y este destino nunca
                // estuvo en vivo, reintentar con la misma clave no sirve.
                if (ConnectionErrors.looksLikeKeyRejected(reason, everConnected)) {
                    onDestinationLost(this, getString(R.string.stream_key_rejected), keyRejected = true)
                    return@post
                }
                // Reintentamos unas veces antes de dar este destino por caído.
                val c = client()
                if (c != null && c.reTry(RETRY_DELAY_MS, reason)) {
                    state = StreamState.CONNECTING
                    publishDestinations()
                } else {
                    onDestinationLost(this, reason)
                }
            }
        }

        override fun onNewBitrate(bitrate: Long) {
            // Llega cada ~1 s: aprovechamos para leer sus cuadros perdidos reales.
            mainHandler.post {
                if (stale()) return@post
                kbps = (bitrate / 1000).toInt()
                try {
                    client()?.let {
                        dropped = (it.getDroppedVideoFrames() + it.getDroppedAudioFrames()).toInt()
                    }
                } catch (_: Exception) {
                }
                publishDestinations()
            }
        }

        /** Cada ~1 s, el estado de SU cola de envío (para el bitrate adaptativo). */
        override fun onStreamingStats(report: StreamingStatsReport) {
            mainHandler.post {
                if (stale() || state != StreamState.LIVE) return@post
                adapter?.onStreamingStats(report)
            }
        }

        override fun onDisconnect() {
            // Llega también cuando NOSOTROS cortamos (entonces stopped = true).
            mainHandler.post {
                if (!stale() && (state == StreamState.LIVE || state == StreamState.CONNECTING)) {
                    onDestinationLost(this, getString(R.string.stream_disconnected))
                }
            }
        }

        override fun onAuthError() {
            mainHandler.post {
                if (!stale()) onDestinationLost(this, getString(R.string.auth_error))
            }
        }

        override fun onAuthSuccess() {
            // Nada que hacer: la conexión continúa.
        }
    }

    /** "Oyente" vacío para cuando solo se graba (MultiStream exige al menos uno). */
    private object NoStreamChecker : ConnectChecker {
        override fun onConnectionStarted(url: String) {}
        override fun onConnectionSuccess() {}
        override fun onConnectionFailed(reason: String) {}
        override fun onNewBitrate(bitrate: Long) {}
        override fun onDisconnect() {}
        override fun onAuthError() {}
        override fun onAuthSuccess() {}
    }

    // ------------------------------------------------ notificación / primer plano

    private fun hasCameraPermission(): Boolean =
        checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun notificationText(record: Boolean, streaming: Boolean): String = getString(
        when {
            record && streaming -> R.string.notif_streaming_recording
            streaming -> R.string.notif_streaming
            else -> R.string.notif_recording
        }
    )

    private fun buildNotification(text: String): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
        val contentIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun startForegroundWithNotification(
        withCamera: Boolean,
        withAudio: Boolean,
        text: String
    ) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            // El tipo "micrófono" exige el permiso de micrófono: solo si hay audio.
            if (withAudio) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (withCamera) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            startForeground(NOTIFICATION_ID, notification, type)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (multiStream != null) stopAll(keepFailedState = false)
    }

    companion object {
        private const val TAG = "CaptureService"
        private const val NOTIFICATION_ID = 1
        private const val ALERT_NOTIFICATION_ID = 2
        private const val ALERT_CHANNEL_ID = "device_alerts"
        private const val CHANNEL_ID = "screen_capture"
        private const val MAX_RETRIES = 3
        private const val RETRY_DELAY_MS = 5_000L
        private const val MIN_ADAPTIVE_BPS = 500_000
        private const val REDUCED_THRESHOLD = 0.9

        const val ACTION_START = "com.free.camrecstudio.CAPTURE_START"
        const val ACTION_STOP = "com.free.camrecstudio.CAPTURE_STOP"
        const val ACTION_MUTE_TOGGLE = "com.free.camrecstudio.CAPTURE_MUTE_TOGGLE"
        const val ACTION_PAUSE_TOGGLE = "com.free.camrecstudio.CAPTURE_PAUSE_TOGGLE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"
        const val EXTRA_WIDTH = "width"
        const val EXTRA_HEIGHT = "height"
        const val EXTRA_RECORD = "record"
        /** Plataformas de cada destino (nombres de [Platform]), en el mismo orden que las URLs. */
        const val EXTRA_PLATFORMS = "platforms"
        /** URLs con clave de cada destino: solo por Intent interno, nunca se guardan. */
        const val EXTRA_ENDPOINTS = "endpoints"

        // ---- Estado observable por la interfaz ----
        private val _isRecording = MutableStateFlow(false)
        val isRecording: StateFlow<Boolean> = _isRecording

        private val _isPaused = MutableStateFlow(false)
        val isPaused: StateFlow<Boolean> = _isPaused

        /** Reloj de la grabación (descuenta las pausas), o null si no se graba. */
        private val _recordingClock = MutableStateFlow<ElapsedClock?>(null)
        val recordingClock: StateFlow<ElapsedClock?> = _recordingClock

        /** Reloj desde la primera conexión de la transmisión, o null si no está en vivo. */
        private val _liveClock = MutableStateFlow<ElapsedClock?>(null)
        val liveClock: StateFlow<ElapsedClock?> = _liveClock

        private val _isMuted = MutableStateFlow(false)
        val isMuted: StateFlow<Boolean> = _isMuted

        /** true si la sesión actual graba el micrófono (solo así se muestra "Silenciar"). */
        private val _micActive = MutableStateFlow(false)
        val micActive: StateFlow<Boolean> = _micActive

        /** true mientras la sesión actual incluye transmisión (aunque se haya caído). */
        private val _isStreamingSession = MutableStateFlow(false)
        val isStreamingSession: StateFlow<Boolean> = _isStreamingSession

        /** Estado general: en vivo si al menos un destino lo está (ver [Destinations.overall]). */
        private val _streamState = MutableStateFlow(StreamState.IDLE)
        val streamState: StateFlow<StreamState> = _streamState

        /** Cómo va cada destino (vacío si no se transmite). */
        private val _destinations = MutableStateFlow<List<DestinationStatus>>(emptyList())
        val destinationStatus: StateFlow<List<DestinationStatus>> = _destinations

        private val _bitrateKbps = MutableStateFlow(0)
        val bitrateKbps: StateFlow<Int> = _bitrateKbps

        private val _droppedFrames = MutableStateFlow(0)
        val droppedFrames: StateFlow<Int> = _droppedFrames

        /** Cuadros por segundo que de verdad salen del codificador (no el ajuste). */
        private val _realFps = MutableStateFlow(0)
        val realFps: StateFlow<Int> = _realFps
        private const val FPS_STALE_MS = 2_000L

        /** Batería y temperatura durante la sesión (null si no hay captura). */
        private val _deviceHealth = MutableStateFlow<DeviceHealth?>(null)
        val deviceHealth: StateFlow<DeviceHealth?> = _deviceHealth

        /** kbps a los que el bitrate adaptativo bajó la calidad, o null si está al máximo. */
        private val _reducedBitrateKbps = MutableStateFlow<Int?>(null)
        val reducedBitrateKbps: StateFlow<Int?> = _reducedBitrateKbps

        /** Último error, ya sin claves (pasado por SecretRedactor). */
        private val _errorMessage = MutableStateFlow<String?>(null)
        val errorMessage: StateFlow<String?> = _errorMessage

        /**
         * Avisos de un solo uso (un destino falló). Sin repetición: al girar el
         * teléfono no vuelve a salir el mismo aviso.
         */
        private val _problems = MutableSharedFlow<StreamProblem>(extraBufferCapacity = 4)
        val problems: SharedFlow<StreamProblem> = _problems
    }
}
