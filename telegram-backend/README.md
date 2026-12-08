# SwitchClone Telegram Cloud Relay Backend

**SwitchClone | Developed by AAKIF** (`@princemdaakif`)

Self-hostable zero-dependency Node.js 18+ backend service that securely bridges **SwitchClone** Android clients to a private Telegram Bot conversation without ever embedding the Telegram `TELEGRAM_BOT_TOKEN` inside the Android APK.

## Key Capabilities

1. **Token Isolation & Short-Lived Deep-Link Pairing**:
   - Generates a random 128-bit hex token valid for 10 minutes (`/api/telegram/link/start`).
   - Polls or receives Telegram `/start <token>` updates to verify the user's private `chat_id`.
   - Issues an HMAC-SHA256 signed session bearer token bound to `(chatId, deviceId)`.

2. **Server Capability Discovery (`/api/telegram/capabilities`)**:
   - Reports whether the backend is connected to standard hosted `https://api.telegram.org` (`50 MB` upload / `20 MB` download limit) or a self-hosted **Telegram Local Bot API Server** (`2000 MB` upload/download limit).
   - Enables the SwitchClone Android client to automatically clamp split part sizes so no chunk ever exceeds the active Bot API threshold.

3. **Zero-Knowledge Encrypted Part Storage & Streaming I/O**:
   - The Android client encrypts all backup archives and large files locally using **AES-256-GCM** (`PBKDF2WithHmacSHA256`, 120,000 iterations) before upload.
   - `/api/telegram/upload` streams multipart chunks (`Complete_Backup.zip.part001`, `.part002`, ...) directly to Telegram `sendDocument` with structured identification captions (`BACKUP_ID`, `FILE_NAME`, `FILE_ID`, `PART`, `TYPE`, `STATUS`, `CHECKSUM`).
   - `/api/telegram/download` supports HTTP `Range: bytes=<offset>-` (`206 Partial Content`) so interrupted part downloads resume cleanly.

## Requirements

- **Node.js 18+** (uses built-in `http`, `crypto`, `fs`, `fetch`, `FormData`, and Web Streams — zero external npm dependencies required).
- A Telegram Bot Token created via [@BotFather](https://t.me/BotFather).

## Quick Start

```bash
cd telegram-backend
export TELEGRAM_BOT_TOKEN="123456789:AAH_your_botfather_token_here"
export SESSION_SECRET="replace-with-a-random-32-byte-secret"
export PORT=8787
node server.js
```

### Optional: Self-Hosted Local Bot API Server (Up to 2000 MB Parts)

If you run your own [telegram-bot-api](https://github.com/tdlib/telegram-bot-api) instance:

```bash
export TELEGRAM_API_BASE="http://127.0.0.1:8081"
export MAX_UPLOAD_BYTES=2097152000
export MAX_DOWNLOAD_BYTES=2097152000
node server.js
```

## REST Endpoints

| Method | Path | Description |
| :--- | :--- | :--- |
| `GET` | `/api/telegram/health` | Health check and bot username status |
| `GET` | `/api/telegram/capabilities` | Active upload/download byte limits and recommended chunk size |
| `POST` | `/api/telegram/link/start` | Starts a 10-minute `/start <token>` deep-link session |
| `GET` | `/api/telegram/link/status` | Polls pairing completion and returns signed `sessionToken` |
| `POST` | `/api/telegram/unlink` | Revokes session and removes server-indexed backup records |
| `POST` | `/api/telegram/upload` | Streams an encrypted backup part or manifest to the user's Telegram chat |
| `GET` | `/api/telegram/backups` | Lists indexed multi-part backups for the authenticated Telegram chat |
| `GET` | `/api/telegram/download` | Streams a Telegram `file_id` back to the client (supports HTTP `Range`) |
| `POST` | `/api/telegram/delete` | Deletes backup messages from Telegram chat and removes index metadata |

---
**SwitchClone | Developed by AAKIF**
