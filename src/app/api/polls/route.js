import { NextResponse } from 'next/server';
import { createHash } from 'node:crypto';
import { db } from '@/lib/db';
import { getSessionUser } from '@/lib/session';
import { requirePermission } from '@/lib/permissions';

import { logAudit } from '@/lib/audit';

// A ballot is keyed by the *logged-in account* when there is a valid session,
// otherwise by the request's IP. That way members can vote from any network
// (and household members behind one router each get their own vote), while
// guests still get exactly one vote per address. IPs are hashed rather than
// stored plainly — only the deduplication result matters.
function ipVoterKey(request) {
  const fwd = request.headers.get('x-forwarded-for');
  const ip = ((fwd ? fwd.split(',')[0] : request.headers.get('x-real-ip')) || 'unknown').trim();
  const salt = process.env.POLL_IP_SALT || 'iekcorbar-polls';
  return `ip:${createHash('sha256').update(`${salt}|${ip}`).digest('hex')}`;
}

async function voterIdentity(request) {
  // The session is the source of truth — never trust an `email` field sent by
  // the client, which is how the old voting flow could be spoofed.
  const user = await getSessionUser(request);
  if (user?.email) return { key: `account:${user.email.toLowerCase().trim()}`, user };
  return { key: ipVoterKey(request), user: null };
}

// Public shape: no raw voter keys (they're account names / IP hashes), just
// the flag the voter's own UI needs. Staff's manager only reads question and
// options, so this shape works for both callers.
async function pollsForViewer(voterKey) {
  const polls = await db.getPolls();
  return polls.map(({ voters, ...poll }) => ({
    ...poll,
    hasVoted: Array.isArray(voters) && voters.includes(voterKey)
  }));
}

export async function GET(request) {
  try {
    const { key } = await voterIdentity(request);
    return NextResponse.json({ polls: await pollsForViewer(key) });
  } catch (err) {
    console.error(err);
    return NextResponse.json({ error: "Failed to retrieve polls" }, { status: 500 });
  }
}

export async function POST(request) {
  try {
    const body = await request.json();
    const { action, pollId, optionIndex, optionIndices, id, question, options, allowMultiple, maxSelections } = body;

    // Voting is open to everyone: logged in = one vote per account,
    // not logged in = one vote per IP address.
    if (action === 'vote') {
      if (!pollId) return NextResponse.json({ error: "Missing poll" }, { status: 400 });
      const poll = (await db.getPolls()).find(p => String(p.id) === String(pollId));
      if (!poll) return NextResponse.json({ error: "This poll no longer exists." }, { status: 400 });

      const selected = [...new Set((Array.isArray(optionIndices) ? optionIndices : [optionIndex])
        .map(i => Number(i)).filter(i => Number.isInteger(i)))];
      if (!selected.length || selected.some(i => i < 0 || i >= poll.options.length)) {
        return NextResponse.json({ error: "Choose a valid option." }, { status: 400 });
      }
      if (!poll.allowMultiple && selected.length !== 1) {
        return NextResponse.json({ error: "This poll allows only one choice." }, { status: 400 });
      }
      if (poll.allowMultiple && poll.maxSelections > 0 && selected.length > poll.maxSelections) {
        return NextResponse.json({ error: `Choose at most ${poll.maxSelections} options.` }, { status: 400 });
      }

      const { key } = await voterIdentity(request);
      const result = await db.voteInPoll(pollId, selected, [key]);
      if (result.invalid) {
        return NextResponse.json({ error: "Invalid choice for this poll." }, { status: 400 });
      }
      if (!result.success) {
        return NextResponse.json({ error: "Could not record your vote (database unreachable, or the poll no longer exists). Please try again shortly." }, { status: 500 });
      }
      if (result.alreadyVoted) {
        return NextResponse.json({ error: "You've already voted in this poll.", polls: await pollsForViewer(key) }, { status: 409 });
      }
      return NextResponse.json({ success: true, polls: await pollsForViewer(key) });
    }

    // Handle Staff CRUD
    const auth = await requirePermission(request, 'polls');
    if (auth.error) return auth.error;

    if (!question || !options || !Array.isArray(options)) {
      return NextResponse.json({ error: "Missing required fields or invalid options format" }, { status: 400 });
    }

    const multi = !!allowMultiple;
    let maxChoices = Number(maxSelections);
    if (!Number.isFinite(maxChoices) || maxChoices < 1) maxChoices = 0;
    if (multi && maxChoices) maxChoices = Math.min(Math.floor(maxChoices), options.length);

    const poll = {
      id: id || undefined,
      question,
      options,
      allowMultiple: multi,
      maxSelections: multi ? maxChoices : 0
    };

    await db.savePoll(poll);
    await logAudit(auth.user, { area: 'polls', action: id ? 'update' : 'create', target: question });
    return NextResponse.json({ success: true, polls: await pollsForViewer('') });
  } catch (err) {
    console.error(err);
    return NextResponse.json({ error: "Failed to process request" }, { status: 500 });
  }
}

export async function DELETE(request) {
  try {
    const auth = await requirePermission(request, 'polls');
    if (auth.error) return auth.error;

    const { searchParams } = new URL(request.url);
    const id = searchParams.get('id');

    if (!id) {
      return NextResponse.json({ error: "Missing poll ID" }, { status: 400 });
    }

    await db.deletePoll(id);
    await logAudit(auth.user, { area: 'polls', action: 'delete', target: `poll ${id}` });
    return NextResponse.json({ success: true, polls: await db.getPolls() });
  } catch (err) {
    console.error(err);
    return NextResponse.json({ error: "Failed to delete poll" }, { status: 500 });
  }
}
