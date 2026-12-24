<div align="center">

  <h1>🛡️ TeleVault</h1>
  <p><strong>Encrypted Google Drive-style Cloud Backup &amp; Restore powered by Telegram Saved Messages</strong></p>

  <p>
    <a href="https://github.com/YOUR_USERNAME/TeleVault/releases/latest">
      <img src="https://img.shields.io/github/v/release/YOUR_USERNAME/TeleVault?style=for-the-badge&color=38BDF8&label=Latest%20Release" alt="Latest Release" />
    </a>
    <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-0F172A?style=for-the-badge&logo=android&logoColor=38BDF8" alt="Android Min SDK" />
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/License-MIT-1E3A8A?style=for-the-badge" alt="License" />
    </a>
    <a href="https://github.com/YOUR_USERNAME/TeleVault/releases">
      <img src="https://img.shields.io/github/downloads/YOUR_USERNAME/TeleVault/total?style=for-the-badge&color=0284C7&label=Downloads" alt="Downloads" />
    </a>
  </p>

  <p>
    <a href="https://github.com/YOUR_USERNAME/TeleVault/releases/latest">
      <img src="https://img.shields.io/badge/%E2%AC%87%EF%B8%8F%20Download%20Latest%20APK-GitHub%20Releases-0284C7?style=for-the-badge" alt="Download Latest APK" />
    </a>
  </p>

</div>

---

## Overview

**TeleVault** turns your personal **Telegram Saved Messages** into an organized, encrypted, Google Drive-style cloud vault for Android. Back up your photos, videos, documents, contacts, SMS, call logs, installed apps (including split APKs), and system settings without paying for recurring cloud storage plans.

Everything is encrypted locally on your device before leaving your phone, automatically split into verified chunks for large files, and tracked with a lightweight encrypted manifest so browsing and restoring stay fast and reliable.

---

## Key Features

### Google Drive-Style Interface (Material 3)
- **Home:** Live cloud status card displaying connection state, Shizuku/ADB engine status, encrypted storage used, last backup timestamp, one-tap **Back Up Now**, and a recent activity feed.
- **Backups:** Expandable snapshot categories (**System & Device**, **Communication**, **Media**, **Files & Folders**, and **Applications**) with *Full Backup* and *Essentials* presets, plus local app APK and device data managers.
- **Drive (Cloud Vault):** Search bar, category filter chips, Grid/List view toggle, sort options (Date, Size, Name), preview and metadata bottom sheets, multi-select delete, and a **`+` Upload** button for any local file or folder.
- **Settings:** Light, Dark, AMOLED, and System themes, accent presets, Material You dynamic color, compact/rounded layout options, auto-backup scheduling, App Lock (PIN + Biometrics), cache management, and engine diagnostics.

### Unlimited Cloud Storage via Telegram Saved Messages
- Sign in directly with your Telegram phone number, OTP verification code, and optional two-step verification (2FA).
- All backup archives and manifests are stored directly inside your own personal **Saved Messages** chat.
- Organized virtually using searchable message captions, category tags, and encrypted manifests—never claiming native Telegram folder creation.
- **10 Virtual Library Categories:** All Backups, Full Device Backup, Photos, Videos, Music & Audio, Documents, Contacts, SMS & Call Logs, APK Applications, and System Settings.

### End-to-End Local Encryption & Integrity
- **AES-256-GCM Local Encryption:** Every archive, uploaded file, and manifest is encrypted on-device before upload and decrypted transparently during restore.
- **Automatic Large-File Splitting & Auto-Merge:** Splits large files into SHA-256 verified parts (`.part001`, `.part002`, ...) with selectable chunk sizes (`16 MB Mobile Safe`, `32 MB Balanced`, `128 MB High-Speed Wi-Fi`, `512 MB MTProto Max Chunk`).
- **Incremental & Deduplicated Sync:** Compares local file hashes to skip unchanged files and chunks automatically.
- **Reliable Background Transfers:** Powered by WorkManager with foreground progress notifications, live transfer speed, pause/resume controls, exponential retry backoff, Wi-Fi-only gating, and wake-lock support for screen-off reliability.

### Shizuku / ADB System Settings & APK Engine
- Automatically detects **Root (`su`)**, **Shizuku / ADB**, or **Standard Non-Root** mode with live status reporting.
- Captures and restores display preferences (including dark mode), sound & vibration levels, accessibility info, wallpaper, device metadata, and safe `system` / `secure` / `global` settings tables.
- Strict safety denylist protects hardware-bound and security-critical keys from accidental overwrite.
- Selective **pre-restore checklist** with *Display*, *Sound*, and *Full Safe* presets.
- Silent batch APK and split-APK installation in Root/Shizuku mode with automatic fallback to the standard Android installer.
- Standards-compliant **VCF + JSON** contacts export and import.

---

## Setup Instructions

### Option 1: Install the APK (Recommended)
1. Download the latest APK from [**TeleVault Releases**](https://github.com/YOUR_USERNAME/TeleVault/releases/latest).
2. Open the downloaded `.apk` file on your Android device (Android 7.0 / API 24 or newer).
3. Allow installation from your browser or file manager if prompted, then launch **TeleVault**.

### First-Time App Setup
1. **Grant Permissions:** Review and grant the requested permissions on the Quick Setup screen (Media/Files, Contacts/SMS/Call Logs, Modify System Settings, and Notifications).
2. **Connect Telegram:** Open **Home** or **Drive**, tap **Sign In**, enter your phone number with country code, verify the OTP code, and complete 2FA if enabled on your account.
3. **Choose a Backup Password:** When starting your first backup, create a strong encryption password. You will need this password to unlock and restore backups on any device.
4. **(Optional) Enable Shizuku / ADB Mode:** Install and start Shizuku on your device to unlock privileged system settings capture, dark mode restore, and silent split-APK restoration.

---

## Building from Source

### Prerequisites
- Android Studio (latest stable) or JDK 21
- Android SDK Platform 36 (`minSdk 24`, `targetSdk 36`)

### Build Commands
```bash
# Clone the repository
git clone https://github.com/YOUR_USERNAME/TeleVault.git
cd TeleVault

# Run unit tests
./gradlew :app:testDebugUnitTest

# Build a debug APK
./gradlew :app:assembleDebug
```

The debug APK will be generated at `app/build/outputs/apk/debug/`.

---

## Privacy & Security
- TeleVault does not store or log your OTP codes or two-step verification passwords.
- Backups are encrypted on your device before transmission; Telegram only receives encrypted binary chunks and metadata tags.
- App Lock protects access to TeleVault with a salted SHA-256 PIN hash and optional biometric authentication.

---

## Developer

**TeleVault** — Developed by **AAKIF** (`@princemdaakif`)

- Instagram: [@princemdaakif](https://www.instagram.com/princemdaakif/)
- License: [MIT](LICENSE)
