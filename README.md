# 🎵 Resolver

**Resolver** is a modern, lightweight Android music streaming and playback controller built with **Kotlin**, **Jetpack Compose**, and **Media3 (ExoPlayer)**.

![Release](https://img.shields.io/badge/release-v1.0.3-38E8FF?style=flat-square)
![Platform](https://img.shields.io/badge/platform-Android-34E5A4?style=flat-square)
![Built%20with](https://img.shields.io/badge/built%20with-Kotlin%20%26%20Compose-9B75FF?style=flat-square)
![Size](https://img.shields.io/badge/APK%20size-19.7%20MB-FF4D94?style=flat-square)

---

## ✨ Features

* **Smart Audio-Only Streaming:** Searches and plays audio tracks cleanly while filtering out video uploads, non-stop mixes, and long compilations.
* **Auto-Mix & Vibe Queue:** Automatically queues matching tracks based on what you are playing so the music never stops.
* **Sound Studio (Equalizer & FX):**
  * Multi-band hardware Equalizer with presets (`FLAT`, `8D DREAM`, `SLOWED`, `VIBE`, `DEEP BASS`, `VOCAL`, `PHONK`)
  * **8D Stereo Orbit** (real-time PCM stereo panning)
  * **Slow / Speed Control** (`0.70×` – `1.25×` actual ExoPlayer playback speed)
  * **Reverb** (`Room`, `Studio`, `Hall`, `Dream`, `Plate`), **Deep Bass**, **Spatial 3D**, and **Loudness Enhancer**
* **Offline Downloads & Local Playback:** Save tracks for offline listening and play local audio files seamlessly.
* **Playlists & History:** Create custom playlists, like tracks, and browse your **Recent Played** history.
* **Wrapped Stats:** Track your listening time (Today, This Week, This Month, This Year) and top-played songs.
* **Background Playback:** Full `MediaSession` integration with notification controls and lock-screen support.

---

## 📥 Download

Grab the latest APK from the Releases page:

* **Latest Release:** [`Resolver v1.0.3`](https://github.com/vwasalthilaka-hash/Resolver-Beeta/releases/tag/v1.0.3)
* **File:** `Resolver-v1.0.3.apk` (`19.7 MB`)
* **Changelog (`v1.0.3`):** Small Update & Bug Fixes

---

## 🛠️ Tech Stack

* **Language:** Kotlin
* **UI:** Jetpack Compose (Material 3)
* **Media Engine:** AndroidX Media3 / ExoPlayer & MediaSession
* **Networking:** OkHttp & Kotlinx Serialization
* **Backend Integration:** Cloudflare Worker (for smart mix/suggest metadata)

---

## 👤 Author

Developed by **CyberVibhu** ([@vwasalthilaka-hash](https://github.com/vwasalthilaka-hash))

---

## ⚠️ Disclaimer

This project is built for educational and personal use. Resolver does not host copyrighted audio files; all streams are resolved dynamically at runtime.
