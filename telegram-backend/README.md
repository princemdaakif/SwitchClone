# SwitchClone Official Telegram MTProto Cloud Relay Backend

**SwitchClone | Developed by AAKIF** (`@princemdaakif`)

Self-hostable Node.js 18+ backend service that connects **SwitchClone** Android clients directly to the user's personal **Telegram Saved Messages (`me` / `InputPeerSelf`)** using official **Telegram MTProto user authentication** (Phone Number → OTP Code → 2FA Cloud Password if enabled).

---

## Security & Architecture Highlights

1. **Official Telegram MTProto User Authentication (`GramJS`)**:
   - Step 1 (`/api/telegram/auth/send-code`): Initiates `auth.SendCode` with the user's phone number and official Telegram API credentials (`TELEGRAM_API_ID` & `TELEGRAM_API_HASH`).
   - Step 2 (`/api/telegram/auth/verify-code`): Completes `auth.SignIn` using the one-time login code (OTP). If two-factor authentication (`SESSION_PASSWORD_NEEDED`) is enabled on the account, transitions securely to the 2FA SRP stage.
   - Step 3 (`/api/telegram/auth/verify-2fa`): Verifies the user's Telegram 2FA Cloud Password via SRP (`account.GetPassword` + `computeCheck`).
   - **Zero Credential Retention**: OTP codes and 2FA passwords are used strictly in-memory for the single MTProto handshake request and are **never logged, cached, or written to disk**.

2. **Encrypted Session Management**:
   - The MTProto `StringSession` is encrypted at rest on the backend using **AES-256-GCM** with a key derived from `SESSION_SECRET` via `crypto.scryptSync`.
   - Client bearer tokens (`sessionToken`) are never stored in plaintext on the server—only their **SHA-256** digest (`sessionTokenHash`) is stored for constant-time lookup.
   - On Android, SwitchClone seals the bearer token inside hardware-backed **`AndroidKeyStore` (`AES/GCM/NoPadding`, 256-bit key)** before persisting to Jetpack DataStore.

3. **Direct Personal Saved Messages (`me`) Storage & 10-Category Library**:
   - Every encrypted backup chunk (`Complete_Backup.zip.part001`, `.part002`, ...) and encrypted manifest (`.manifest.enc`) is uploaded directly to the user's own **Saved Messages (`me`)**.
   - **Important Architectural Note**: Telegram Saved Messages is a single chat stream, not a native folder filesystem. SwitchClone simulates a structured 10-category folder library inside Saved Messages using standardized searchable captions, category tags, and encrypted manifests.
   - `/api/telegram/saved-messages/search` searches Saved Messages by `BACKUP_ID` and/or `CATEGORY` and parses the 9 required metadata fields (`BACKUP_ID`, `CATEGORY`, `ORIGINAL_FILENAME`, `PART_NUMBER`, `TOTAL_PARTS`, `FILE_SIZE`, `BACKUP_DATE`, `SHA256_CHECKSUM`, `DEVICE_ID`) to verify part order (`1..TOTAL_PARTS`) before restore.

---

## Requirements

- **Node.js 18+**
- Official Telegram API credentials (`TELEGRAM_API_ID` and `TELEGRAM_API_HASH`) from [https://my.telegram.org/apps](https://my.telegram.org/apps).

## Quick Start

```bash
cd telegram-backend
npm install
export TELEGRAM_API_ID="YOUR_API_ID_FROM_MY_TELEGRAM_ORG"
export TELEGRAM_API_HASH="YOUR_API_HASH_FROM_MY_TELEGRAM_ORG"
export SESSION_SECRET="replace-with-a-strong-random-32-byte-secret"
export PORT=8787
npm start
```

> You can also supply your `apiId` and `apiHash` directly in the SwitchClone Android app's **Connect Telegram Account (MTProto)** dialog if you do not pre-configure them as environment variables on the server.

---

## REST Endpoints

| Method | Path | Description |
| :--- | :--- | :--- |
| `GET` | `/api/telegram/health` | Health check, MTProto engine status, and target peer (`Saved Messages (me)`) |
| `GET` | `/api/telegram/capabilities` | Active MTProto upload/download byte limits (up to `2000 MB`) and recommended chunk size |
| `POST` | `/api/telegram/auth/send-code` | Sends official Telegram login OTP via `auth.SendCode` |
| `POST` | `/api/telegram/auth/verify-code` | Verifies OTP via `auth.SignIn`; returns `AUTHENTICATED` or `AWAITING_2FA_PASSWORD` |
| `POST` | `/api/telegram/auth/verify-2fa` | Completes SRP 2FA verification when Cloud Password is enabled |
| `GET` | `/api/telegram/auth/session` | Validates active bearer token and checks live MTProto authorization |
| `POST` | `/api/telegram/auth/logout` | Invokes MTProto `auth.LogOut` and revokes the encrypted server session |
| `POST` | `/api/telegram/upload` | Uploads an encrypted backup part or manifest directly to **Saved Messages (`me`)** |
| `GET` | `/api/telegram/backups` | Lists indexed multi-part backups and reconciles with Saved Messages captions |
| `GET` | `/api/telegram/saved-messages/search` | Searches Saved Messages by `backupId` or `category` and returns ordered part metadata |
| `GET` | `/api/telegram/download` | Streams a Saved Messages document by message ID / file reference (supports HTTP `Range`) |
| `POST` | `/api/telegram/delete` | Deletes all message parts for a `backupId` from Saved Messages |

---
**SwitchClone | Developed by AAKIF**
