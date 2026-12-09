import { NextResponse } from 'next/server';
import fs from 'fs';
import { db } from '@/lib/db';
import { requireRole } from '@/lib/session';
import { sendMail } from '@/lib/mail';
import { newsletterEmail, memberMailEmail } from '@/lib/email-templates';
import { generateUnsubscribeToken } from '@/lib/unsubscribe-token';
import {
  attachmentPath,
  displayName,
  cleanupStaleAttachments,
  MAX_ATTACHMENTS_PER_MAIL
} from '@/lib/mail-attachments';

import { logAudit } from '@/lib/audit';
// Deliberately admin-only via requireRole (not requirePermission on some
// new 'newsletter' tab) — user's own explicit choice: this mails individual
// players or everyone at once and is effectively unrecallable once sent, the
// same bar as api/admin/rcon's free-text console or api/admin/roles.
const ADMIN_ONLY = ['admin'];

// How many individual sends run concurrently — a broadcast still needs one
// personalized unsubscribe link per recipient (direct mail doesn't), so this
// can't be a single bcc'd blast; a small cap keeps a large player base from
// opening hundreds of SMTP connections at once.
const SEND_CONCURRENCY = 5;

async function sendInBatches(items, worker, concurrency) {
  const results = [];
  let i = 0;
  async function next() {
    while (i < items.length) {
      const idx = i++;
      results[idx] = await worker(items[idx]).catch(err => ({ error: err }));
    }
  }
  await Promise.all(Array.from({ length: Math.min(concurrency, items.length) }, next));
  return results;
}

// GET: send history (admin-only) — lets staff see what's already gone out
// before composing another one, now including who it went to and what files
// were attached.
export async function GET(request) {
  const auth = await requireRole(request, ADMIN_ONLY);
  if (auth.error) return auth.error;

  try {
    const history = await db.getNewsletterHistory();
    return NextResponse.json({ history });
  } catch (err) {
    console.error("Newsletter history error:", err);
    return NextResponse.json({ error: "Failed to load newsletter history" }, { status: 500 });
  }
}

