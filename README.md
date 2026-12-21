# CamRecStudio

[Español](#español) · [English](#english)

---

## Español

**CamRecStudio** es una app Android para **grabar la pantalla** y **transmitir en vivo** a YouTube, Twitch, Facebook, Kick o cualquier servidor RTMP/RTMPS, al estilo de OBS.

<p>
  <img src="docs/screenshots/01-inicio-es.png" width="200" alt="Inicio">
  <img src="docs/screenshots/03-transmitir-es.png" width="200" alt="Transmitir">
  <img src="docs/screenshots/04-en-vivo-es.png" width="200" alt="En vivo">
  <img src="docs/screenshots/02-ajustes-es.png" width="200" alt="Ajustes">
</p>

### Principios

- **Código abierto** bajo licencia **GPL-3.0**.
- **Gratis**: sin anuncios y sin compras dentro de la app.
- **Sin cuentas ni inicio de sesión**: para transmitir solo eliges la plataforma y pegas tu **clave de transmisión** (stream key).
- **Sin servidores propios ni telemetría**: el video va directo de tu teléfono a la plataforma elegida y las grabaciones se quedan en tu teléfono.
- **Sin librerías cerradas** (nada de Firebase, Crashlytics, Analytics ni SDKs de anuncios), pensada para F-Droid.
- Se financia solo con donaciones voluntarias vía **Open Collective**.

### Funciones

- Grabación de pantalla a **MP4** (H.264 + AAC por hardware), guardada en `Movies/CamRecStudio`.
- Transmisión en vivo **RTMP/RTMPS** con tu clave de transmisión.
- **Grabar y transmitir a la vez** con una sola codificación: si la transmisión se cae, la grabación sigue.
- **Transmitir a 2 plataformas a la vez** (por ejemplo, YouTube y Twitch) con la misma codificación: el teléfono no trabaja el doble, pero sí sube el doble de datos. Cada plataforma es independiente: si una se cae, la otra sigue.
- **Micrófono**, **audio interno** (Android 10+) o la mezcla de ambos.
- **Burbuja flotante** para pausar, silenciar el micrófono o detener.
- **Cámara frontal** encima de la pantalla (facecam).
- Panel en vivo con bitrate, FPS y cuadros perdidos.
- Ajustes: resolución (720p/1080p), FPS (30/60), bitrate y orientación.
- La tecla o el gesto **"atrás"** de Android vuelve a Inicio desde Transmitir y Ajustes. Durante una transmisión o grabación, la app pasa al fondo sin cortarla.
- **Grabaciones recientes** en Inicio: reprodúcelas, compártelas o bórralas desde la tarjeta. Para ver también las de una instalación anterior, la app pide (solo si tú lo tocas) permiso de vídeos; únicamente lee la carpeta Movies/CamRecStudio.
- **Avisos de batería baja y calentamiento** mientras grabas o transmites; si la batería llega al 3 %, la grabación se guarda sola antes de que el teléfono se apague.
- **Bitrate adaptativo**: si la red empeora durante la transmisión, la calidad baja sola y vuelve a subir cuando la red mejora.
- La clave de transmisión se guarda **solo en tu teléfono** (si tú lo eliges), **cifrada** con Android Keystore (AES-GCM), fuera de los respaldos y nunca escrita en los registros. La pantalla de la clave bloquea capturas y grabaciones.

### Servidores por defecto

| Plataforma | Servidor |
|---|---|
| YouTube | `rtmps://a.rtmps.youtube.com:443/live2` |
| Twitch | `rtmps://ingest.global-contribute.live-video.net:443/app` |
| Facebook | `rtmps://live-api-s.facebook.com:443/rtmp/` |
| Kick | `rtmps://fa723fc1b171.global-contribute.live-video.net:443/app` (editable) |
| Personalizado | Cualquier URL RTMP/RTMPS |

### Probar la app y reportar fallos

Cada teléfono es distinto, así que las pruebas en teléfonos reales ayudan mucho.

- Sigue la [lista de pruebas](docs/PRUEBAS.md).
- Si algo falla, abre un reporte con la plantilla [**"Reportar un fallo"**](https://github.com/AyumuXD2022/RecCamStudio/issues/new/choose). Incluye el modelo del teléfono y la versión de Android.
- **Nunca** pegues tu clave de transmisión en un reporte.

### Compilar

Requisitos: Android Studio (o el SDK de Android) y JDK 17+.

```bash
git clone https://github.com/AyumuXD2022/RecCamStudio.git
cd RecCamStudio
./gradlew assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/`. Requiere Android 7.0 (API 24) o superior.

Las dependencias se verifican con su huella SHA-256 (`gradle/verification-metadata.xml`). Si cambias una versión, regenera ese archivo:

```bash
./gradlew --refresh-dependencies --write-verification-metadata sha256 assembleDebug assembleRelease testDebugUnitTest assembleDebugAndroidTest lintDebug
```

### Tecnología

Kotlin · Jetpack Compose · `MediaProjection` · `MediaCodec` · [RootEncoder](https://github.com/pedroSG94/RootEncoder) (Apache-2.0) · `AudioPlaybackCaptureConfiguration`.

### Licencia

Este proyecto se distribuye bajo la licencia **GNU GPL v3.0**. Consulta el archivo [LICENSE](LICENSE).

---

## English

**CamRecStudio** is an Android app to **record your screen** and **live stream** to YouTube, Twitch, Facebook, Kick or any RTMP/RTMPS server, OBS-style.

<p>
  <img src="docs/screenshots/01-inicio-en.png" width="200" alt="Home">
  <img src="docs/screenshots/03-transmitir-en.png" width="200" alt="Go live">
  <img src="docs/screenshots/04-en-vivo-en.png" width="200" alt="Live">
  <img src="docs/screenshots/02-ajustes-en.png" width="200" alt="Settings">
</p>

### Principles

- **Open source** under the **GPL-3.0** license.
- **Free**: no ads and no in-app purchases.
- **No accounts, no sign-in**: to go live, just pick the platform and paste your **stream key**.
- **No own servers, no telemetry**: video goes straight from your phone to the chosen platform, and recordings stay on your phone.
- **No proprietary libraries** (no Firebase, Crashlytics, Analytics or ad SDKs), built with F-Droid in mind.
- Funded only by voluntary donations through **Open Collective**.

### Features

- Screen recording to **MP4** (hardware H.264 + AAC), saved to `Movies/CamRecStudio`.
- **RTMP/RTMPS** live streaming with your stream key.
- **Record and stream at the same time** with a single encode: if the stream drops, the recording keeps going.
- **Stream to 2 platforms at once** (for example, YouTube and Twitch) from the same encode: the phone doesn't work twice as hard, but it does upload twice the data. Each platform is independent: if one drops, the other keeps going.
- **Microphone**, **internal audio** (Android 10+) or both mixed.
- **Floating bubble** to pause, mute the mic or stop.
- **Front camera** overlay (facecam).
- Live panel with bitrate, FPS and dropped frames.
- Settings: resolution (720p/1080p), FPS (30/60), bitrate and orientation.
- Android's **back** button or gesture returns to the home screen from Stream and Settings. While streaming or recording, the app moves to the background without stopping.
- **Recent recordings** on the home screen: play, share or delete them right from the card. To also see those from a previous install, the app asks (only if you tap it) for video permission; it only reads the Movies/CamRecStudio folder.
- **Low battery and overheating warnings** while recording or streaming; if the battery hits 3%, the recording is saved automatically before the phone shuts down.
- **Adaptive bitrate**: if the network gets worse while streaming, quality drops automatically and goes back up when it recovers.
- Your stream key is stored **only on your phone** (if you choose to), **encrypted** with Android Keystore (AES-GCM), excluded from backups and never written to logs. The key screen blocks screenshots and screen recording.

### Default servers

| Platform | Server |
|---|---|
| YouTube | `rtmps://a.rtmps.youtube.com:443/live2` |
| Twitch | `rtmps://ingest.global-contribute.live-video.net:443/app` |
| Facebook | `rtmps://live-api-s.facebook.com:443/rtmp/` |
| Kick | `rtmps://fa723fc1b171.global-contribute.live-video.net:443/app` (editable) |
| Custom | Any RTMP/RTMPS URL |

### Testing and bug reports

Every phone is different, so testing on real phones helps a lot.

- Follow the [test checklist](docs/TESTING.md).
- If something fails, open a report with the [**"Report a bug"**](https://github.com/AyumuXD2022/RecCamStudio/issues/new/choose) template. Include your phone model and Android version.
- **Never** paste your stream key into a report.

### Build

Requirements: Android Studio (or the Android SDK) and JDK 17+.

```bash
git clone https://github.com/AyumuXD2022/RecCamStudio.git
cd RecCamStudio
./gradlew assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`. Requires Android 7.0 (API 24) or newer.

Dependencies are checked against their SHA-256 hashes (`gradle/verification-metadata.xml`). If you change a version, regenerate that file:

```bash
./gradlew --refresh-dependencies --write-verification-metadata sha256 assembleDebug assembleRelease testDebugUnitTest assembleDebugAndroidTest lintDebug
```

### Tech stack

Kotlin · Jetpack Compose · `MediaProjection` · `MediaCodec` · [RootEncoder](https://github.com/pedroSG94/RootEncoder) (Apache-2.0) · `AudioPlaybackCaptureConfiguration`.

### License

This project is licensed under the **GNU GPL v3.0**. See the [LICENSE](LICENSE) file.
