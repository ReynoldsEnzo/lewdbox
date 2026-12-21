# R34 Browser (Android)

A **100% free, open-source, ad-free, subscription-free** multi-source Android media & doujinshi browser built with **Kotlin, Jetpack Compose, Material 3, Media3 ExoPlayer, Coil, and Room**, optimized for AMOLED displays and one-handed mobile use.

[![Download Latest APK](https://img.shields.io/badge/Download-Latest%20Release%20APK-4ade80?style=for-the-badge&logo=android&logoColor=0a210b)](https://github.com/reynoldsenzobeta-dotcom/r34-browser-android/releases/latest)

---

## Features (v2.2.1)

- **Unified Multi-Source Explorer (9 Sources)**: Switch in one tap between **Rule34.xxx** (sorted by **Top Score** by default), **RedGIFs** (native API v2 HD video with sound), **Reddit** (browse any `r/...` subreddit, pinned subreddits, full multi-image galleries, native `v.redd.it` HLS audio, and automatic RedGIFs resolution), **Danbooru** (with translated bubble notes via `notes.json`), **Yande.re**, **e621**, **Gelbooru**, **Realbooru**, and **Rule34 Paheal**.
- **Local-First Discovery**: **For You** feed generated 100% locally from your favorite tags (no account, no tracking) + **Following** list for artists, tags, creators, and subreddits.
- **Multi-Source Manga / Doujinshi Reader**: Browse **HentaiFox**, **nhentai** (supports direct `#177013` code lookup + built-in WebView session bridge if Cloudflare prompts), and **E-Hentai** with language filters (`All`, `English`, `French`, `Japanese`), 3 reading modes (**Vertical Webtoon**, **Manga R → L**, **Pages L → R**), automatic last-page resume, and full offline chapter downloads.
- **Full-Screen Video Reels & Custom Playlists**: TikTok-style vertical swipe video player on any source, **or** launch Reels directly from your Favorites or any Collection!
- **AMOLED Full-Screen Viewer**:
  - Instant horizontal swiping with automatic **next-2 image preloading**.
  - **Tiled HD Comic Reader (`BitmapRegionDecoder`)**: Automatically slices ultra-tall vertical comics into razor-sharp full-width tiles with smooth vertical scrolling and zoom.
  - Pinch zoom up to `8×`, animated centered double-tap zoom in/out, swipe-down to dismiss, **Slideshow mode** (`3s` / `5s` / `8s`), vertical brightness/volume gestures on videos, double-tap `-5s`/`+5s`, playback speed (`0.5×–2×`), quick **Portrait/Landscape rotation**, color-coded tag categories, related variations (`parent_id`), and comments.
- **Dedicated Offline Downloads Tab**: Indexes **100%** of your downloaded media (both public Gallery and private `.nomedia` files + offline Doujinshis) with offline tag search, filters, live download queue progress, and direct deletion.
- **Privacy, Customization & Controls**:
  - **Volume button navigation (`+` / `−`)** across Viewer, Reels, and Manga Reader.
  - **Optional Web Mode toggle** (hidden by default; enable in Settings if desired).
  - **Panic Shake gesture** (shake phone firmly to immediately lock and hide the app).
  - **Double-PIN Vault** (real PIN + optional decoy PIN that opens an empty SFW session) + biometric fingerprint unlock, **Discreet Launcher Icon** (*"Notes"*), `FLAG_SECURE` recent-apps privacy screen, global tag blacklist, **5 Accent Themes + Pure AMOLED Black (`#000000`)**, JSON backup export/import, and **built-in GitHub Release update checker**.

---

## Installation (APK)

1. Download the latest `.apk` from the [**Releases**](https://github.com/reynoldsenzobeta-dotcom/r34-browser-android/releases/latest) page.
2. Open the APK on your Android device (allow installation from unknown sources if prompted).
3. For **Rule34.xxx**, tap **Get Free API Key** on launch (or paste your free `user_id` & `api_key` from *rule34.xxx → Account → Options* in **Settings**). **RedGIFs**, **Reddit**, **Danbooru**, **Yande.re**, **e621**, **Realbooru**, **Paheal**, **HentaiFox**, and **E-Hentai** work out of the box with no API key required.

---

## Building from Source

Requirements: **JDK 17 or 21** and **Android SDK (API 35)**.

```bash
./gradlew assembleRelease
```

The compiled APK is generated at `app/build/outputs/apk/release/app-release.apk`.

### Optional: Local Build Configuration

To pre-configure personal defaults or release signing locally, add the following to `local.properties` (ignored by Git):

```properties
r34.userId=YOUR_USER_ID
r34.apiKey=YOUR_API_KEY
signing.storeFile=release.keystore
signing.storePassword=YOUR_PASSWORD
signing.keyAlias=YOUR_ALIAS
signing.keyPassword=YOUR_PASSWORD
```

---

## License

Released under the [MIT License](LICENSE). This project is an independent open-source client and is not affiliated with any third-party platform accessed through it.
