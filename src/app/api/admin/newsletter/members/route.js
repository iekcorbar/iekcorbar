import { NextResponse } from 'next/server';
import { db } from '@/lib/db';
import { requireRole } from '@/lib/session';

const ADMIN_ONLY = ['admin'];

// Recipient picker for the Webmail compose form. Admin-only on purpose: the
// public /api/members deliberately strips email addresses, and this route is
// the only place the UI gets them from. No password hashes or TOTP secrets
// leave the server here — just enough to recognise a member in the picker.
export async function GET(request) {
  const auth = await requireRole(request, ADMIN_ONLY);
  if (auth.error) return auth.error;

  try {
    const users = await db.getUsers();
    const members = (Array.isArray(users) ? users : [])
      .filter(u => u.email)
      .map(u => ({
        email: u.email,
        mcUsername: u.mcUsername || null,
        role: u.role || 'player',
        optedOut: !!u.newsletterOptOut
      }))
      .sort((a, b) => String(a.mcUsername || a.email).localeCompare(String(b.mcUsername || b.email), undefined, { sensitivity: 'base' }));
    return NextResponse.json({ members });
  } catch (err) {
    console.error("Webmail member list error:", err);
    return NextResponse.json({ error: "Failed to load members" }, { status: 500 });
  }
}
