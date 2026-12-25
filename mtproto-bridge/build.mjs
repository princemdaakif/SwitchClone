import * as esbuild from "esbuild";
import path from "node:path";
import fs from "node:fs";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const outFile = path.resolve(__dirname, "../app/src/main/assets/televault_teleproto.bundle.js");
fs.mkdirSync(path.dirname(outFile), { recursive: true });

// Minimal browser-safe stubs for optional Node.js built-ins referenced by GramJS/teleproto
const nodeStubPlugin = {
  name: "node-builtins-browser-stub",
  setup(build) {
    const emptyModules = new Set([
      "fs", "node:fs", "fs/promises", "node:fs/promises",
      "net", "node:net", "tls", "node:tls", "dns", "node:dns",
      "child_process", "node:child_process", "http", "node:http",
      "https", "node:https", "dgram", "node:dgram", "readline", "node:readline",
      "node-localstorage", "socks"
    ]);
    build.onResolve({ filter: /.*/ }, (args) => {
      if (emptyModules.has(args.path)) {
        return { path: args.path, namespace: "browser-empty" };
      }
      if (args.path === "mime" || args.path === "mime/lite") {
        return { path: "mime", namespace: "browser-mime" };
      }
      if (args.path === "path" || args.path === "node:path") {
        return { path: "path", namespace: "browser-path" };
      }
      if (args.path === "os" || args.path === "node:os") {
        return { path: "os", namespace: "browser-os" };
      }
      if (args.path === "crypto" || args.path === "node:crypto") {
        return { path: "crypto", namespace: "browser-crypto" };
      }
      if (args.path === "util" || args.path === "node:util") {
        return { path: "util", namespace: "browser-util" };
      }
      if (args.path === "events" || args.path === "node:events") {
        return { path: "events", namespace: "browser-events" };
      }
      if (args.path === "stream" || args.path === "node:stream") {
        return { path: "stream", namespace: "browser-empty" };
      }
      return null;
    });
    build.onLoad({ filter: /.*/, namespace: "browser-mime" }, () => ({
      contents: `
        const EXT_TO_MIME = {
          jpg: "image/jpeg", jpeg: "image/jpeg", png: "image/png", gif: "image/gif",
          webp: "image/webp", heic: "image/heic", heif: "image/heif", bmp: "image/bmp",
          svg: "image/svg+xml", avif: "image/avif", ico: "image/x-icon",
          mp4: "video/mp4", mov: "video/quicktime", mkv: "video/x-matroska",
          webm: "video/webm", avi: "video/x-msvideo", "3gp": "video/3gpp",
          mp3: "audio/mpeg", wav: "audio/wav", ogg: "audio/ogg", opus: "audio/opus",
          flac: "audio/flac", m4a: "audio/mp4", aac: "audio/aac",
          pdf: "application/pdf", txt: "text/plain", md: "text/markdown",
          csv: "text/csv", json: "application/json", xml: "application/xml",
          html: "text/html", htm: "text/html", zip: "application/zip",
          gz: "application/gzip", tar: "application/x-tar", "7z": "application/x-7z-compressed",
          rar: "application/vnd.rar", apk: "application/vnd.android.package-archive",
          doc: "application/msword",
          docx: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
          xls: "application/vnd.ms-excel",
          xlsx: "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
          ppt: "application/vnd.ms-powerpoint",
          pptx: "application/vnd.openxmlformats-officedocument.presentationml.presentation",
          bin: "application/octet-stream", part: "application/octet-stream",
          tvidx: "application/octet-stream", scbak: "application/octet-stream"
        };
        const MIME_TO_EXT = Object.entries(EXT_TO_MIME).reduce((acc, [ext, mime]) => {
          if (!acc[mime]) acc[mime] = ext;
          return acc;
        }, {});
        export function getType(filePath) {
          const s = String(filePath || "").trim().toLowerCase();
          if (!s) return "application/octet-stream";
          const clean = s.split("?")[0].split("#")[0];
          const base = clean.split("/").pop() || clean;
          const dot = base.lastIndexOf(".");
          const ext = dot >= 0 ? base.slice(dot + 1) : base;
          return EXT_TO_MIME[ext] || "application/octet-stream";
        }
        export function getExtension(mimeType) {
          const key = String(mimeType || "").split(";")[0].trim().toLowerCase();
          return MIME_TO_EXT[key] || null;
        }
        export default { getType, getExtension };
      `,
      loader: "js"
    }));
    build.onLoad({ filter: /.*/, namespace: "browser-empty" }, () => ({
      contents: "export default {}; export const LocalStorage = class {}; export const SocksClient = class {};",
      loader: "js"
    }));
    build.onLoad({ filter: /.*/, namespace: "browser-path" }, () => ({
      contents: `
        export const sep = "/";
        export function join(...a) { return a.filter(Boolean).join("/").replace(/\\/+/g, "/"); }
        export function resolve(...a) { return join(...a); }
        export function basename(p) { return String(p || "").split("/").pop() || ""; }
        export function dirname(p) { const i = String(p || "").lastIndexOf("/"); return i > 0 ? p.slice(0, i) : "/"; }
        export function extname(p) { const b = basename(p); const i = b.lastIndexOf("."); return i > 0 ? b.slice(i) : ""; }
        export default { sep, join, resolve, basename, dirname, extname };
      `,
      loader: "js"
    }));
    build.onLoad({ filter: /.*/, namespace: "browser-os" }, () => ({
      contents: `
        export function type() { return "Android"; }
        export function release() { return "14"; }
        export function platform() { return "android"; }
        export function homedir() { return "/"; }
        export default { type, release, platform, homedir };
      `,
      loader: "js"
    }));
    build.onLoad({ filter: /.*/, namespace: "browser-util" }, () => ({
      contents: `
        export function inspect(v) { try { return typeof v === "string" ? v : JSON.stringify(v); } catch (_) { return String(v); } }
        export function inherits(c, s) { if (s) Object.setPrototypeOf(c.prototype, s.prototype); }
        export function debuglog() { return () => {}; }
        export const TextEncoder = globalThis.TextEncoder;
        export const TextDecoder = globalThis.TextDecoder;
        export default { inspect, inherits, debuglog, TextEncoder, TextDecoder };
      `,
      loader: "js"
    }));
    build.onLoad({ filter: /.*/, namespace: "browser-events" }, () => ({
      contents: `
        export class EventEmitter {
          constructor() { this._l = new Map(); }
          on(e, fn) { const a = this._l.get(e) || []; a.push(fn); this._l.set(e, a); return this; }
          off(e, fn) { const a = this._l.get(e) || []; this._l.set(e, a.filter(f => f !== fn)); return this; }
          once(e, fn) { const w = (...args) => { this.off(e, w); fn(...args); }; return this.on(e, w); }
          emit(e, ...args) { (this._l.get(e) || []).forEach(fn => fn(...args)); return true; }
          removeAllListeners(e) { if (e) this._l.delete(e); else this._l.clear(); return this; }
        }
        export default { EventEmitter };
      `,
      loader: "js"
    }));
    build.onLoad({ filter: /.*/, namespace: "browser-crypto" }, () => ({
      contents: `
        export function randomBytes(n) {
          const b = new Uint8Array(n);
          globalThis.crypto.getRandomValues(b);
          return b;
        }
        export default { randomBytes };
      `,
      loader: "js"
    }));
  }
};

await esbuild.build({
  entryPoints: [path.resolve(__dirname, "src/bridge.js")],
  bundle: true,
  minify: true,
  format: "iife",
  platform: "browser",
  target: ["es2020"],
  outfile: outFile,
  plugins: [nodeStubPlugin],
  define: {
    "process.env.NODE_ENV": '"production"',
    "global": "globalThis"
  },
  logLevel: "info"
});

const sizeKb = (fs.statSync(outFile).size / 1024).toFixed(1);
console.log(`Built ${outFile} (${sizeKb} KB)`);
