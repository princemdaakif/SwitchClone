<div align="center">

  <h1>TeleVault</h1>
  <p><strong>Simple, private Cloud Backup, Photo Gallery &amp; File Manager powered by Telegram Saved Messages</strong></p>

  <p>
    <a href="https://github.com/princemdaakif/TeleVault/releases/latest">
      <img src="https://img.shields.io/github/v/release/princemdaakif/TeleVault?style=for-the-badge&color=0B84FE&label=Latest%20Release" alt="Latest Release" />
    </a>
    <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-0F172A?style=for-the-badge&logo=android&logoColor=38BDF8" alt="Android Min SDK" />
    <img src="https://img.shields.io/badge/License-MIT-1E3A8A?style=for-the-badge" alt="License" />
  </p>

  <p>
    <a href="https://github.com/princemdaakif/TeleVault/releases/latest">
      <img src="https://img.shields.io/badge/%E2%AC%87%EF%B8%8F%20Download%20Latest%20APK-GitHub%20Releases-0B84FE?style=for-the-badge" alt="Download Latest APK" />
    </a>
  </p>

</div>

---

## Overview

**TeleVault** turns your personal **Telegram Saved Messages** into a fast, clean, Google-style cloud backup vault, photo gallery, and file manager for Android. Enjoy unlimited personal cloud storage for photos, videos, documents, installed apps, contacts, SMS, call logs, and safe device settings without recurring subscription fees.

Every file is encrypted locally on your device before upload, split automatically behind the scenes when large, and presented as a single clean entry inside the app.

---

## Key Features

- **Simple 2-Step First Launch:** Connect your Telegram account (Phone → Verification Code → 2FA if enabled), grant essential permissions, and launch straight into the app.
- **Home:** Clean backup status card, one-tap **Back Up Now**, and recent files & photos strip with a rounded search bar and profile menu.
- **Photos:** Chronological timeline grouped by date with sticky headers, pinch-to-zoom grid, simple album filters (*All, Camera, Videos, Screenshots, Cloud Only*), Daily Auto-Backup rules, and safe **Free Up Space**.
- **Files:** Dual-mode **Cloud Drive** and **Device Storage** manager with breadcrumbs, category chips, Grid/List toggle, sorting, multi-select actions, and a `+` upload menu.
- **Backup:** Clean device backup switches for **System Settings**, **Apps & Split APKs**, **Contacts**, **SMS**, and **Call Logs** with one-tap **Back Up Now** and **Restore**.
- **Direct In-App Streaming:** Stream cloud videos, audio, photos, PDFs, and text files directly without waiting for full downloads. Large split files seek smoothly and auto-merge on download/restore.
- **Shizuku / ADB Support (Optional):** Safe backup and restore for Android system, secure, and global settings (with strict safety denylist) plus silent app installs when Shizuku is active.
- **Smooth 120Hz Experience:** Local-first Room index, bounded thumbnail & stream caching, and native high refresh rate display support (90Hz / 120Hz).

---

## Installation

1. Download the latest APK from [**TeleVault Releases**](https://github.com/princemdaakif/TeleVault/releases/latest).
2. Open the downloaded `.apk` on your Android device (Android 7.0 / API 24 or newer).
3. Allow installation from your browser or file manager if prompted, then launch **TeleVault**.
4. Complete the 2-step onboarding to connect Telegram and grant permissions.

---

## Building from Source

```bash
# Clone the repository
git clone https://github.com/princemdaakif/TeleVault.git
cd TeleVault

# Run unit tests
./gradlew :app:testDebugUnitTest

# Build a debug APK
./gradlew :app:assembleDebug
```

---

## Privacy & Security

- OTP verification codes and two-step verification passwords are never stored or logged.
- Telegram sessions are sealed in Android KeyStore.
- Files and backup snapshots are encrypted locally with AES-256-GCM before upload and verified with SHA-256 on restore.

---

## Developer

**TeleVault** — Developed by: **AAKIF** (`@princemdaakif`)
- Instagram: [@princemdaakif](https://www.instagram.com/princemdaakif/)
