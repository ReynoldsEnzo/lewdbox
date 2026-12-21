# Security Policy

## Reporting a Vulnerability

If you discover a security or privacy vulnerability in **LewdBox**, please report it responsibly by opening a private security advisory on GitHub (or an issue without disclosing exploit details if non-sensitive).

## Security & Privacy Architecture

- **Zero Trackers / Zero Ads**: LewdBox makes direct requests only to the media sources you browse, optional Cloudflare/Google DoH resolvers (`1.1.1.1` / `8.8.8.8`), and `api.github.com` when checking for updates.
- **No Cloud Backup / Device Transfer Leakage**: `android:allowBackup="false"`, `android:fullBackupContent="false"`, and `android:dataExtractionRules` block both Google Drive cloud backup and device-to-device data extraction on Android 12+.
- **Vault Lock**:
  - PINs are hashed with salted **PBKDF2-HMAC-SHA256** (100,000 iterations, constant-time verification off the main thread).
  - Cold-start splash prevents rendering app content or starting network feeds before DataStore confirms lock state.
  - Persistent 5-attempt brute-force lockout combines wall clock and monotonic `elapsedRealtime` clocks.
  - Decoy Safe Mode enforces `rating:safe` and blocks destructive/persistent mutations.
- **Fail-Closed Self-Updater**: In-app APK updates require a valid `SHA256SUMS.txt` match for the exact APK filename; any missing, unreadable, or mismatched checksum immediately deletes the downloaded APK and aborts installation.
- **Strict WebView & Network Hygiene**:
  - `usesCleartextTraffic="false"` and `MIXED_CONTENT_NEVER_ALLOW`.
  - Strict exact/subdomain host allowlists (`WebViewHostPolicy`) and strict domain-suffix `Referer` matching (`NetworkConfig`).
  - Offscreen Cloudflare WebView bridge uses cryptographically random 128-bit per-request nonces and auto-destroys after 60 seconds of inactivity.