// POST: compose + send. `to` is either the literal 'all' (broadcast to every
// non-opted-out player, with unsubscribe links) or one member's email address
// (personal mail, no unsubscribe link, opt-out deliberately ignored).
export async function POST(request) {
  const auth = await requireRole(request, ADMIN_ONLY);
  if (auth.error) return auth.error;

  try {
    const { subject, body, to, attachments } = await request.json();
    // `body` is HTML from the WYSIWYG editor — an empty editor still
    // produces something like "<p></p>", which is a non-empty *string*, so
    // a plain .trim() check would let a genuinely empty message through.
    const bodyHasContent = body && body.replace(/<[^>]+>/g, '').trim().length > 0;
    if (!subject?.trim() || !bodyHasContent) {
      return NextResponse.json({ error: "Subject and body are required" }, { status: 400 });
    }

    const mode = !to || to === 'all' ? 'all' : 'member';
    const users = await db.getUsers();
    let recipients;
    if (mode === 'all') {
      recipients = users.filter(u => u.email && !u.newsletterOptOut);
      if (recipients.length === 0) {
        return NextResponse.json({ error: "No subscribed recipients to send to" }, { status: 400 });
      }
    } else {
      // Match on the registered address, not a free-text arbitrary "to":
      // this form is for mailing a member of the site, and the picker only
      // ever offers addresses from db.getUsers().
      const email = String(to).trim().toLowerCase();
      const member = users.find(u => String(u.email || '').toLowerCase() === email);
      if (!member?.email) {
        return NextResponse.json({ error: "That member or email address was not found" }, { status: 400 });
      }
      recipients = [member];
    }

    // Resolve staged uploads to real files before sending anything. They were
    // written by /api/admin/newsletter/attachments into a private directory;
    // only generated filenames are accepted, and they're deleted after the
    // send (successful or not) — they're one-shot, not a mailbox.
    const staged = Array.isArray(attachments) ? attachments.slice(0, MAX_ATTACHMENTS_PER_MAIL + 1) : [];
    if (staged.length > MAX_ATTACHMENTS_PER_MAIL) {
      return NextResponse.json({ error: `At most ${MAX_ATTACHMENTS_PER_MAIL} attachments per email` }, { status: 400 });
    }
    const mailAttachments = [];
    for (const file of staged) {
      let filePath;
      try {
        filePath = attachmentPath(file?.filename);
        await fs.promises.access(filePath);
      } catch {
        return NextResponse.json({ error: "An attachment is no longer available — please upload it again" }, { status: 400 });
      }
      mailAttachments.push({ filename: displayName(file.originalName || file.filename), path: filePath });
    }

    const siteUrl = process.env.SITE_URL || 'https://iekcorbar.com';
    // Sends from the dedicated newsletter mailbox (a real separate Plesk
    // account, not an alias — see .env.local) rather than the shared
    // bug-report one every other sendMail() caller defaults to. Falls back
    // to that default (BYPASS in local dev, or the bugs@ mailbox) if this
    // account isn't configured, so this route doesn't hard-fail just
    // because NEWSLETTER_SMTP_USER happens to be unset somewhere.
    const newsletterAccount = process.env.NEWSLETTER_SMTP_USER ? {
      user: process.env.NEWSLETTER_SMTP_USER,
      password: process.env.NEWSLETTER_SMTP_PASSWORD,
      from: `"Iekcorbar" <${process.env.NEWSLETTER_SMTP_USER}>`
    } : undefined;

    let sentCount = 0;
    let bypassCount = 0;
    const errors = [];

    await sendInBatches(recipients, async (recipient) => {
      let content;
      if (mode === 'all') {
        const token = generateUnsubscribeToken(recipient.email);
        const unsubscribeUrl = `${siteUrl}/newsletter/unsubscribe?email=${encodeURIComponent(recipient.email)}&token=${token}`;
        content = newsletterEmail({ subject: subject.trim(), bodyHtml: body.trim(), unsubscribeUrl });
      } else {
        content = memberMailEmail({ subject: subject.trim(), bodyHtml: body.trim() });
      }
      try {
        const result = await sendMail({
          to: recipient.email,
          subject: content.subject,
          html: content.html,
          text: content.text,
          account: newsletterAccount,
          attachments: mailAttachments
        });
        if (result === 'BYPASS') bypassCount++; else sentCount++;
      } catch (err) {
        errors.push({ email: recipient.email, error: err.message });
      }
    }, SEND_CONCURRENCY);

    // Uploaded files belong to this one send only — never keep them on disk
    // after it, including when SMTP wasn't configured (BYPASS) or failed.
    for (const file of staged) {
      try { await fs.promises.unlink(attachmentPath(file.filename)); } catch { /* already gone */ }
    }
    await cleanupStaleAttachments();

    await db.saveNewsletterRecord({
      subject: subject.trim(),
      body: body.trim(),
      sentBy: auth.user.mcUsername || auth.user.email,
      recipientCount: sentCount + bypassCount,
      recipientType: mode,
      recipientEmail: mode === 'member' ? recipients[0].email : null,
      attachmentNames: mailAttachments.map(a => a.filename).join(', ') || ''
    });
    await logAudit(auth.user, {
      area: 'newsletter',
      action: 'send',
      target: subject.trim(),
      detail: `${mode === 'all' ? 'broadcast' : `to ${recipients[0].email}`}; ${sentCount + bypassCount} recipients; ${mailAttachments.length} attachment(s)`
    });

    return NextResponse.json({
      success: true,
      sentCount,
      bypassCount,
      totalRecipients: recipients.length,
      failedCount: errors.length,
      mode,
      history: await db.getNewsletterHistory()
    });
  } catch (err) {
    console.error("Newsletter send error:", err);
    return NextResponse.json({ error: "Failed to send newsletter" }, { status: 500 });
  }
}
