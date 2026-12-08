/**
 * SwitchClone Telegram Cloud Backup Relay Backend (Node 18+)
 * Developed by AAKIF (@princemdaakif)
 * Holds TELEGRAM_BOT_TOKEN securely on the server — NEVER inside the Android APK.
 *
 * Respects official Telegram Bot API limits:
 *   - Hosted api.telegram.org: 50 MB upload (sendDocument), 20 MB download (getFile)
 *   - Self-hosted Local Bot API server: up to 2000 MB when TELEGRAM_API_BASE is configured
 *
 * Run:
 *   TELEGRAM_BOT_TOKEN=<token> TELEGRAM_BOT_USERNAME=<bot_username> node server.js
 */
import http from 'node:http';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { Readable } from 'node:stream';

const PORT = Number(process.env.PORT || 8787);
const BOT_TOKEN = process.env.TELEGRAM_BOT_TOKEN || '';
const BOT_USERNAME = (process.env.TELEGRAM_BOT_USERNAME || '').replace(/^@/, '');
const TELEGRAM_API_BASE = (process.env.TELEGRAM_API_BASE || 'https://api.telegram.org').replace(/\/$/, '');
const IS_LOCAL_BOT_API = TELEGRAM_API_BASE !== 'https://api.telegram.org';
const STATE_FILE = process.env.STATE_FILE || path.join(process.cwd(), 'relay-state.json');

if (!BOT_TOKEN || !BOT_USERNAME) {
  console.error('Missing TELEGRAM_BOT_TOKEN or TELEGRAM_BOT_USERNAME environment variables.');
  process.exit(1);
}

const tgBase = `${TELEGRAM_API_BASE}/bot${BOT_TOKEN}`;
const tgFileBase = `${TELEGRAM_API_BASE}/file/bot${BOT_TOKEN}`;

const MAX_UPLOAD_BYTES = IS_LOCAL_BOT_API ? 2000 * 1024 * 1024 : 50 * 1024 * 1024;
const MAX_DOWNLOAD_BYTES = IS_LOCAL_BOT_API ? 2000 * 1024 * 1024 : 20 * 1024 * 1024;

let state = {
  offset: 0,
  pendingLinks: {}, // linkCode -> { createdAt, deviceName, linked, sessionToken, chatId, chatLabel }
  sessions: {},     // sessionToken -> { chatId, chatLabel, createdAt }
  backupsByChat: {} // chatId -> [backupSummary]
};

if (fs.existsSync(STATE_FILE)) {
  try {
    state = { ...state, ...JSON.parse(fs.readFileSync(STATE_FILE, 'utf8')) };
  } catch (err) {
    console.warn('Could not load saved relay state:', err.message);
  }
}

function saveState() {
  fs.writeFileSync(STATE_FILE, JSON.stringify(state, null, 2));
}

async function pollTelegramUpdates() {
  try {
    const res = await fetch(`${tgBase}/getUpdates?timeout=20&offset=${state.offset}`);
    const data = await res.json();
    if (data.ok && Array.isArray(data.result)) {
      for (const update of data.result) {
        state.offset = Math.max(state.offset, update.update_id + 1);
        const msg = update.message;
        if (!msg || !msg.text) continue;
        const text = msg.text.trim();
        if (text.startsWith('/start ')) {
          const code = text.slice(7).trim();
          const pending = state.pendingLinks[code];
          if (pending && Date.now() - pending.createdAt < 10 * 60 * 1000) {
            const sessionToken = crypto.randomBytes(32).toString('hex');
            const chatId = String(msg.chat.id);
            const chatLabel = msg.chat.username
              ? `@${msg.chat.username}`
              : [msg.chat.first_name, msg.chat.last_name].filter(Boolean).join(' ') || `Chat ${chatId.slice(-4)}`;

            pending.linked = true;
            pending.sessionToken = sessionToken;
            pending.chatId = chatId;
            pending.chatLabel = chatLabel;
            state.sessions[sessionToken] = { chatId, chatLabel, createdAt: Date.now() };
            saveState();

            await fetch(`${tgBase}/sendMessage`, {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({
                chat_id: chatId,
                text: `SwitchClone linked with ${pending.deviceName}. Encrypted split backups will be stored safely here.`
              })
            });
          }
        }
      }
      saveState();
    }
  } catch (err) {
    console.error('Telegram poll error:', err.message);
  } finally {
    setTimeout(pollTelegramUpdates, 1000);
  }
}

