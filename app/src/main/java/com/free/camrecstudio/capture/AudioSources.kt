package com.free.camrecstudio.capture

import android.media.projection.MediaProjection
import android.os.Build
import com.pedro.encoder.input.sources.audio.AudioSource
import com.pedro.encoder.input.sources.audio.InternalAudioSource
import com.pedro.encoder.input.sources.audio.MicrophoneSource
import com.pedro.encoder.input.sources.audio.MixAudioSource
import com.pedro.encoder.input.sources.audio.NoAudioSource

/**
 * Elige la fuente de audio de RootEncoder según las opciones del usuario:
 *  - micrófono + interno -> MixAudioSource (mezcla ambos)
 *  - solo micrófono       -> MicrophoneSource
 *  - solo interno         -> InternalAudioSource (AudioPlaybackCapture, Android 10+)
 *  - ninguno              -> NoAudioSource (vídeo sin sonido)
 *
 * El audio interno solo existe en Android 10+; en versiones viejas se ignora.
 */
object AudioSources {

    data class Selection(val source: AudioSource, val audioEnabled: Boolean) {
        /** true si se graba el micrófono (solo o mezclado): el botón "Silenciar" tiene sentido. */
        val usesMic: Boolean get() = source is MicrophoneSource || source is MixAudioSource
    }

    /** true si el audio interno existe en este teléfono (Android 10+). */
    val internalAudioSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /**
     * true si se va a capturar algún audio. Tanto el micrófono como el audio
     * interno necesitan el permiso de micrófono (RECORD_AUDIO).
     */
    fun wantsAudio(prefs: MediaPrefs): Boolean =
        prefs.micEnabled || (prefs.internalAudioEnabled && internalAudioSupported)

    fun build(prefs: MediaPrefs, projection: MediaProjection): Selection {
        val mic = prefs.micEnabled
        val internal = prefs.internalAudioEnabled && internalAudioSupported

        return when {
            mic && internal -> Selection(MixAudioSource(projection), true)
            mic && !internal -> Selection(MicrophoneSource(), true)
            !mic && internal -> Selection(InternalAudioSource(projection), true)
            else -> Selection(NoAudioSource(), false)
        }
    }

    /**
     * Silencia o reactiva SOLO el micrófono. En la mezcla, MixAudioSource.mute()
     * silencia el micrófono y deja sonar el audio interno.
     */
    fun setMuted(source: AudioSource?, muted: Boolean) {
        when (source) {
            is MixAudioSource -> if (muted) source.mute() else source.unMute()
            is MicrophoneSource -> if (muted) source.mute() else source.unMute()
            // Solo audio interno o sin audio: no hay micrófono que silenciar.
            else -> {}
        }
    }
}