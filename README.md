# Resolver

Minimalist Android music player built with Kotlin and Jetpack Compose, designed for smooth mobile playback, custom Wrapped listening stats, and GitHub-backed release distribution.

## Latest Release
* **Version:** `v1.0.2` (Latest)
* **APK Asset:** `Resolver-v1.0.2.1.apk` (19.7 MB)
* **Download (Latest):** [Resolver Releases Latest](https://github.com/vwasalthilaka-hash/Resolver-Beeta/releases/latest)
* **Direct Tag Release:** [Resolver v1.0.2](https://github.com/vwasalthilaka-hash/Resolver-Beeta/releases/tag/v1.0.2)

## Highlights
* **Home & Categories:** Curated music categories with bottom-sheet playlists, queue controls, and persistent **Recent Played** deletion (reappears automatically if played again).
* **Wrapped Stats:** Track listening time across **Today**, **This Week**, **This Month**, and **This Year**, with a **First Place** top-track spotlight.
* **Glass Dock & Player:** Morphing navigation dock, Now Playing sheet, and lyrics stage.
* **In-App Update Checks:** Checks `version.json` on `main` (`ResolverUpdateChecker.kt`) and prompts when a newer `versionCode` is published.

## Project Structure
* `app/` — Kotlin/Compose source code, `build.gradle.kts`, and resources
* `version.json` — Release metadata (`versionCode`, `versionName`, `apkUrl`, `notes`) used by the in-app updater

## Install & Update Notes
1. Download the signed APK from **Releases**.
2. Allow **Install unknown apps** for your browser/installer if prompted.
3. Keep the **same signing keystore** across updates and increment `versionCode` (`+1`) for every new release to avoid signature conflicts.
