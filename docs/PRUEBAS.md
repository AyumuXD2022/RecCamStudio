# Lista de pruebas de CamRecStudio

[English version](TESTING.md)

Esta lista sirve para probar la app en **teléfonos reales**. Cada teléfono es distinto (fabricante, chip, versión de Android), y muchos fallos solo aparecen en algunos modelos.

- Marca cada paso con `[x]` si salió bien.
- Si algo falla, abre un reporte con la plantilla **"Reportar un fallo"** en [GitHub Issues](https://github.com/AyumuXD2022/RecCamStudio/issues/new/choose).
- No hace falta hacerlo todo de una vez: las secciones marcadas con ⭐ son las más importantes.

> ⚠️ **Nunca compartas tu clave de transmisión** (en reportes, capturas, vídeos ni registros). Si tienes que mostrar la pantalla "Transmitir", deja la clave oculta.

---

## 0. Datos del teléfono

Anótalos antes de empezar; los necesitarás si algo falla.

| Dato | Dónde verlo | Valor |
|---|---|---|
| Marca y modelo | Ajustes › Acerca del teléfono | |
| Versión de Android | Ajustes › Acerca del teléfono › Versión de Android | |
| Versión de la app | Ajustes del sistema › Apps › CamRecStudio | |
| Capa del fabricante | p. ej. One UI, MIUI/HyperOS, ColorOS | |

---

## 1. Primer inicio

- [ ] La app abre sin cerrarse.
- [ ] Al abrir **no** pide ningún permiso todavía.
- [ ] Se ve la pantalla de Inicio: "Grabar pantalla", "Transmitir en vivo" y el resumen (p. ej. "720p · 30 FPS · Micrófono").
- [ ] "Ajustes" abre la pantalla de ajustes; la tecla o el gesto **"atrás"** vuelve a Inicio (no cierra la app).

## 2. ⭐ Grabar la pantalla

- [ ] Tocar **"Grabar pantalla"** pide el permiso de micrófono (y de notificaciones en Android 13+) y luego el aviso de Android para compartir la pantalla.
- [ ] Al elegir **pantalla completa**, empieza a grabar y aparece **"● Grabando 00:00"** contando.
- [ ] Aparece una notificación de "Grabando la pantalla…".
- [ ] Abre otra app (p. ej. un vídeo o un juego) unos 30 segundos y vuelve: la grabación **sigue** y el contador muestra el **tiempo real** (no vuelve a 0).
- [ ] Tocar **Detener** muestra "Vídeo guardado en Movies/CamRecStudio".
- [ ] El vídeo aparece en **Grabaciones recientes** con una duración parecida a la del contador.
- [ ] Al reproducirlo: la imagen se ve bien (sin colores raros, sin congelarse, sin estirarse) y **se oye el micrófono**.
- [ ] El vídeo también aparece en la galería del teléfono, en la carpeta Movies/CamRecStudio.
- [ ] Graba **10 minutos o más**: no se corta y el archivo se reproduce entero.
- [ ] Con la pantalla **apagada** unos segundos durante la grabación: al volver, sigue grabando.

## 3. ⭐ Audio

- [ ] **Micrófono** solo: se oye tu voz.
- [ ] **Audio interno** solo (Android 10+): se oye el sonido de un vídeo o juego, sin tu voz.
- [ ] **Micrófono + audio interno**: se oyen los dos, sin eco fuerte ni cortes.
- [ ] **Sin audio** (micrófono y audio interno apagados): graba sin pedir el permiso de micrófono.
- [ ] Con una app que bloquea el audio interno (algunas apps de música o vídeo lo hacen): anota cuál; es normal que no se oiga.

## 4. Ajustes de vídeo

Haz una grabación corta con cada cambio y revisa el vídeo.

- [ ] **1080p** se ve más nítido que 720p y no se corta.
- [ ] **60 FPS** se ve fluido. Anota si el teléfono se calienta o el vídeo va a saltos.
- [ ] **Bitrate** 2 / 4 / 6 / 8 Mbps: a más bitrate, mejor imagen y archivo más grande.
- [ ] **Orientación Horizontal** con el teléfono en vertical: el vídeo sale horizontal con franjas negras, **sin estirar** la imagen.
- [ ] **Orientación Automática** con el teléfono girado en horizontal al empezar: el vídeo sale horizontal.

## 5. Burbuja flotante y cámara frontal

- [ ] Activar **"Burbuja flotante"** pide el permiso de "mostrar sobre otras apps".
- [ ] Al grabar aparece la burbuja y se puede **arrastrar**, también empezando el arrastre encima de un botón (sin que ese botón se active). (Por ahora la burbuja **sí sale en el vídeo**; es normal.)
- [ ] Botón de **pausa**: el contador se detiene; al reanudar sigue. El vídeo final no incluye lo pausado.
- [ ] Botón de **silenciar**: esa parte del vídeo no tiene sonido del micrófono.
- [ ] Botón de **detener**: guarda el vídeo.
- [ ] **"Cámara frontal encima"** pide permiso de cámara y tu cara sale en una esquina del vídeo.

## 6. ⭐ Transmitir en vivo

Usa una transmisión **privada o no listada** para probar (en YouTube, "Privado"; en Twitch puedes borrar el vídeo después).

- [ ] La pantalla "Transmitir" **no permite capturas de pantalla** (la captura sale negra). Es a propósito, para proteger la clave.
- [ ] El campo de la clave muestra solo los **últimos 4 caracteres**; "Mostrar/Ocultar" funciona.
- [ ] "Pegar" pega la clave copiada.
- [ ] **YouTube** (servidor `rtmps://`): conecta, aparece **"● EN VIVO"** y el vídeo se ve en YouTube Studio.
- [ ] **Twitch**: conecta y se ve en el panel de Twitch.
- [ ] **Facebook**: conecta y se ve en el panel de Facebook.
- [ ] **Kick** (copia la URL del servidor de tu panel de Kick): conecta y se ve.
- [ ] **Personalizado** con un servidor `rtmp://` sin cifrar: la app avisa de que no está cifrado.
- [ ] El panel muestra **bitrate**, **FPS** y **cuadros perdidos** cambiando.
- [ ] El contador "EN VIVO" muestra el tiempo real aunque salgas de la app y vuelvas.
- [ ] La tecla **"atrás"** en la pantalla En vivo manda la app al fondo **sin cortar** la transmisión.
- [ ] **Silenciar** quita el sonido del micrófono en la transmisión.
- [ ] **Detener** termina la transmisión en la plataforma.
- [ ] Una clave **incorrecta** muestra un error claro y la clave **no** aparece en el mensaje.

## 7. ⭐ Transmitir y grabar a la vez

- [ ] Con **"Grabar también en el teléfono"** marcado, al terminar se guarda el MP4 y en la plataforma se vio la transmisión.
- [ ] **Corta el internet** (modo avión o apaga el Wi‑Fi) durante la transmisión: tras unos reintentos aparece **"Transmisión caída · La grabación sigue en tu teléfono"** y la grabación **continúa**.
- [ ] Al detener, el MP4 se guarda completo (incluida la parte sin internet).

## 8. Red lenta (bitrate adaptativo)

- [ ] Con **"Bitrate adaptativo"** activado, transmite con mala señal (datos móviles débiles o lejos del Wi‑Fi): la app muestra que bajó la calidad y la transmisión sigue en vez de cortarse.
- [ ] Al mejorar la red, la calidad vuelve a subir.

## 9. Claves guardadas

- [ ] Con **"Recordar clave solo en este teléfono"** marcado, cierra la app del todo y ábrela: la clave sigue ahí (enmascarada).
- [ ] Sin marcarlo, la clave **no** se guarda.
- [ ] Cada plataforma guarda **su propia** clave.
- [ ] **"Borrar clave de …"** la elimina.

## 10. Grabaciones recientes

- [ ] Tocar una tarjeta reproduce el vídeo.
- [ ] **Compartir** abre el menú de Android y el vídeo se envía bien (p. ej. por WhatsApp o Telegram).
- [ ] **Borrar** pide confirmación; "Cancelar" no borra; "Borrar" lo quita de la lista y de la galería.
- [ ] Tras reinstalar la app, **"Mostrar también grabaciones anteriores"** pide permiso de vídeos y muestra los vídeos antiguos de Movies/CamRecStudio.

## 11. Batería y temperatura

- [ ] Con la batería en **15 % o menos** y sin cargador, al grabar aparece el aviso de batería baja (en pantalla y en una notificación **sin sonido**).
- [ ] Si el teléfono se calienta mucho (p. ej. 1080p 60 FPS con un juego), aparece el aviso de calor.
- [ ] (Opcional) Al llegar al **3 %**, la grabación se guarda sola antes de que se apague el teléfono.

## 12. Situaciones difíciles

- [ ] Recibir una **llamada** durante la grabación: anota qué pasa con el audio y si sigue grabando.
- [ ] **Girar** el teléfono durante la grabación: la app no se cierra.
- [ ] **Girar** el teléfono en Ajustes o en Transmitir: la app se queda en esa pantalla (no vuelve a Inicio).
- [ ] Grabar 10 minutos o más y tocar **Detener**: se guarda al instante, sin que la app se congele.
- [ ] Durante una grabación, tocar **"Dejar de compartir"** en la barra de estado (Android 14+): la grabación se detiene y el vídeo se guarda.
- [ ] Usar el teléfono **30 minutos** grabando o transmitiendo: no se cierra y el ahorro de batería del sistema no corta la grabación. En Xiaomi, Huawei, Samsung u Oppo esto es muy importante.
- [ ] **Poco espacio** libre en el teléfono: anota qué pasa al grabar.

---

## Resultado

| Sección | ✅ / ❌ | Notas |
|---|---|---|
| 1. Primer inicio | | |
| 2. Grabar | | |
| 3. Audio | | |
| 4. Ajustes de vídeo | | |
| 5. Burbuja y cámara | | |
| 6. Transmitir | | |
| 7. Transmitir y grabar | | |
| 8. Red lenta | | |
| 9. Claves | | |
| 10. Grabaciones recientes | | |
| 11. Batería y temperatura | | |
| 12. Situaciones difíciles | | |

Por cada ❌, abre un reporte con la plantilla **"Reportar un fallo"**. ¡Gracias por ayudar!
