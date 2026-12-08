# SwitchClone

**SwitchClone | Developed by AAKIF** (`@princemdaakif`)

SwitchClone is an open-source Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, and **MVVM Clean Architecture**. It unifies high-speed offline peer-to-peer file sharing, complete Old-to-New Phone Cloning, Local Root / Shizuku / Non-Root App & Device Backup, and an encrypted **Telegram Saved Messages Cloud Backup & Large-File Auto-Split/Merge System** inside a modern, responsive Android UI.

---

## Table of Contents

1. [APK Download & GitHub Releases Pipeline](#1-apk-download--github-releases-pipeline)
2. [Overview & Core Pillars](#2-overview--core-pillars)
3. [Official Telegram MTProto Login & Saved Messages Backup Library](#3-official-telegram-mtproto-login--saved-messages-backup-library)
4. [Automatic Large-File Splitting, Checksum Verification & Auto-Merge](#4-automatic-large-file-splitting-checksum-verification--auto-merge)
5. [Supported Android Backup & Restore Categories](#5-supported-android-backup--restore-categories)
6. [Offline Wi-Fi Direct Share & Complete Phone Clone](#6-offline-wi-fi-direct-share--complete-phone-clone)
7. [Root, Shizuku & Non-Root Capabilities](#7-root-shizuku--non-root-capabilities)
8. [Redesigned Quick Setup & Permissions UI](#8-redesigned-quick-setup--permissions-ui)
9. [Modern Material 3 UI, Theme Engine & Security](#9-modern-material-3-ui-theme-engine--security)
10. [Build & Installation Instructions](#10-build--installation-instructions)
11. [Telegram MTProto Backend Setup](#11-telegram-mtproto-backend-setup)
12. [Developer & Open-Source License](#12-developer--open-source-license)

---

## 1. APK Download & GitHub Releases Pipeline

### Why No APK Was Previously Listed in GitHub Releases
An audit of the repository identified two root causes explaining why the GitHub **Releases** tab previously had no downloadable APK asset:
1. **No GitHub Actions Release Workflow Existed**: The repository previously lacked a `.github/workflows/` pipeline to compile the Android project and attach `.apk` assets to GitHub Releases.
2. **Release Signing Environment Variables & Version Tags**: `app/build.gradle.kts` configures `signingConfigs.create("release")` to read `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` from environment variables, and GitHub Releases only appear after a version tag (`v*`, such as `v2.0.0`) is pushed or a release workflow is dispatched on GitHub.

### Automated GitHub Actions Release Workflow (`.github/workflows/android-release.yml`)
The repository now includes [`.github/workflows/android-release.yml`](./.github/workflows/android-release.yml), which automatically:
- Sets up JDK 21 and Gradle caching on `ubuntu-latest`.
- Prepares the release keystore (`my-upload-key.jks` with alias `upload` from GitHub Secrets or automatic `keytool` generation) and exports `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD`.
- Runs the JVM unit test suite (`BackupCryptoAndThemeTest`) to verify AES-256-GCM encryption, multipart `.part001` splitting/merging, and Saved Messages caption metadata parsing.
- Builds both signed Release (`:app:assembleRelease`) and Debug (`:app:assembleDebug`) APKs.
- Packages `SwitchClone-<tag>.apk`, `SwitchClone-latest.apk`, `SwitchClone-<tag>-debug.apk`, and `SHA256SUMS.txt`.
- Uploads the APKs as GitHub Actions workflow artifacts on every push to `main`/`master` and automatically creates/updates a **GitHub Release** whenever a `v*` tag is pushed or when triggered manually via **Actions → Build & Publish SwitchClone Release APK → Run workflow**.

### Direct Download Links & How to Publish a Release Tag
- **Pre-Built APKs in Repository Root (Verified & Ready Now)**:
  - Signed Release APK in repo root: [`./SwitchClone-release.apk`](./SwitchClone-release.apk)
  - Signed Installable APK in repo root: [`./SwitchClone.apk`](./SwitchClone.apk)
- **GitHub Releases Page (Active Once Pushed / Tagged on GitHub)**:
  - Latest Release Page: [`../../releases/latest`](../../releases/latest)
  - All Releases: [`../../releases`](../../releases)
  - Workflow Runs & Artifacts: [`../../actions/workflows/android-release.yml`](../../actions/workflows/android-release.yml)

To publish a new versioned release with attached APKs on GitHub after pushing this commit:
```bash
git tag v2.0.0
git push origin main --tags
```
Or open the repository's **Actions** tab on GitHub, select **Build & Publish SwitchClone Release APK**, and click **Run workflow**.

---

## 2. Overview & Core Pillars

SwitchClone combines four major Android utilities into one cohesive application without duplicate screens or fragmented workflows:

- **Offline High-Speed File Sharing**: Multi-stream TCP over Wi-Fi Direct (`WifiP2pManager`) and LAN sockets with QR pairing, resumable byte-offset transfers, and automatic SHA-256 verification.
- **Complete Phone Clone Wizard**: Guided Old Device → New Device migration for Contacts, SMS, Call Logs, Installed APKs, Photos, Videos, Music, and Documents.
- **Local App & Device Backup Center**: Swift Backup-style local backup for APKs, private `/data/data/<package>` app data (Root), Contacts VCF, SMS JSON, Call Logs JSON, Wallpaper, and Wi-Fi configs.
- **Telegram Saved Messages Cloud Backup & Restore**: Official Telegram **MTProto user authentication** (Phone Number + OTP + 2FA Cloud Password if enabled) with client-side **AES-256-GCM** encryption, automatic large-file splitting (`.part001`, `.part002`, ...), a structured **10-Category Saved Messages Backup Library**, and automatic part verification & merging on restore.

---

## 3. Official Telegram MTProto Login & Saved Messages Backup Library

### Official Telegram MTProto User Login (No Bot Chat Required)
- Connects your **own personal Telegram account** using official Telegram MTProto user login (`auth.SendCode` → `auth.SignIn` → SRP `auth.CheckPassword` if 2FA is enabled).
- Uploads all encrypted backup parts and manifests directly to your personal **Telegram Saved Messages (`me` / `InputPeerSelf`)** instead of a third-party bot chat.
- **Zero OTP / Password Storage**:
  - One-time login codes (OTP) and Telegram 2FA Cloud Passwords are **never stored, logged, or persisted** on the Android device or on the backend.
  - On Android, `CharArray` buffers holding OTPs, 2FA passwords, and backup encryption passphrases are wiped immediately in `finally { fill('\u0000') }` blocks after transmission, and input fields are cleared on submit.
- **Hardware-Backed Session Security**:
  - The Android app encrypts the session bearer token using a dedicated 256-bit **Android KeyStore (`AES/GCM/NoPadding`)** key (`switchclone_mtproto_session_key`) before storing it in DataStore.
  - The `telegram-backend` hashes bearer tokens with **SHA-256** and encrypts the MTProto `StringSession` at rest using **AES-256-GCM** (`crypto.scryptSync`).

### 10-Category Structured Saved Messages Backup Library
> **Important Note on Telegram Saved Messages**: Telegram Saved Messages is a single chat stream, not a native folder filesystem. SwitchClone never falsely claims native Telegram folders are created; instead, it simulates an organized 10-category backup library inside Saved Messages using standardized searchable captions, category hashtags, and encrypted backup manifests.

SwitchClone organizes every backup into 10 clear categories displayed inside the app with live backup counts, file counts, total sizes, and latest backup dates:

| # | Category Icon & Title | Category Code | Description |
| :- | :--- | :--- | :--- |
| 1 | `📦 SwitchClone Backups` | `SWITCHCLONE_BACKUPS` | Main SwitchClone backup library & multi-category archives |
| 2 | `📱 Full Device Backup` | `FULL_DEVICE_BACKUP` | Complete supported device backup archives |
| 3 | `🖼 Photos` | `PHOTOS` | Photo and camera image backup archives |
| 4 | `🎬 Videos` | `VIDEOS` | Video backup files and split large recordings |
| 5 | `🎵 Music & Audio` | `MUSIC_AUDIO` | Music tracks, voice notes, and audio recordings |
| 6 | `📁 Documents` | `DOCUMENTS` | PDFs, office documents, ZIPs, and custom SAF files |
| 7 | `👥 Contacts` | `CONTACTS` | Contact `.vcf` and metadata backup archives |
| 8 | `💬 SMS & Call Logs` | `SMS_CALL_LOGS` | Supported SMS and call history communication backups |
| 9 | `📲 APK Applications` | `APK_APPLICATIONS` | Installed APK files, split APKs, and app information |
| 10 | `⚙️ System Settings` | `SYSTEM_SETTINGS` | Supported system, display, sound, and device settings backups |

### Standardized Searchable Saved Messages Caption Format
Every uploaded file part in Saved Messages includes all 9 required identification fields plus searchable hashtags so multipart files remain grouped under their unique `BACKUP_ID`:

```text
📦 SwitchClone Backups • 📱 Full Device Backup
BACKUP_ID: BKP_20261207_103000_A1B2
CATEGORY: FULL_DEVICE_BACKUP
ORIGINAL_FILENAME: Complete_Backup_20261207_103000.zip
PART_NUMBER: 001
TOTAL_PARTS: 005
FILE_SIZE: 16777216
BACKUP_DATE: 2026-12-07T10:30:00Z
SHA256_CHECKSUM: e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855
DEVICE_ID: DEV_9F8E7D6C5B4A
#SwitchClone #BKP_20261207_103000_A1B2 #FULL_DEVICE_BACKUP
```

---

## 4. Automatic Large-File Splitting, Checksum Verification & Auto-Merge

### Client-Side Zero-Knowledge Encryption
- Every backup archive (`Complete_Backup_YYYYMMDD_HHmmss.zip`) or standalone large file is encrypted **on-device** before leaving the phone.
- **Cipher**: `AES/GCM/NoPadding` (256-bit key, 96-bit random IV per part, 128-bit authentication tag).
- **Key Derivation**: `PBKDF2WithHmacSHA256` with **120,000 iterations** and a random 16-byte salt per part.

### Automatic Large-File Splitting
- SwitchClone queries `/api/telegram/capabilities` before every backup and splits archives or large files into configurable chunks (`16 MB`, `19 MB`, `128 MB`, or `512 MB`) so no part ever exceeds the active upload limit.
- Preserves original filenames and extensions with zero-padded part suffixes:
  - `Complete_Backup.zip.part001`
  - `Complete_Backup.zip.part002`
  - `Complete_Backup.zip.part003`

### Smart Restore: Saved Messages Search, Order Verification & Non-Overwriting Auto-Merge
During restore:
1. **Saved Messages Search by `BACKUP_ID`**: Queries Saved Messages for all parts matching `BACKUP_ID`, filters out any parts from unrelated backups, and verifies that every part from `001` to `TOTAL_PARTS` is present in exact sequence.
2. **Per-Part SHA-256 Verification**: Downloads each `.partNNN` file with HTTP `Range` resume support (`206 Partial Content`) and verifies its `SHA256_CHECKSUM` against the signed manifest.
3. **Buffered Decryption & Auto-Merge**: Streams each verified part through `AES-256-GCM` decryption in 64 KB buffers directly into the merged file without memory overload, then verifies the whole-file SHA-256 checksum.
4. **Never Overwrites Existing Files**: Restored files are written into an isolated per-backup directory (`Downloads/SwitchClone/Restored/<BACKUP_ID>/...`) and automatically receive a non-overwriting suffix (`_restored_1`, `_restored_2`, ...) if a file with the same name already exists.

---

## 5. Supported Android Backup & Restore Categories

| Group | Category | Backup Format | Restore Behavior |
| :--- | :--- | :--- | :--- |
| **System & Device** | System, Display, Sound, Language/Locale, Accessibility Settings | Structured JSON (`Settings.System` / `Secure` / `Global`) | Restores writable settings when `WRITE_SETTINGS` is granted; exports snapshot report |
| **System & Device** | Wallpaper & Wi-Fi Configurations | `wallpaper.png` + `WallpaperManager`; Wi-Fi snapshot | Restores home screen wallpaper directly; exports Wi-Fi reference |
| **System & Device** | Device Information & SwitchClone Configuration | JSON metadata & preferences snapshot | Restores app configuration & audit log |
| **Communication** | Contacts | Standard `.vcf` (vCard) + JSON metadata | Direct `ContactsContract` batch insert with duplicate detection |
| **Communication** | SMS Messages | Structured JSON (`Telephony.Sms`) | Direct `Telephony.Sms` insert when Default SMS role is held; safe export fallback |
| **Communication** | Call History & Call Logs | Structured JSON (`CallLog.Calls`) | Direct `CallLog.Calls` insert with `WRITE_CALL_LOG` permission |
| **Media** | Photos, Videos, Music, Audio Recordings, Downloads | Original files + relative paths + SHA-256 hashes | Restores to `Downloads/SwitchClone/Restored/<backupId>/...` and triggers `MediaScannerConnection` |
| **Files** | Documents, PDFs, ZIP/RAR Archives, Custom SAF Folders, Picked Files | Original files via `MediaStore` & Storage Access Framework (`OpenDocumentTree`) | Reconstructs original folder hierarchy under `Downloads/SwitchClone/Restored/` |
| **Applications** | Installed App Catalog, Base & Split APKs, Optional App Data | `manifest.json` + `base.apk` + split APKs + `/data/data` tarball (Root) | Silent install via Root (`pm install-create` / `install-write` / `install-commit`) or standard Android `PackageInstaller` session |

---

## 6. Offline Wi-Fi Direct Share & Complete Phone Clone

- **5-Category File Picker**: Browse and filter installed **Apps**, **Photos**, **Videos**, **Music**, and **Files/Folders** with instant search and batch selection.
- **Radar Peer Discovery + QR Pairing**: Discover nearby devices over Android `WifiP2pManager` or scan a `SwitchClone` JSON QR code (`CameraX` + `ML Kit Barcode Scanning`) for instant connection.
- **Multi-Stream Resumable TCP Engine**: Configurable 1–6 parallel socket threads, automatic byte-offset resume (`RESUME <offset>`), real-time speed/ETA telemetry, and end-to-end SHA-256 file integrity checks.
- **Foreground Transfer Service**: Runs inside a `dataSync` foreground service with partial `WakeLock` and `WifiLock` so large migrations continue reliably when the screen turns off.

---

## 7. Root, Shizuku & Non-Root Capabilities

SwitchClone automatically detects the device's privilege level and adapts cleanly:

- **Standard (Non-Root Mode)**: Works out of the box on every Android 7.0+ (API 24+) device. Backs up all user-installed APKs (including split APKs), Contacts, SMS, Call Logs, Settings snapshots, Wallpaper, Media, and SAF folders; restores APKs via Android's official `PackageInstaller` prompt.
- **Shizuku Mode**: Optional toggle in Phone Clone & Settings to assist multi-APK installation workflows when Shizuku is active on the device.
- **Root Mode (`su`)**: Automatically detected via `su -c id`. Unlocks private `/data/data/<package>` app data backup/restore with SELinux context preservation (`restorecon -R`) and silent background batch APK installation.

---

## 8. Redesigned Quick Setup & Permissions UI

The **SwitchClone Quick Setup** screen provides a clean, single-scroll permission dashboard without horizontal sliding tabs or empty layout gaps:
- **Animated Readiness Progress Banner**: Displays live percentage readiness (`0%–100% Ready`), core permission readiness count, and a smooth spring-animated progress bar.
- **Structured Permission Cards**: Groups permissions into **Essential Transfer & Pairing** (`Core` badge) and **Phone Clone, All Files & Background Mode** with clear icons, plain-English explanations, and interactive status pills (`Granted`, `Allow`, or `Settings`).
- **Consistent Action Dock**: Features full-width **Allow All Permissions** alongside balanced **Recheck Status** and **Continue** buttons.

---

## 9. Modern Material 3 UI, Theme Engine & Security

- **Dynamic Theme Engine**:
  - **4 Theme Modes**: `Light Mode`, `Dark Mode`, `AMOLED Pure Black (#000000)`, and `System Default`.
  - **Accent Color Customizer**: Curated presets (`Azure`, `Indigo`, `Emerald`, `Sunset`, `Crimson`, `Violet`) plus custom Hex/Swatch picker and Android 12+ **Material You Dynamic Color**.
  - **Typography & Density Controls**: Live Font Size scaling (`85%` to `125%`), Rounded vs. Compact card density, and toggleable smooth animations.
- **Security & Privacy Controls**:
  - **App Lock**: Salted SHA-256 4–8 digit PIN lock + Android `KeyguardManager` biometric/credential unlock gate on launch.
  - **Sensitive Preview Masking**: Optional privacy toggle to mask backup paths and peer identifiers.

---

## 10. Build & Installation Instructions

### Prerequisites
- **JDK 17 or JDK 21**
- **Android SDK** (`compileSdk = 36`, `minSdk = 24`, `targetSdk = 36`)

### Build Debug & Release APKs Locally
```bash
# 1. Create .env from .env.example if not already present
cp -n .env.example .env

# 2. Build Debug APK
gradle :app:assembleDebug

# 3. Build Signed Release APK (set keystore env vars or generate my-upload-key.jks)
export KEYSTORE_PATH="$PWD/my-upload-key.jks"
export STORE_PASSWORD="switchclone_release_store"
export KEY_PASSWORD="switchclone_release_key"
gradle :app:assembleRelease
```
Generated APK outputs:
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (also copied to `./SwitchClone.apk`)
- Release APK: `app/build/outputs/apk/release/app-release.apk` (also copied to `./SwitchClone-release.apk`)

### Run Unit Tests
```bash
gradle :app:testDebugUnitTest --tests "com.example.BackupCryptoAndThemeTest"
```

### Install on an Android Device
1. Transfer `SwitchClone-release.apk` or `SwitchClone.apk` to your Android phone (Android 7.0 / API 24 or newer), or install via ADB:
   ```bash
   adb install -r SwitchClone-release.apk
   ```
2. Open **SwitchClone**, complete or review **SwitchClone Quick Setup**, and grant the required permissions.

---

## 11. Telegram MTProto Backend Setup

To connect your personal Telegram account and store encrypted backups in **Saved Messages**:

1. Obtain your `TELEGRAM_API_ID` and `TELEGRAM_API_HASH` from [https://my.telegram.org/apps](https://my.telegram.org/apps).
2. Start the included Node.js MTProto backend:
   ```bash
   cd telegram-backend
   npm install
   export TELEGRAM_API_ID="YOUR_API_ID"
   export TELEGRAM_API_HASH="YOUR_API_HASH"
   export SESSION_SECRET="your-random-32-byte-secret"
   export PORT=8787
   npm start
   ```
3. In the SwitchClone app, open **Backup & Cloud → Connect**, enter your backend URL (e.g., `http://10.0.2.2:8787` on emulator or your LAN/HTTPS server URL on physical devices) and your Telegram phone number (`+1234567890`), verify the OTP sent to your Telegram app, and enter your 2FA Cloud Password if enabled.

---

## 12. Developer & Open-Source License

- **Application Name**: SwitchClone
- **Developer / Creator**: **AAKIF** ([@princemdaakif on Instagram](https://www.instagram.com/princemdaakif/))
- **License**: Released under the open-source [MIT License](./LICENSE).

**SwitchClone | Developed by AAKIF**
