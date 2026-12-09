import { NextResponse } from 'next/server';
import fs from 'fs';
import { requireRole } from '@/lib/session';
import {
  WEBMAIL_DIR,
  MAX_ATTACHMENT_BYTES,
  attachmentPath,
  cleanupStaleAttachments,
  displayName,
  isSafeStoredName,
  makeStoredName
} from '@/lib/mail-attachments';

const ADMIN_ONLY = ['admin'];

// Staging area for Webmail attachments (see src/lib/mail-attachments.js).
// Admin-only, outside public/, and the files are deleted by the send route —
// these are not persisted mail, just bytes waiting to go out in one email.
export async function POST(request) {
  const auth = await requireRole(request, ADMIN_ONLY);
  if (auth.error) return auth.error;

  try {
    const contentType = request.headers.get('content-type') || '';
    if (!contentType.includes('multipart/form-data')) {
      return NextResponse.json({ error: "Expected a multipart/form-data upload" }, { status: 400 });
    }

    const formData = await request.formData();
    const file = formData.get('file');
    if (!file || typeof file === 'string') {
      return NextResponse.json({ error: "No file attached" }, { status: 400 });
    }
    if (file.size > MAX_ATTACHMENT_BYTES) {
      return NextResponse.json({ error: `Each file must be smaller than ${MAX_ATTACHMENT_BYTES / (1024 * 1024)}MB` }, { status: 400 });
    }

    await fs.promises.mkdir(WEBMAIL_DIR, { recursive: true });
    const { id, storedName } = makeStoredName(file.name);
    // Generated name only, never the original one — path traversal and name
    // collisions are impossible; the readable name lives in the response and
    // is only used as the email's attachment filename.
    await fs.promises.writeFile(attachmentPath(storedName), Buffer.from(await file.arrayBuffer()));
    await cleanupStaleAttachments();

    return NextResponse.json({
      success: true,
      id,
      filename: storedName,
      originalName: displayName(file.name),
      sizeBytes: file.size
    });
  } catch (err) {
    console.error("Webmail attachment upload error:", err);
    return NextResponse.json({ error: "Failed to upload attachment" }, { status: 500 });
  }
}

// Removing an attachment from the compose form before sending. The filename
// is the generated one returned by POST; the strict validator in
// attachmentPath() rejects anything else before it touches the filesystem.
export async function DELETE(request) {
  const auth = await requireRole(request, ADMIN_ONLY);
  if (auth.error) return auth.error;

  try {
    const { searchParams } = new URL(request.url);
    const filename = searchParams.get('filename');
    if (!isSafeStoredName(filename)) {
      return NextResponse.json({ error: "Invalid attachment filename" }, { status: 400 });
    }
    await fs.promises.unlink(attachmentPath(filename)).catch(() => {});
    return NextResponse.json({ success: true });
  } catch (err) {
    console.error("Webmail attachment delete error:", err);
    return NextResponse.json({ error: "Failed to remove attachment" }, { status: 500 });
  }
}
