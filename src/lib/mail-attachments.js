// One-shot file attachments for the admin-only Webmail compose form
// (Staff Panel > Settings > Webmail, see api/admin/newsletter/attachments).
//
// These live OUTSIDE public/ on purpose: like Admin Shared Files
// (api/admin/files) they must never be reachable through the unauthenticated
// /uploads/* passthrough app.js/server.js expose for player-facing uploads.
// The only way in is the admin-gated upload route, and the send route streams
// them straight into nodemailer and deletes them again immediately afterwards
// — they are staging files for a single outgoing email, not stored mailboxes.
import fs from 'fs';
import path from 'path';
import crypto from 'crypto';

export const WEBMAIL_DIR = path.join(process.cwd(), 'private-uploads', 'webmail');
export const MAX_ATTACHMENT_BYTES = 10 * 1024 * 1024; // per file; mail providers cap around 20-25MB total
export const MAX_ATTACHMENTS_PER_MAIL = 5;

// Generated names are `<timestamp>-<12 hex>[.<alnum ext>]`. Keeping this
// strict makes path traversal impossible even if a stale/staged filename is
// ever posted back by a client (the API only ever hands out names it made).
const STORED_NAME_RE = /^[A-Za-z0-9_-]{1,60}(\.[A-Za-z0-9]{1,10})?$/;

export function isSafeStoredName(name) {
  return typeof name === 'string' && STORED_NAME_RE.test(name) && !name.includes('..');
}

export function attachmentPath(storedName) {
  if (!isSafeStoredName(storedName)) throw new Error('Invalid attachment filename');
  return path.join(WEBMAIL_DIR, storedName);
}

export function makeStoredName(originalName) {
  const ext = path.extname(originalName || '').replace(/^\./, '').replace(/[^A-Za-z0-9]/g, '').slice(0, 10);
  const id = `${Date.now()}-${crypto.randomBytes(6).toString('hex')}`;
  return { id, storedName: ext ? `${id}.${ext}` : id };
}

// Human-readable name for the email's Content-Disposition. Never used as a
// filesystem path — only the generated storedName ever touches the disk.
export function displayName(originalName) {
  const name = path.basename(String(originalName || '')).replace(/[\r\n]/g, ' ').trim();
  return name.slice(0, 150) || 'attachment';
}

// Browsers can be closed mid-compose, so staged files that were never sent
// would otherwise pile up (and hold personal data) forever. Called on each
// upload/send — a quiet best-effort sweep, never allowed to fail the request.
export async function cleanupStaleAttachments(maxAgeMs = 24 * 60 * 60 * 1000) {
  try {
    const names = await fs.promises.readdir(WEBMAIL_DIR);
    const now = Date.now();
    await Promise.all(names.map(async (name) => {
      if (!isSafeStoredName(name)) return;
      try {
        const stat = await fs.promises.stat(path.join(WEBMAIL_DIR, name));
        if (stat.isFile() && now - stat.mtimeMs > maxAgeMs) {
          await fs.promises.unlink(path.join(WEBMAIL_DIR, name));
        }
      } catch { /* file vanished between readdir and stat — fine */ }
    }));
  } catch { /* directory doesn't exist yet — fine */ }
}
