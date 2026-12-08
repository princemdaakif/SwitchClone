# SwitchClone

**SwitchClone | Developed by AAKIF** (`@princemdaakif`)

SwitchClone is an open-source Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, and **MVVM Clean Architecture**. It unifies high-speed offline peer-to-peer file sharing, complete Old-to-New Phone Cloning, Local Root & Non-Root App/Device Backup, and an encrypted **Telegram Cloud Backup & Large-File Auto-Split/Merge System** in a modern, customizable dashboard.

---

## Table of Contents

1. [Overview & Core Pillars](#1-overview--core-pillars)
2. [Telegram Cloud Backup & Auto-Split / Auto-Merge Architecture](#2-telegram-cloud-backup--auto-split--auto-merge-architecture)
3. [Supported Android Backup & Restore Categories](#3-supported-android-backup--restore-categories)
4. [Offline Wi-Fi Direct Share & Complete Phone Clone](#4-offline-wi-fi-direct-share--complete-phone-clone)
5. [Root, Shizuku & Non-Root Capabilities](#5-root-shizuku--non-root-capabilities)
6. [Modern Material 3 UI, Theme Engine & Security](#6-modern-material-3-ui-theme-engine--security)
7. [Android Permissions & Platform Limitations](#7-android-permissions--platform-limitations)
8. [Project Architecture](#8-project-architecture)
9. [Build & Installation Instructions](#9-build--installation-instructions)
10. [Telegram Cloud Relay Server Setup](#10-telegram-cloud-relay-server-setup)
11. [Developer & Open-Source License](#11-developer--open-source-license)

---

## 1. Overview & Core Pillars

SwitchClone combines four major Android utilities into one cohesive application without duplicate screens or fragmented workflows:

- **Offline High-Speed File Sharing**: Multi-stream TCP over Wi-Fi Direct (`WifiP2pManager`) and LAN sockets with QR pairing, resumable byte-offset transfers, and automatic SHA-256 verification.
- **Complete Phone Clone Wizard**: Guided Old Device → New Device migration for Contacts, SMS, Call Logs, Installed APKs, Photos, Videos, Music, and Documents.
- **Local App & Device Backup Center**: Swift Backup-style local backup for APKs, private `/data/data/<package>` app data (Root), Contacts VCF, SMS JSON, Call Logs JSON, Wallpaper, and Wi-Fi configs.
- **Telegram Cloud Backup & Restore**: Client-side **AES-256-GCM** encrypted cloud backup to a linked private Telegram Bot conversation with automatic large-file splitting (`.part001`, `.part002`, ...), structured part identification headers, checkpointed resumable uploads/downloads, and buffered auto-merge + verification on restore.

---

## 2. Telegram Cloud Backup & Auto-Split / Auto-Merge Architecture

### Client-Side Zero-Knowledge Encryption
- Every backup archive (`Complete_Backup_YYYYMMDD_HHmmss.zip`) or single large file is encrypted **on-device** before leaving the phone.
- **Cipher**: `AES/GCM/NoPadding` (256-bit key, 96-bit random IV per part, 128-bit authentication tag).
- **Key Derivation**: `PBKDF2WithHmacSHA256` with **120,000 iterations** and a random 16-byte salt per part.
- **No Hardcoded Bot Tokens**: The Android APK never stores a Telegram Bot Token. Linking uses a short-lived `/start <token>` deep-link handshake mediated by the self-hostable `telegram-backend` service.

### Automatic Large File Splitting
- Standard hosted Telegram Bot API enforces a **50 MB upload limit** (`sendDocument`) and a **20 MB download limit** (`getFile`), while self-hosted Local Bot API servers support up to **2000 MB**.
- SwitchClone queries `/api/telegram/capabilities` before every backup and clamps the split chunk size (`16 MB Bot API Safe`, `19 MB Bot API Max`, `128 MB`, or `512 MB`) so no part ever exceeds the active Telegram limit.
- Both full multi-category ZIP archives and standalone large files (4K videos, large APKs, RAR/ZIP archives, documents) are streamed through a 64 KB buffer into numbered parts preserving the original filename:
  - `Complete_Backup_20261207_103000.zip.part001`
  - `Complete_Backup_20261207_103000.zip.part002`
  - `Complete_Backup_20261207_103000.zip.part003`

### Structured Identification Metadata on Every Telegram Part
Every uploaded part carries structured metadata in its Telegram message caption and indexed manifest so SwitchClone can identify, order, and verify multi-part backups reliably:

```text
BACKUP_ID: BKP_20261207_103000
FILE_NAME: Complete_Backup_20261207_103000.zip
FILE_ID: FILE_001
PART: 001/005
TYPE: FULL_BACKUP
STATUS: UPLOADED
SIZE: 16777216
CHECKSUM: <SHA256_HASH>
```

### Smart Auto-Download, Verification & Buffered Auto-Merge
When restoring a backup from Telegram Cloud:
1. **Part Discovery & Ordering**: Fetches the encrypted manifest and orders all parts strictly by their `PART: XXX/YYY` metadata index (`1..totalParts`), independent of Telegram message arrival order.
2. **Pre-Flight Completeness & Storage Check**: Verifies that no part index is missing or duplicated and checks device free space via `StatFs`.
3. **Resumable Part Download & Checksum Verification**: Downloads each `.partNNN` file with HTTP `Range` support (`206 Partial Content`) and verifies its encrypted SHA-256 hash before accepting it.
4. **Buffered Decryption & Auto-Merge**: Streams each verified part through `AES-256-GCM` decryption in 64 KB buffers directly into the reconstructed original file (`Complete_Backup_20261207_103000.zip` or original large filename) without loading large files into RAM.
5. **Whole-File Integrity & Safe Cleanup**: Verifies the merged file's SHA-256 checksum against the manifest, extracts categories with strict Zip-Slip canonical path validation, and deletes temporary `.partNNN` files only after verification succeeds.

---

## 3. Supported Android Backup & Restore Categories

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

## 4. Offline Wi-Fi Direct Share & Complete Phone Clone

- **5-Category File Picker**: Browse and filter installed **Apps**, **Photos**, **Videos**, **Music**, and **Files/Folders** with instant search and batch selection.
- **Radar Peer Discovery + QR Pairing**: Discover nearby devices over Android `WifiP2pManager` or scan a `SwitchClone` JSON QR code (`CameraX` + `ML Kit Barcode Scanning`) for instant connection.
- **Multi-Stream Resumable TCP Engine**: Configurable 1–8 parallel socket threads, automatic byte-offset resume (`RESUME <offset>`), real-time speed/ETA telemetry, and end-to-end SHA-256 file integrity checks.
- **Foreground Transfer Service**: Runs inside a `connectedDevice` / `dataSync` foreground service with partial `WakeLock` and `WifiLock` so large migrations continue reliably when the screen turns off.

---

## 5. Root, Shizuku & Non-Root Capabilities

SwitchClone automatically detects the device's privilege level and adapts cleanly:

- **Standard (Non-Root Mode)**: Works out of the box on every Android 8.0+ (API 26+) device. Backs up all user-installed APKs (including split APKs), Contacts, SMS, Call Logs, Settings snapshots, Wallpaper, Media, and SAF folders; restores APKs via Android's official `PackageInstaller` prompt.
- **Shizuku Mode**: Optional toggle in Phone Clone & Settings to assist multi-APK installation workflows when Shizuku is active on the device.
- **Root Mode (`su`)**: Automatically detected via `su -c id`. Unlocks private `/data/data/<package>` app data backup/restore with SELinux context preservation (`restorecon -R`) and silent background batch APK installation.

---

## 6. Modern Material 3 UI, Theme Engine & Security

- **Dynamic Theme Engine**:
  - **4 Theme Modes**: `Light Mode`, `Dark Mode`, `AMOLED Pure Black (#000000)`, and `System Default`.
  - **Accent Color Customizer**: Curated presets (`Electric Blue`, `Emerald Mint`, `Royal Violet`, `Sunset Orange`, `Rose Crimson`, `Cyan Teal`) plus custom Hex/Swatch picker and Android 12+ **Material You Dynamic Color**.
  - **Typography & Density Controls**: Live Font Size scaling (`85%` to `130%`), Rounded vs. Compact card density, and toggleable smooth screen/card animations.
- **Security & Privacy Controls**:
  - **App Lock**: Salted SHA-256 4-digit PIN lock + Android `BiometricPrompt` fingerprint/face unlock gate on launch.
  - **Sensitive Preview Masking**: Optional privacy toggle to hide sensitive content previews in lists.
- **Searchable Advanced Settings Dashboard**: Instant search across General, Appearance, Transfer & Clone, Telegram Cloud, Security & Privacy, Permissions, and About sections.

---

## 7. Android Permissions & Platform Limitations

SwitchClone adheres to least-privilege permission design and explains why each permission is used:

- **Nearby Wi-Fi / Location (`NEARBY_WIFI_DEVICES`, `ACCESS_FINE_LOCATION`)**: Required by Android's `WifiP2pManager` for local peer discovery.
- **Contacts, SMS, Call Logs (`READ/WRITE_CONTACTS`, `READ_SMS`, `READ/WRITE_CALL_LOG`)**: Used exclusively when the user selects Communication categories in Phone Clone or Backup/Restore.
- **Storage & Media (`READ_MEDIA_*` / SAF / `MANAGE_EXTERNAL_STORAGE`)**: Used to back up and restore user photos, videos, music, downloads, and documents.
- **Package Installation (`REQUEST_INSTALL_PACKAGES`)**: Used to launch Android's official `PackageInstaller` when restoring backed-up APKs.
- **Modify System Settings (`WRITE_SETTINGS`)**: Optional permission required by Android only when writing back adjustable `Settings.System` values (e.g., screen brightness/timeout).

### Honest Android OS Security Boundaries
- On **non-rooted** Android devices, the OS sandbox prevents third-party apps from reading `/data/data/<package>` of other apps or reading raw WPA/WPA2 passphrases. SwitchClone backs up full APKs + public media/documents on non-root devices, and enables private app data & raw Wi-Fi config backup when Root access is available.
- On Android 4.4+, direct programmatic restoration into the system `Telephony.Sms` provider requires the app to temporarily hold the Default SMS role; when not held, SwitchClone safely exports the restored SMS archive to `Downloads/SwitchClone/Restored/` for inspection or import.

---

## 8. Project Architecture

```text
SwitchClone/
├── app/src/main/java/com/example/
│   ├── MainActivity.kt                  # Edge-to-edge M3 Scaffold, Bottom NavigationBar, AppLock gate & NavHost
│   ├── backup/
│   │   ├── BackupCryptoEngine.kt        # AES-256-GCM PBKDF2 streaming encrypt, large-file split, buffered merge & Zip-Slip guard
│   │   ├── BackupEngine.kt              # Local Root & Non-Root APK, app data, Contacts/SMS/CallLog/Wallpaper backup engine
│   │   ├── CloudBackupEngine.kt         # Telegram Cloud backup coordinator, capability check, split part captions & Room checkpoints
│   │   ├── CloudCategoryScanner.kt      # Collectors for System, Communication, Media, Files (SAF) & Applications
│   │   ├── CloudRestoreManager.kt       # Ordered part downloader, SHA-256 verifier, buffered auto-merge & category restorer
│   │   ├── TelegramBackupWorker.kt      # WorkManager scheduled daily/weekly encrypted cloud backup worker
│   │   ├── TelegramCloudClient.kt       # OkHttp client with exponential backoff & HTTP Range resumable downloads
│   │   └── TelegramCloudModels.kt       # Manifests, part descriptors, chunk presets & progress state models
│   ├── data/
│   │   ├── local/
│   │   │   ├── SettingsRepository.kt    # DataStore persistence for theme, cloud settings, chunk preset & salted PIN hash
│   │   │   └── TransferHistoryDatabase.kt # Room DB v3 (transfers, cloud runs, per-part checkpoints & SAF folders)
│   │   └── model/AppModels.kt           # Core domain & UI models
│   ├── transfer/                        # Wi-Fi Direct manager, multi-stream TCP engine, foreground service & QR helper
│   └── ui/
│       ├── MainViewModel.kt             # Centralized MVVM state holder
│       ├── components/                  # Reusable tactile M3 cards, skeleton shimmer, headers & QR dialogs
│       ├── screens/                     # Home, Backup & Cloud, Phone Clone, Send Picker, Radar, Receive, History, Settings & AppLock
│       └── theme/                       # Centralized Theme.kt, Color.kt, Type.kt & LocalAppDesignTokens
├── telegram-backend/
│   ├── server.js                        # Zero-dependency Node.js Telegram Bot API relay with streaming upload & Range download
│   └── README.md                        # Backend deployment guide
├── LICENSE                              # MIT License
└── README.md                            # Project documentation
```

---

## 9. Build & Installation Instructions

### Prerequisites
- **JDK 17+**
- **Android SDK** (`compileSdk = 36`, `minSdk = 26`, `targetSdk = 35`)

### Build Debug APK via Gradle
```bash
gradle assembleDebug
```
The compiled APK is generated at:
```text
app/build/outputs/apk/debug/app-debug.apk
```
A pre-built copy is also exported to the repository root as `./SwitchClone.apk`.

### Run Unit Tests
```bash
gradle :app:testDebugUnitTest
```

---

## 10. Telegram Cloud Relay Server Setup

To enable Telegram Cloud Backup & Restore with your own Telegram Bot:

1. Create a bot via [@BotFather](https://t.me/BotFather) on Telegram and copy your `TELEGRAM_BOT_TOKEN`.
2. Start the included Node.js relay server:
   ```bash
   cd telegram-backend
   export TELEGRAM_BOT_TOKEN="YOUR_BOTFATHER_TOKEN"
   export SESSION_SECRET="your-random-32-byte-secret"
   export PORT=8787
   node server.js
   ```
3. In the SwitchClone app, open **Backup & Cloud → Connect**, enter your relay server URL (e.g., `http://10.0.2.2:8787` on emulator or your LAN/HTTPS server URL on physical devices), and tap **Open Telegram Bot** to complete one-tap linking.

---

## 11. Developer & Open-Source License

- **Application Name**: SwitchClone
- **Developer / Creator**: **AAKIF** ([@princemdaakif on Instagram](https://www.instagram.com/princemdaakif/))
- **License**: Released under the open-source [MIT License](./LICENSE).

**SwitchClone | Developed by AAKIF**
