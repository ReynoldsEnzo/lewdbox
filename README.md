# LewdBox (Android)

A **100% free, open-source, ad-free, subscription-free** all-in-one Android NSFW media, video, booru & doujinshi browser built with **Kotlin, Jetpack Compose, Material 3, Media3 ExoPlayer, Coil, and Room**, optimized for AMOLED displays, one-handed phones, tablets, and Samsung DeX.

[![Download Latest APK](https://img.shields.io/badge/Download-Latest%20Release%20APK-4ade80?style=for-the-badge&logo=android&logoColor=0a210b)](https://github.com/ReynoldsEnzo/lewdbox/releases/latest)
![Vibe Coded](https://img.shields.io/badge/Built%20with-Vibe%20Coding-a855f7?style=for-the-badge)

> **Note:** This app is vibe-coded with AI assistance. Automated JVM unit tests, Android Lint, and signed APK builds run in GitHub Actions CI on every push and release tag — bug reports, feature requests, and pull requests are always welcome!

---

## Features (v2.7.0)

- **Unified Multi-Source Explorer (11 Sources + Cross-Search)**: Switch in one tap between **Rule34.xxx** (sorted by **Top Score** by default), **RedGIFs** (native API v2 HD video with sound and working search/sort), **Reddit** (browse any `r/...` subreddit, pinned subreddits, full multi-image galleries, native `v.redd.it` HLS audio, automatic RedGIFs resolution, and automatic Arctic Shift mirror fallback on VPN/403), **Danbooru** (with translated bubble notes via `notes.json`), **Yande.re**, **Konachan**, **e621** (full HD MP4 video support), **Xbooru**, **Gelbooru**, **Kemono**, and **Coomer** — with **independent per-source search memory** (each site, subreddit, and manga source keeps its own query), collision-free multi-source Room database keys (`postKey`), or **All-Sources Cross-Search** to query 6 sources simultaneously!
- **Discovery, Presets & Batch Actions**:
  - **For You** feed generated 100% locally from your favorite tags + **Following** list for artists, tags, creators, and subreddits.
  - **Surprise / Random** button in Explore & Viewer, **Quick Format Filters** (*Vertical*, *Landscape*, *Long Comic*, *With Sound*, *HD+*), **Pinned Search Presets**, and **Long-Press Multi-Select** (batch download, batch favorite, or batch add to a Collection).
  - **Optional Grid Auto Video Preview** (Wi-Fi-aware silent inline video preview in the Explore grid).
- **Multi-Source Manga / Doujinshi Reader (5 Sources)**: Browse **Hitomi.la** (1.5M+ galleries, zero Cloudflare, direct static CDN), **E-Hentai** (zero Cloudflare), **HentaiFox**, **IMHentai**, and **nhentai** (supports direct `#code` lookup + built-in WebView session bridge if Cloudflare prompts) with **Best / Popular, Top Week, Top Today & Latest** sorting, language filters (`All`, `English`, `French`, `Japanese`), built-in **Cloudflare 1.1.1.1 Encrypted DNS (DoH)** to bypass ISP DNS blocks/TLS errors, 3 reading modes (**Vertical Webtoon** with **Hands-Free Auto-Scroll** `0.5×–3×`, **Manga R → L**, **Pages L → R**), automatic last-page resume, and full offline chapter downloads.
- **Full-Screen Video Reels & Pro Video Controls**:
  - TikTok-style vertical swipe video player on any source, **or** launch Reels directly from your Favorites or any Collection!
  - **A–B Segment Loop** (repeat any custom clip range), **1-Tap HD Frame Snapshot** (saves exact paused/playing video frame as PNG to Downloads), vertical brightness/volume gestures, double-tap `-5s`/`+5s`, playback speed (`0.5×–2×`), and quick **Portrait/Landscape rotation**.
- **AMOLED Full-Screen Viewer**:
  - Instant horizontal swiping with automatic **next-2 image preloading**.
  - **Tiled HD Comic Reader (`BitmapRegionDecoder`)** with **Hands-Free Auto-Scroll (`0.5×–3×`)**: Automatically slices ultra-tall vertical comics into razor-sharp full-width tiles with smooth vertical scrolling and zoom.
  - Pinch zoom up to `8×`, animated centered double-tap zoom in/out, swipe-down to dismiss, **Slideshow mode** (`3s` / `5s` / `8s`), color-coded tag categories, related variations (`parent_id`), and comments.
- **Dedicated Offline Downloads Tab & Advanced Storage Manager**: Indexes **100%** of your downloaded media (public Gallery + private `.nomedia` files + video snapshots + offline Doujinshis) with offline tag search, visual storage breakdown bar, and 1-tap cleanup tools (*Clear Cache*, *Delete 10 Largest*, *Clean > 30 Days*, *Clear Offline Manga*).
- **Adaptive Landscape / Tablet / Samsung DeX UI**: Automatically switches to a side **NavigationRail** and expands grid columns (up to 6 columns) on wide screens, tablets, foldables, and Samsung DeX.
- **Privacy, Customization & Controls**:
  - **Volume button navigation (`+` / `−`)** across Viewer, Reels, and Manga Reader.
  - **Optional Web Mode toggle** (hidden by default; enable in Settings if desired).
  - **Panic Shake gesture** (shake phone firmly to immediately lock and hide the app).
  - **Hardened Double-PIN Vault & Privacy**: Atomic single-source-of-truth cold-start lock gate (`StateFlow<AppSettings?>`), Android Keystore **AES-256-GCM** encrypted API keys at rest, background-thread salted **PBKDF2-HMAC-SHA256** PIN verification (masked inputs, current-PIN confirmation with rate-limited lockout before changing/disabling lock, distinct Primary/Decoy PIN enforcement, anti-clock-tampering monotonic 5-attempt lockout, automatic background re-lock, transparent legacy PIN upgrade), strict **Decoy Safe Mode** (purges in-memory search caches on entry, blocks `rating:*` bypasses, NSFW-only sources, Cross-Search, and all destructive/persistent mutations; hides Manga tab, API keys, PINs, Backups, and private vault storage), `android:allowBackup="false"` + Android 12+ `dataExtractionRules`, biometric fingerprint unlock, **Discreet Launcher Icon** (*"Notes"*), `FLAG_SECURE` recent-apps privacy screen, global tag blacklist, **5 Accent Themes + Pure AMOLED Black (`#000000`)**, atomic full-state JSON backup export/import (v3 multi-source keys), and **fail-closed 1-tap GitHub Release self-updater** (streaming progress bar, mandatory exact-filename **SHA-256 checksum verification** via `SHA256SUMS.txt`, and native Android APK installer).

---

## Installation (APK)

1. Download the latest `.apk` from the [**Releases**](https://github.com/ReynoldsEnzo/lewdbox/releases/latest) page.
2. Open the APK on your Android device (allow installation from unknown sources if prompted).
3. For **Rule34.xxx**, tap **Get Free API Key** on launch (or paste your free `user_id` & `api_key` from *rule34.xxx → Account → Options* in **Settings**). **RedGIFs**, **Reddit**, **Danbooru**, **Yande.re**, **Konachan**, **e621**, **Xbooru**, **Kemono**, **Coomer**, **Hitomi.la**, and **E-Hentai** work out of the box with no API key required.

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

## Feedback & Support

- **Found a bug?** [Open a Bug Report](https://github.com/ReynoldsEnzo/lewdbox/issues/new?template=bug_report.md)
- **Have an idea or source request?** [Submit a Feature Request](https://github.com/ReynoldsEnzo/lewdbox/issues/new?template=feature_request.md)

### Support Development (Crypto Donations)

LewdBox is 100% free, open-source, and ad-free. If you enjoy using it and want to support development:

| Currency | Network | Address |
| :--- | :--- | :--- |
| **Bitcoin (BTC)** | SegWit | `bc1qtxk6pn6qwtlek0uzqqlud82hljua7g5kek3cax` |
| **Ethereum (ETH)** | ERC-20 | `0x1920Ed0CB04A810A042414299045296122af4d8F` |
| **Monero (XMR)** | Monero | `85aufVs1qm9Lq9xnvJDByxYoNT7Kin9TN4xmE66A58aMPPfmeKD9cAxSECwnYnHgk25jGCnBrdEDYBjBcJxgnzrkMb29HSc` |

---

## License

Released under the [MIT License](LICENSE). This project is an independent open-source client and is not affiliated with any third-party platform accessed through it.
