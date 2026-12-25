import { Buffer as TeleBuffer } from "buffer";
import { TelegramClient, Api, WebSocketTransport, helpers, client as teleprotoClient } from "teleproto";
import { StringSession } from "teleproto/sessions";

if (typeof globalThis.Buffer === "undefined" || typeof globalThis.Buffer.isBuffer !== "function") {
  globalThis.Buffer = TeleBuffer;
}

(function () {
  // Built-in Telegram Web MTProto parameters (can be overridden by optional user-supplied apiId/apiHash)
  const DEFAULT_API_ID = 2496;
  const DEFAULT_API_HASH = "8da85b0d5bfe62527e5b244c209159c3";

  let activeClient = null;
  let activeSessionStr = "";
  let activeApiId = DEFAULT_API_ID;
  let activeApiHash = DEFAULT_API_HASH;
  const pendingAuthAttempts = new Map();

  function maskPhone(phone) {
    if (!phone || phone.length < 6) return phone || "";
    return phone.slice(0, 4) + "****" + phone.slice(-3);
  }

  function formatFriendlyError(err) {
    const raw = String((err && (err.errorMessage || err.error_message || err.message)) || err || "Unknown Telegram error");
    if (raw.includes("PHONE_NUMBER_INVALID")) {
      return "Invalid phone number. Include your country code (for example: +919876543210).";
    }
    if (raw.includes("PHONE_NUMBER_BANNED")) {
      return "This phone number is restricted by Telegram.";
    }
    if (raw.includes("PHONE_CODE_INVALID")) {
      return "Incorrect verification code. Please check the code in your Telegram app and try again.";
    }
    if (raw.includes("PHONE_CODE_EXPIRED")) {
      return "Verification code expired. Please request a new code.";
    }
    if (raw.includes("PASSWORD_HASH_INVALID")) {
      return "Incorrect 2FA Cloud Password. Please try again.";
    }
    const floodMatch = raw.match(/FLOOD_WAIT_(\d+)/);
    if (floodMatch) {
      const secs = Number(floodMatch[1]) || 30;
      const mins = Math.ceil(secs / 60);
      return secs >= 60
        ? `Too many attempts. Telegram asked to wait about ${mins} minute(s).`
        : `Too many attempts. Please wait ${secs} seconds and try again.`;
    }
    if (raw.includes("API_ID_INVALID") || raw.includes("API_HASH_INVALID")) {
      return "Telegram API ID/Hash rejected. Check your optional API Config.";
    }
    if (raw.includes("AUTH_KEY_UNREGISTERED") || raw.includes("SESSION_REVOKED")) {
      return "Your Telegram session expired. Please sign in again.";
    }
    return raw;
  }

  function emitAuthProgress(msg) {
    try {
      if (
        globalThis.TeleVaultNativeBridge &&
        typeof globalThis.TeleVaultNativeBridge.onAuthProgress === "function"
      ) {
        globalThis.TeleVaultNativeBridge.onAuthProgress(String(msg || ""));
      }
    } catch (_) {}
  }

  function uint8ToBase64(u8) {
    let binary = "";
    const step = 0x8000;
    for (let i = 0; i < u8.length; i += step) {
      binary += String.fromCharCode.apply(null, u8.subarray(i, i + step));
    }
    return btoa(binary);
  }

  function base64ToUint8(b64) {
    const binary = atob(b64);
    const len = binary.length;
    const out = new Uint8Array(len);
    for (let i = 0; i < len; i++) {
      out[i] = binary.charCodeAt(i);
    }
    return out;
  }

  function toMtprotoBytes(u8) {
    if (TeleBuffer.isBuffer(u8)) return u8;
    if (u8 instanceof Uint8Array) {
      return TeleBuffer.from(u8.buffer, u8.byteOffset, u8.byteLength);
    }
    if (u8 instanceof ArrayBuffer) {
      return TeleBuffer.from(u8);
    }
    return TeleBuffer.from(u8);
  }

  async function ensureClient(sessionString, apiIdOverride, apiHashOverride) {
    const nextApiId = Number(apiIdOverride) > 0 ? Number(apiIdOverride) : activeApiId || DEFAULT_API_ID;
    const nextApiHash = (apiHashOverride && String(apiHashOverride).trim()) ? String(apiHashOverride).trim() : (activeApiHash || DEFAULT_API_HASH);
    const nextSession = typeof sessionString === "string" ? sessionString : "";

    const needsRecreate =
      !activeClient ||
      nextApiId !== activeApiId ||
      nextApiHash !== activeApiHash ||
      (nextSession && nextSession !== activeSessionStr);

    if (needsRecreate) {
      if (activeClient) {
        try {
          await activeClient.disconnect();
        } catch (_) {}
      }
      activeApiId = nextApiId;
      activeApiHash = nextApiHash;
      activeSessionStr = nextSession;
      activeClient = new TelegramClient(
        new StringSession(nextSession),
        activeApiId,
        activeApiHash,
        {
          transport: new WebSocketTransport(),
          connectionRetries: 2,
          retryDelay: 800,
          timeout: 10,
          autoReconnect: true,
          floodSleepThreshold: 10,
          deviceModel: "TeleVault Android",
          systemVersion: "Android 14",
          appVersion: "1.0.0"
        }
      );
    }

    if (!activeClient.connected) {
      await activeClient.connect();
    }
    return activeClient;
  }

  async function fetchCurrentUserSummary(client, fallbackPhone) {
    try {
      const me = await client.getMe();
      if (me) {
        const name = [me.firstName, me.lastName].filter(Boolean).join(" ").trim();
        return name || me.username || fallbackPhone;
      }
    } catch (_) {}
    return fallbackPhone;
  }

  async function ensureLibraryWelcomeInSavedMessages(client) {
    try {
      const msgs = await client.getMessages("me", { limit: 20 });
      for (const m of msgs || []) {
        if (m && typeof m.message === "string" && m.message.includes("#TeleVault_Library_Index")) {
          return;
        }
      }
      const welcome = [
        "TeleVault Backups — Personal Saved Messages Cloud Vault",
        "#TeleVault #TeleVault_Library_Index #TeleVault_Backups",
        "",
        "Encrypted backups stored privately in your Saved Messages."
      ].join("\n");
      await client.sendMessage("me", { message: welcome });
    } catch (_) {}
  }

  const handlers = {
    async sendCode(params) {
      const phone = String(params.phoneNumber || "").trim();
      const apiId = Number(params.apiId) > 0 ? Number(params.apiId) : DEFAULT_API_ID;
      const apiHash = (params.apiHash && String(params.apiHash).trim()) ? String(params.apiHash).trim() : DEFAULT_API_HASH;

      emitAuthProgress("Connecting to Telegram...");
      const client = await ensureClient("", apiId, apiHash);
      emitAuthProgress("Sending verification code...");

      let res;
      try {
        res = await client.sendCode({ apiId, apiHash }, phone);
      } catch (err) {
        const raw = String((err && (err.errorMessage || err.message)) || err || "");
        const migrateMatch = raw.match(/(?:PHONE_MIGRATE|NETWORK_MIGRATE)_(\d+)/);
        if (migrateMatch) {
          emitAuthProgress("Switching to your regional server...");
          const targetDc = Number(migrateMatch[1]);
          if (targetDc > 0 && typeof client._switchDC === "function") {
            await client._switchDC(targetDc);
          }
          emitAuthProgress("Sending verification code...");
          res = await client.sendCode({ apiId, apiHash }, phone);
        } else {
          throw err;
        }
      }

      const attemptId = "att_" + Date.now() + "_" + Math.random().toString(36).slice(2);

      pendingAuthAttempts.set(attemptId, {
        phoneNumber: phone,
        phoneMasked: maskPhone(phone),
        phoneCodeHash: res.phoneCodeHash,
        apiId,
        apiHash
      });

      emitAuthProgress("");
      return {
        authAttemptId: attemptId,
        phoneMasked: maskPhone(phone),
        codeDeliveryType: res.isCodeViaApp ? "Telegram App (chat message from Telegram)" : "SMS / Telegram Verification"
      };
    },

    async verifyOtp(params) {
      const pending = pendingAuthAttempts.get(params.authAttemptId);
      if (!pending) {
        throw new Error("Login session expired. Please request a new OTP code.");
      }
      emitAuthProgress("Signing in & syncing vault...");
      const client = await ensureClient(activeSessionStr, pending.apiId, pending.apiHash);
      let codeStr = String(params.otpCode || "").trim();
      try {
        const authRes = await client.invoke(
          new Api.auth.SignIn({
            phoneNumber: pending.phoneNumber,
            phoneCodeHash: pending.phoneCodeHash,
            phoneCode: codeStr
          })
        );
        codeStr = "";
        if (authRes && authRes.className === "auth.AuthorizationSignUpRequired") {
          throw new Error("This phone number does not have an active Telegram account.");
        }
        const displayUser = await fetchCurrentUserSummary(client, pending.phoneMasked);
        const sessionString = String(client.session.save() || "");
        activeSessionStr = sessionString;
        pendingAuthAttempts.delete(params.authAttemptId);

        // Fire-and-forget welcome index message so login feels instant
        ensureLibraryWelcomeInSavedMessages(client).catch(() => {});
        emitAuthProgress("");

        return {
          status: "AUTHENTICATED",
          sessionString,
          phoneMasked: pending.phoneMasked,
          userSummary: displayUser,
          chatLabel: "Saved Messages (" + displayUser + ")"
        };
      } catch (err) {
        codeStr = "";
        const errMsg = String((err && (err.errorMessage || err.message)) || err || "");
        if (errMsg.includes("SESSION_PASSWORD_NEEDED")) {
          let hint = "";
          try {
            const pwdInfo = await client.invoke(new Api.account.GetPassword());
            hint = (pwdInfo && pwdInfo.hint) || "";
          } catch (_) {}
          emitAuthProgress("");
          return {
            status: "AWAITING_2FA_PASSWORD",
            phoneMasked: pending.phoneMasked,
            passwordHint: hint
          };
        }
        emitAuthProgress("");
        throw new Error(formatFriendlyError(err));
      }
    },

    async verify2fa(params) {
      const pending = pendingAuthAttempts.get(params.authAttemptId);
      if (!pending) {
        throw new Error("Login session expired. Please restart login.");
      }
      emitAuthProgress("Signing in & syncing vault...");
      const client = await ensureClient(activeSessionStr, pending.apiId, pending.apiHash);
      let pwdStr = String(params.password2fa || "");
      try {
        await client.signInWithPassword(
          { apiId: pending.apiId, apiHash: pending.apiHash },
          {
            password: async () => pwdStr,
            onError: (e) => {
              throw e;
            }
          }
        );
        pwdStr = "";
        const displayUser = await fetchCurrentUserSummary(client, pending.phoneMasked);
        const sessionString = String(client.session.save() || "");
        activeSessionStr = sessionString;
        pendingAuthAttempts.delete(params.authAttemptId);

        ensureLibraryWelcomeInSavedMessages(client).catch(() => {});
        emitAuthProgress("");

        return {
          status: "AUTHENTICATED",
          sessionString,
          phoneMasked: pending.phoneMasked,
          userSummary: displayUser,
          chatLabel: "Saved Messages (" + displayUser + ")"
        };
      } catch (err) {
        emitAuthProgress("");
        throw new Error(formatFriendlyError(err));
      } finally {
        pwdStr = "";
      }
    },

    async logout(params) {
      try {
        const client = await ensureClient(params.sessionString || activeSessionStr);
        await client.invoke(new Api.auth.LogOut());
      } catch (_) {}
      try {
        if (activeClient) await activeClient.disconnect();
      } catch (_) {}
      activeClient = null;
      activeSessionStr = "";
      pendingAuthAttempts.clear();
      return { ok: true };
    },

    async uploadSavedMessagesDocument(params) {
      const client = await ensureClient(params.sessionString);
      const uploadId = String(params.uploadId || "");
      const partFileName = String(params.fileName || "backup.part");
      const caption = String(params.caption || "");
      const declaredSize = Number(params.fileSize || 0);
      const hasSliceBridge =
        globalThis.TeleVaultNativeBridge &&
        typeof globalThis.TeleVaultNativeBridge.readLocalPartSlice === "function";

      const MTPROTO_PART_SIZE = 524288; // 512 KB (Telegram MTProto maximum sub-part size)
      const BIG_FILE_THRESHOLD = 10 * 1024 * 1024; // 10 MB

      let totalBytes = declaredSize;
      const emitProgress = (sentBytes) => {
        try {
          if (
            globalThis.TeleVaultNativeBridge &&
            typeof globalThis.TeleVaultNativeBridge.onUploadProgress === "function"
          ) {
            const clamped = Math.max(0, Math.min(totalBytes || sentBytes, Math.round(sentBytes)));
            globalThis.TeleVaultNativeBridge.onUploadProgress(uploadId, clamped, totalBytes || clamped);
          }
        } catch (_) {}
      };

      let inputFile;
      const resumeKey = String(params.resumeKey || "");
      const concurrency = Math.max(1, Math.min(4, Number(params.concurrency || 4)));
      const hasResumeBridge =
        resumeKey &&
        globalThis.TeleVaultNativeBridge &&
        typeof globalThis.TeleVaultNativeBridge.loadUploadResumeState === "function" &&
        typeof globalThis.TeleVaultNativeBridge.saveUploadResumeState === "function" &&
        typeof globalThis.TeleVaultNativeBridge.clearUploadResumeState === "function";

      if (hasSliceBridge && declaredSize > 0) {
        const isBig = totalBytes > BIG_FILE_THRESHOLD;
        const totalParts = Math.max(1, Math.ceil(totalBytes / MTPROTO_PART_SIZE));
        const completedParts = new Set();
        let fileId = null;

        if (hasResumeBridge) {
          try {
            const rawState = globalThis.TeleVaultNativeBridge.loadUploadResumeState(resumeKey);
            if (rawState) {
              const parsed = JSON.parse(rawState);
              if (
                parsed &&
                parsed.fileIdStr &&
                Number(parsed.totalParts) === totalParts &&
                Array.isArray(parsed.doneParts) &&
                typeof helpers.returnBigInt === "function"
              ) {
                fileId = helpers.returnBigInt(String(parsed.fileIdStr));
                for (const p of parsed.doneParts) {
                  const idx = Number(p);
                  if (idx >= 0 && idx < totalParts) completedParts.add(idx);
                }
              }
            }
          } catch (_) {
            fileId = null;
            completedParts.clear();
          }
        }
        if (!fileId) {
          fileId = helpers.generateRandomLong(true);
        }
        const fileIdStr = String(fileId.toString());

        const persistResume = () => {
          if (!hasResumeBridge) return;
          try {
            globalThis.TeleVaultNativeBridge.saveUploadResumeState(
              resumeKey,
              JSON.stringify({
                fileIdStr,
                totalParts,
                doneParts: Array.from(completedParts)
              })
            );
          } catch (_) {}
        };

        let sentBytes = 0;
        const pendingIndices = [];
        for (let i = 0; i < totalParts; i++) {
          const off = i * MTPROTO_PART_SIZE;
          const partLen = Math.min(MTPROTO_PART_SIZE, totalBytes - off);
          if (completedParts.has(i)) {
            sentBytes += partLen;
          } else {
            pendingIndices.push(i);
          }
        }
        emitProgress(sentBytes);

        let queueCursor = 0;
        let firstError = null;
        let completedSinceSave = 0;

        const runWorker = async () => {
          while (!firstError) {
            const cursor = queueCursor++;
            if (cursor >= pendingIndices.length) return;
            const partIdx = pendingIndices[cursor];
            const offset = partIdx * MTPROTO_PART_SIZE;
            const wantedLen = Math.min(MTPROTO_PART_SIZE, totalBytes - offset);
            const b64 = globalThis.TeleVaultNativeBridge.readLocalPartSlice(uploadId, offset, wantedLen);
            if (!b64) {
              firstError = new Error("Unable to read backup part slice at offset " + offset);
              return;
            }
            const sliceU8 = base64ToUint8(b64);
            const payloadBytes = toMtprotoBytes(sliceU8);

            let uploaded = false;
            let lastErr = null;
            for (let attempt = 1; attempt <= 4; attempt++) {
              try {
                const req = isBig
                  ? new Api.upload.SaveBigFilePart({
                      fileId,
                      filePart: partIdx,
                      fileTotalParts: totalParts,
                      bytes: payloadBytes
                    })
                  : new Api.upload.SaveFilePart({
                      fileId,
                      filePart: partIdx,
                      bytes: payloadBytes
                    });
                await client.invoke(req);
                uploaded = true;
                break;
              } catch (err) {
                lastErr = err;
                if (attempt < 4) {
                  await new Promise((r) => setTimeout(r, 600 * attempt));
                }
              }
            }
            if (!uploaded) {
              persistResume();
              firstError = lastErr || new Error("Failed to upload MTProto part " + (partIdx + 1) + "/" + totalParts);
              return;
            }
            completedParts.add(partIdx);
            sentBytes += sliceU8.byteLength;
            emitProgress(sentBytes);
            completedSinceSave++;
            if (completedSinceSave >= 4) {
              completedSinceSave = 0;
              persistResume();
            }
          }
        };

        const workerCount = Math.min(concurrency, pendingIndices.length || 1);
        await Promise.all(Array.from({ length: workerCount }, () => runWorker()));
        if (firstError) {
          persistResume();
          throw firstError;
        }
        if (hasResumeBridge) {
          try {
            globalThis.TeleVaultNativeBridge.clearUploadResumeState(resumeKey);
          } catch (_) {}
        }

        inputFile = isBig
          ? new Api.InputFileBig({
              id: fileId,
              parts: totalParts,
              name: partFileName
            })
          : new Api.InputFile({
              id: fileId,
              parts: totalParts,
              name: partFileName,
              md5Checksum: ""
            });
      } else {
        const resp = await fetch("https://web.telegram.org/__televault_local_part__/" + uploadId);
        if (!resp.ok) {
          throw new Error("Unable to read local backup part for upload (" + resp.status + ")");
        }
        const arrayBuf = await resp.arrayBuffer();
        const rawBuf = TeleBuffer.from(arrayBuf);
        totalBytes = rawBuf.byteLength;
        emitProgress(0);

        const CustomFileCtor = teleprotoClient && teleprotoClient.uploads && teleprotoClient.uploads.CustomFile;
        const uploadSource = CustomFileCtor
          ? new CustomFileCtor(partFileName, totalBytes, "", rawBuf)
          : new File([arrayBuf], partFileName, { type: "application/octet-stream" });

        inputFile = await client.uploadFile({
          file: uploadSource,
          workers: 1,
          onProgress: (fraction) => {
            const pct = Number.isFinite(fraction) ? Math.max(0, Math.min(1, fraction)) : 0;
            emitProgress(pct * totalBytes);
          }
        });
      }

      const sendMediaRequest = new Api.messages.SendMedia({
        peer: "me",
        media: new Api.InputMediaUploadedDocument({
          file: inputFile,
          mimeType: "application/octet-stream",
          attributes: [new Api.DocumentAttributeFilename({ fileName: partFileName })],
          forceFile: true
        }),
        message: caption,
        randomId: helpers.generateRandomLong(true)
      });

      const result = await client.invoke(sendMediaRequest);
      emitProgress(totalBytes);

      let msgId = 0;
      if (result && typeof result.id === "number" && result.id > 0) {
        msgId = result.id;
      } else {
        try {
          const resolved = typeof client._getResponseMessage === "function"
            ? client._getResponseMessage(sendMediaRequest, result, "me")
            : null;
          if (resolved && typeof resolved.id === "number" && resolved.id > 0) {
            msgId = resolved.id;
          }
        } catch (_) {}
      }
      if (!msgId && result && Array.isArray(result.updates)) {
        for (const u of result.updates) {
          if (u && u.message && typeof u.message.id === "number" && u.message.id > 0) {
            msgId = u.message.id;
            break;
          }
          if (u && typeof u.id === "number" && u.id > 0) {
            msgId = u.id;
            break;
          }
        }
      }
      if (!msgId) {
        msgId = Date.now();
      }
      return { messageId: Number(msgId) };
    },

    async scanSavedMessagesHistory(params) {
      const client = await ensureClient(params.sessionString);
      const msgs = await client.getMessages("me", { limit: Number(params.limit || 100) });
      const results = [];
      for (const m of msgs || []) {
        const text = (m && typeof m.message === "string") ? m.message : "";
        if (!text.includes("BACKUP_ID:")) continue;
        let fileName = "";
        let fileSize = 0;
        const doc = m.document || (m.media && m.media.document);
        if (doc) {
          fileSize = Number(doc.size || 0);
          const attrs = doc.attributes || [];
          for (const a of attrs) {
            if (a && (a.fileName || a.file_name)) {
              fileName = a.fileName || a.file_name;
              break;
            }
          }
        }
        results.push({
          messageId: Number(m.id),
          caption: text,
          fileName,
          fileSize,
          dateSec: Number(m.date || 0)
        });
      }
      return results;
    },

    async downloadSavedMessagesDocument(params) {
      const client = await ensureClient(params.sessionString);
      const targetMsgId = Number(params.messageId);
      const offsetBytes = Math.max(0, Number(params.offsetBytes || 0));

      let msgs = await client.getMessages("me", { ids: [targetMsgId] });
      let targetMsg = msgs && msgs.length > 0 ? msgs[0] : null;
      if (!targetMsg || !targetMsg.media) {
        const hist = await client.getMessages("me", { limit: 100 });
        targetMsg = (hist || []).find((m) => m && Number(m.id) === targetMsgId) || null;
      }
      if (!targetMsg || !targetMsg.media) {
        throw new Error("Backup part message #" + targetMsgId + " not found in Saved Messages.");
      }

      let totalDownloaded = offsetBytes;
      if (typeof client.iterDownload === "function") {
        const dlOpts = { requestSize: 524288 };
        if (offsetBytes > 0 && typeof helpers.returnBigInt === "function") {
          dlOpts.offset = helpers.returnBigInt(offsetBytes);
        }
        const bridgeStep = 131072;
        let skipRemaining = (offsetBytes > 0 && !dlOpts.offset) ? offsetBytes : 0;
        for await (const chunk of client.iterDownload(targetMsg, dlOpts)) {
          if (!chunk) continue;
          let u8 = chunk instanceof Uint8Array ? chunk : new Uint8Array(chunk);
          if (skipRemaining > 0) {
            if (u8.length <= skipRemaining) {
              skipRemaining -= u8.length;
              continue;
            }
            u8 = u8.subarray(skipRemaining);
            skipRemaining = 0;
          }
          for (let pos = 0; pos < u8.length; pos += bridgeStep) {
            const sub = u8.subarray(pos, Math.min(pos + bridgeStep, u8.length));
            globalThis.TeleVaultNativeBridge.onDownloadChunk(params.downloadId, uint8ToBase64(sub));
          }
          totalDownloaded += u8.length;
        }
        return { downloadedBytes: totalDownloaded };
      }

      const downloaded = await client.downloadMedia(targetMsg, {});
      if (!downloaded) {
        throw new Error("Unable to download backup part #" + targetMsgId);
      }
      const rawBytes = downloaded instanceof Uint8Array
        ? downloaded
        : new Uint8Array(downloaded);

      const slice = offsetBytes > 0 && offsetBytes < rawBytes.length
        ? rawBytes.subarray(offsetBytes)
        : (offsetBytes >= rawBytes.length ? new Uint8Array(0) : rawBytes);

      const bridgeStep = 131072; // 128 KB chunks across JavascriptInterface
      for (let pos = 0; pos < slice.length; pos += bridgeStep) {
        const sub = slice.subarray(pos, Math.min(pos + bridgeStep, slice.length));
        globalThis.TeleVaultNativeBridge.onDownloadChunk(params.downloadId, uint8ToBase64(sub));
      }

      return { downloadedBytes: rawBytes.length };
    },

    async deleteSavedMessages(params) {
      const client = await ensureClient(params.sessionString);
      const ids = (params.messageIds || []).map(Number).filter((n) => n > 0);
      if (ids.length > 0) {
        await client.deleteMessages("me", ids, { revoke: true });
      }
      return { deleted: ids.length };
    }
  };

  window.__teleVaultDispatch = async function (reqId, method, b64Payload) {
    try {
      const jsonStr = decodeURIComponent(escape(atob(b64Payload)));
      const params = JSON.parse(jsonStr);
      const fn = handlers[method];
      if (!fn) throw new Error("Unknown MTProto bridge method: " + method);
      const res = await fn(params);
      globalThis.TeleVaultNativeBridge.onRpcSuccess(reqId, JSON.stringify(res || {}));
    } catch (err) {
      globalThis.TeleVaultNativeBridge.onRpcError(reqId, formatFriendlyError(err));
    }
  };

  try {
    if (globalThis.TeleVaultNativeBridge && typeof globalThis.TeleVaultNativeBridge.onBridgeReady === "function") {
      globalThis.TeleVaultNativeBridge.onBridgeReady();
    }
  } catch (_) {}
})();
