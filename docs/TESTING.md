# CamRecStudio test checklist

[Versión en español](PRUEBAS.md)

This checklist is for testing the app on **real phones**. Every phone is different (manufacturer, chip, Android version), and many bugs only show up on some models.

- Mark each step with `[x]` when it works.
- If something fails, open a report with the **"Report a bug"** template on [GitHub Issues](https://github.com/AyumuXD2022/RecCamStudio/issues/new/choose).
- You don't have to do everything at once: sections marked ⭐ matter most.

> ⚠️ **Never share your stream key** (in reports, screenshots, videos or logs). If you need to show the "Stream" screen, keep the key hidden.

---

## 0. Phone details

Write these down first; you'll need them if something fails.

| Detail | Where to find it | Value |
|---|---|---|
| Brand and model | Settings › About phone | |
| Android version | Settings › About phone › Android version | |
| App version | System settings › Apps › CamRecStudio | |
| Manufacturer skin | e.g. One UI, MIUI/HyperOS, ColorOS | |

---

## 1. First launch

- [ ] The app opens without closing.
- [ ] It does **not** ask for any permission on launch.
- [ ] The home screen shows "Record screen", "Go live" and the summary (e.g. "720p · 30 FPS · Microphone").
- [ ] "Settings" opens the settings screen; the **back** button or gesture returns home (it doesn't close the app).

## 2. ⭐ Screen recording

- [ ] Tapping **"Record screen"** asks for the microphone permission (and notifications on Android 13+), then Android's screen-sharing prompt.
- [ ] Choosing the **entire screen** starts recording and **"● Recording 00:00"** starts counting.
- [ ] A "Recording the screen…" notification appears.
- [ ] Open another app (e.g. a video or a game) for about 30 seconds and come back: recording **keeps going** and the timer shows the **real time** (it doesn't reset to 0).
- [ ] Tapping **Stop** shows "Video saved to Movies/CamRecStudio".
- [ ] The video appears under **Recent recordings** with a length close to the timer.
- [ ] Playing it back: the picture looks right (no odd colors, no freezing, not stretched) and **the microphone is audible**.
- [ ] The video also shows up in the phone's gallery, in Movies/CamRecStudio.
- [ ] Record for **10 minutes or more**: it doesn't cut off and the whole file plays.
- [ ] Turn the **screen off** for a few seconds while recording: when you come back, it's still recording.

## 3. ⭐ Audio

- [ ] **Microphone** only: your voice is audible.
- [ ] **Internal audio** only (Android 10+): you hear a video's or game's sound, without your voice.
- [ ] **Microphone + internal audio**: both are audible, with no strong echo or dropouts.
- [ ] **No audio** (microphone and internal audio off): it records without asking for the microphone permission.
- [ ] With an app that blocks internal audio (some music or video apps do): note which one; silence is expected there.

## 4. Video settings

Make a short recording after each change and check the video.

- [ ] **1080p** looks sharper than 720p and doesn't stutter.
- [ ] **60 FPS** looks smooth. Note whether the phone heats up or the video skips.
- [ ] **Bitrate** 2 / 4 / 6 / 8 Mbps: higher bitrate gives a better picture and a bigger file.
- [ ] **Landscape orientation** while holding the phone upright: the video comes out landscape with black bars, **not stretched**.
- [ ] **Automatic orientation** with the phone held sideways when starting: the video comes out landscape.

## 5. Floating bubble and front camera

- [ ] Turning on **"Floating bubble"** asks for the "display over other apps" permission.
- [ ] The bubble appears while recording and can be **dragged**, even when the drag starts on top of a button (without triggering that button). (For now the bubble **does show up in the video**; that's expected.)
- [ ] **Pause** button: the timer stops; resuming continues it. The final video doesn't include the paused part.
- [ ] **Mute** button: that part of the video has no microphone sound.
- [ ] **Stop** button: saves the video.
- [ ] **"Front camera overlay"** asks for the camera permission and your face appears in a corner of the video.

## 6. ⭐ Live streaming

Use a **private or unlisted** stream for testing (on YouTube, "Private"; on Twitch you can delete the VOD afterwards).

- [ ] The "Stream" screen **blocks screenshots** (the screenshot comes out black). This is on purpose, to protect the key.
- [ ] The key field shows only the **last 4 characters**; "Show/Hide" works.
- [ ] "Paste" pastes the copied key.
- [ ] **YouTube** (`rtmps://` server): connects, **"● LIVE"** appears and the video shows in YouTube Studio.
- [ ] **Twitch**: connects and shows in the Twitch dashboard.
- [ ] **Facebook**: connects and shows in the Facebook dashboard.
- [ ] **Kick** (copy the server URL from your Kick dashboard): connects and shows.
- [ ] **Custom** with an unencrypted `rtmp://` server: the app warns that it isn't encrypted.
- [ ] The panel shows **bitrate**, **FPS** and **dropped frames** changing.
- [ ] The "LIVE" timer shows the real time even after leaving the app and coming back.
- [ ] The **back** button on the Live screen sends the app to the background **without stopping** the stream.
- [ ] **Mute** removes the microphone sound from the stream.
- [ ] **Stop** ends the stream on the platform.
- [ ] A **wrong** key shows a clear error, and the key does **not** appear in the message.

## 7. ⭐ Stream and record at the same time

- [ ] With **"Also record on this phone"** checked, the MP4 is saved at the end and the stream was visible on the platform.
- [ ] **Cut the internet** (airplane mode or turn Wi‑Fi off) while streaming: after a few retries **"Stream dropped · Recording continues on your phone"** appears and recording **continues**.
- [ ] When stopping, the MP4 is saved complete (including the part without internet).

## 8. Slow network (adaptive bitrate)

- [ ] With **"Adaptive bitrate"** on, stream with a weak signal (poor mobile data or far from Wi‑Fi): the app shows that quality was lowered and the stream keeps going instead of dropping.
- [ ] When the network improves, quality goes back up.

## 9. Saved keys

- [ ] With **"Remember key on this phone only"** checked, fully close the app and reopen it: the key is still there (masked).
- [ ] Without it, the key is **not** saved.
- [ ] Each platform keeps **its own** key.
- [ ] **"Delete … key"** removes it.

## 10. Recent recordings

- [ ] Tapping a card plays the video.
- [ ] **Share** opens Android's menu and the video is sent correctly (e.g. via WhatsApp or Telegram).
- [ ] **Delete** asks for confirmation; "Cancel" keeps it; "Delete" removes it from the list and the gallery.
- [ ] After reinstalling the app, **"Also show older recordings"** asks for video permission and shows the old videos in Movies/CamRecStudio.

## 11. Battery and temperature

- [ ] With the battery at **15% or less** and no charger, a low-battery warning appears while recording (on screen and as a **silent** notification).
- [ ] If the phone gets very hot (e.g. 1080p 60 FPS with a game), the heat warning appears.
- [ ] (Optional) At **3%**, the recording is saved automatically before the phone shuts down.

## 12. Tough situations

- [ ] Receive a **phone call** while recording: note what happens to the audio and whether it keeps recording.
- [ ] **Rotate** the phone while recording: the app doesn't close.
- [ ] **Rotate** the phone in Settings or Stream: the app stays on that screen (doesn't go back to Home).
- [ ] Record for 10 minutes or more and tap **Stop**: it saves right away, without the app freezing.
- [ ] While recording, tap **"Stop sharing"** in the status bar (Android 14+): the recording stops and the video is saved.
- [ ] Record or stream for **30 minutes**: the app doesn't close and the system's battery saver doesn't kill the recording. This matters a lot on Xiaomi, Huawei, Samsung or Oppo.
- [ ] With **little free storage**: note what happens when recording.

---

## Results

| Section | ✅ / ❌ | Notes |
|---|---|---|
| 1. First launch | | |
| 2. Recording | | |
| 3. Audio | | |
| 4. Video settings | | |
| 5. Bubble and camera | | |
| 6. Streaming | | |
| 7. Stream and record | | |
| 8. Slow network | | |
| 9. Keys | | |
| 10. Recent recordings | | |
| 11. Battery and temperature | | |
| 12. Tough situations | | |

For each ❌, open a report with the **"Report a bug"** template. Thanks for helping!