function readJsonBody(req, limitBytes = 4 * 1024 * 1024) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on('data', (c) => {
      total += c.length;
      if (total > limitBytes) {
        reject(new Error('Body too large'));
        req.destroy();
        return;
      }
      chunks.push(c);
    });
    req.on('end', () => {
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString('utf8') || '{}'));
      } catch (e) {
        reject(e);
      }
    });
    req.on('error', reject);
  });
}

function sendJson(res, status, obj) {
  res.writeHead(status, { 'Content-Type': 'application/json' });
  res.end(JSON.stringify(obj));
}

function requireSession(req) {
  const auth = req.headers.authorization || '';
  const token = auth.startsWith('Bearer ') ? auth.slice(7).trim() : '';
  return state.sessions[token] ? { token, ...state.sessions[token] } : null;
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, `http://${req.headers.host}`);

  try {
    if (req.method === 'GET' && url.pathname === '/api/telegram/capabilities') {
      return sendJson(res, 200, {
        ok: true,
        apiMode: IS_LOCAL_BOT_API ? 'local_bot_api' : 'hosted_bot_api',
        uploadLimitBytes: MAX_UPLOAD_BYTES,
        downloadLimitBytes: MAX_DOWNLOAD_BYTES,
        recommendedChunkBytes: IS_LOCAL_BOT_API ? 256 * 1024 * 1024 : 16 * 1024 * 1024
      });
    }

    if (req.method === 'POST' && url.pathname === '/api/telegram/link/start') {
      const body = await readJsonBody(req);
      const linkCode = crypto.randomBytes(8).toString('hex').toUpperCase();
      state.pendingLinks[linkCode] = {
        createdAt: Date.now(),
        deviceName: String(body.deviceName || 'Android Device').slice(0, 64),
        linked: false
      };
      saveState();
      return sendJson(res, 200, {
        linkCode,
        botUsername: BOT_USERNAME,
        deepLinkUrl: `https://t.me/${BOT_USERNAME}?start=${linkCode}`,
        expiresInSec: 600
      });
    }

    if (req.method === 'GET' && url.pathname === '/api/telegram/link/status') {
      const code = url.searchParams.get('code') || '';
      const entry = state.pendingLinks[code];
      if (!entry) return sendJson(res, 404, { linked: false });
      const masked = entry.chatId ? `***${String(entry.chatId).slice(-4)}` : '';
      return sendJson(res, 200, {
        linked: Boolean(entry.linked),
        sessionToken: entry.linked ? entry.sessionToken : '',
        chatLabel: entry.linked ? entry.chatLabel : '',
        chatIdMasked: masked,
        botUsername: BOT_USERNAME
      });
    }

    if (req.method === 'POST' && url.pathname === '/api/telegram/unlink') {
      const sess = requireSession(req);
      if (sess) {
        delete state.sessions[sess.token];
        saveState();
      }
      return sendJson(res, 200, { ok: true });
    }

    if (req.method === 'POST' && url.pathname === '/api/telegram/upload') {
      const sess = requireSession(req);
      if (!sess) return sendJson(res, 401, { ok: false, error: 'Unauthorized' });

      const contentLength = Number(req.headers['content-length'] || 0);
      if (contentLength > MAX_UPLOAD_BYTES + 1024 * 1024) {
        return sendJson(res, 413, { ok: false, error: `Chunk exceeds Telegram API limit (${MAX_UPLOAD_BYTES} bytes)` });
      }

      const webReq = new Request('http://local/upload', {
        method: 'POST',
        headers: { 'content-type': req.headers['content-type'] || '' },
        body: Readable.toWeb(req),
        duplex: 'half'
      });
      const incomingForm = await webReq.formData();
      const doc = incomingForm.get('document');
      const caption = String(incomingForm.get('caption') || '');
      if (!doc || typeof doc === 'string') {
        return sendJson(res, 400, { ok: false, error: 'Missing document field' });
      }
      if (doc.size > MAX_UPLOAD_BYTES) {
        return sendJson(res, 413, { ok: false, error: `Part exceeds Telegram upload limit (${MAX_UPLOAD_BYTES} bytes)` });
      }

      const tgForm = new FormData();
      tgForm.set('chat_id', sess.chatId);
      if (caption) tgForm.set('caption', caption.slice(0, 1024));
      tgForm.set('document', doc, doc.name || 'backup.part001');

      const tgRes = await fetch(`${tgBase}/sendDocument`, { method: 'POST', body: tgForm });
      const tgJson = await tgRes.json();
      if (!tgJson.ok || !tgJson.result?.document) {
        return sendJson(res, 502, { ok: false, error: tgJson.description || 'Telegram upload error' });
      }
      return sendJson(res, 200, {
        ok: true,
        fileId: tgJson.result.document.file_id,
        messageId: tgJson.result.message_id,
        fileSize: tgJson.result.document.file_size || doc.size || 0
      });
    }

    if (req.method === 'GET' && url.pathname === '/api/telegram/download') {
      const sess = requireSession(req);
      if (!sess) return sendJson(res, 401, { ok: false, error: 'Unauthorized' });
      const fileId = url.searchParams.get('fileId') || '';
      if (!fileId) return sendJson(res, 400, { ok: false, error: 'Missing fileId' });

      const metaRes = await fetch(`${tgBase}/getFile?file_id=${encodeURIComponent(fileId)}`);
      const metaJson = await metaRes.json();
      if (!metaJson.ok || !metaJson.result?.file_path) {
        return sendJson(res, 404, {
          ok: false,
          error: metaJson.description || 'File not found or exceeds Bot API getFile 20 MB download cap'
        });
      }
      const upstreamHeaders = {};
      if (req.headers.range) {
        upstreamHeaders.Range = req.headers.range;
      }
      const fileRes = await fetch(`${tgFileBase}/${metaJson.result.file_path}`, { headers: upstreamHeaders });
      if (!fileRes.ok && fileRes.status !== 206) {
        return sendJson(res, 502, { ok: false, error: 'Failed to stream file from Telegram' });
      }
      const outHeaders = { 'Content-Type': 'application/octet-stream' };
      const len = fileRes.headers.get('content-length');
      if (len) outHeaders['Content-Length'] = len;
      const rangeHeader = fileRes.headers.get('content-range');
      if (rangeHeader) outHeaders['Content-Range'] = rangeHeader;
      res.writeHead(fileRes.status, outHeaders);
      Readable.fromWeb(fileRes.body).pipe(res);
      return;
    }

    if (req.method === 'POST' && url.pathname === '/api/telegram/backups') {
      const sess = requireSession(req);
      if (!sess) return sendJson(res, 401, { ok: false, error: 'Unauthorized' });
      const summary = await readJsonBody(req, 8 * 1024 * 1024);
      const list = state.backupsByChat[sess.chatId] || [];
      state.backupsByChat[sess.chatId] = [summary, ...list.filter((b) => b.backupId !== summary.backupId)];
      saveState();
      return sendJson(res, 200, { ok: true });
    }

    if (req.method === 'GET' && url.pathname === '/api/telegram/backups') {
      const sess = requireSession(req);
      if (!sess) return sendJson(res, 401, { ok: false, error: 'Unauthorized' });
      return sendJson(res, 200, { ok: true, backups: state.backupsByChat[sess.chatId] || [] });
    }

    if (req.method === 'POST' && url.pathname === '/api/telegram/backups/delete') {
      const sess = requireSession(req);
      if (!sess) return sendJson(res, 401, { ok: false, error: 'Unauthorized' });
      const body = await readJsonBody(req);
      const ids = Array.isArray(body.messageIds) ? body.messageIds : [];
      for (const messageId of ids) {
        if (!messageId) continue;
        await fetch(`${tgBase}/deleteMessage`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ chat_id: sess.chatId, message_id: messageId })
        }).catch(() => {});
      }
      const list = state.backupsByChat[sess.chatId] || [];
      state.backupsByChat[sess.chatId] = list.filter((b) => b.backupId !== body.backupId);
      saveState();
      return sendJson(res, 200, { ok: true });
    }

    sendJson(res, 404, { ok: false, error: 'Route not found' });
  } catch (err) {
    sendJson(res, 500, { ok: false, error: err.message || 'Internal error' });
  }
});

server.listen(PORT, () => {
  console.log(`SwitchClone Telegram Cloud Relay listening on port ${PORT} (${IS_LOCAL_BOT_API ? 'Local Bot API' : 'Hosted Bot API'})`);
  pollTelegramUpdates();
});
