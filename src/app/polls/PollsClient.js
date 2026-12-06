'use client';

import React, { useState, useEffect } from 'react';
import { useUser } from '../providers';
import {
  BarChart3,
  Check,
  Share2,
  AlertCircle,
  Info,
  X
} from 'lucide-react';

export default function PollsClient() {
  const { user } = useUser();
  const [polls, setPolls] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [voteError, setVoteError] = useState('');
  // One selection per poll, as option indices. A poll can allow more than one.
  const [selections, setSelections] = useState({});
  const [submittingId, setSubmittingId] = useState(null);
  const [copiedId, setCopiedId] = useState(null);
  const [highlightedId, setHighlightedId] = useState(null);

  useEffect(() => {
    fetchPolls();
  }, []);

  async function fetchPolls() {
    try {
      const res = await fetch('/api/polls', { cache: 'no-store' });
      const data = await res.json();
      const list = Array.isArray(data.polls) ? data.polls : [];
      setPolls(list);

      // Deep links from a push notification or a copied share link.
      const targetId = new URLSearchParams(window.location.search).get('poll');
      if (targetId && list.some(p => String(p.id) === targetId)) setHighlightedId(targetId);
    } catch (err) {
      console.error(err);
      setLoadError('Could not load the polls. Please refresh in a moment.');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (!highlightedId) return;
    const el = document.getElementById(`poll-${highlightedId}`);
    if (el) el.scrollIntoView({ behavior: 'smooth', block: 'center' });
    const timer = setTimeout(() => setHighlightedId(null), 3000);
    return () => clearTimeout(timer);
  }, [highlightedId, polls]);

  const copyShareLink = async (poll, e) => {
    e?.stopPropagation();
    const url = `${window.location.origin}/polls?poll=${encodeURIComponent(poll.id)}`;
    try {
      await navigator.clipboard.writeText(url);
    } catch {
      const ta = document.createElement('textarea');
      ta.value = url;
      ta.style.position = 'fixed';
      ta.style.opacity = '0';
      document.body.appendChild(ta);
      ta.select();
      try { document.execCommand('copy'); } catch { /* nothing more we can do */ }
      document.body.removeChild(ta);
    }
    setCopiedId(poll.id);
    setTimeout(() => setCopiedId(prev => (prev === poll.id ? null : prev)), 1500);
  };

  const toggleOption = (poll, index) => {
    const chosen = selections[poll.id] || [];
    let next;
    if (poll.allowMultiple) {
      next = chosen.includes(index)
        ? chosen.filter(i => i !== index)
        : [...chosen, index];
      if (poll.maxSelections > 0 && next.length > poll.maxSelections) {
        setVoteError(`Choose at most ${poll.maxSelections} options in this poll.`);
        return;
      }
    } else {
      next = chosen.includes(index) ? [] : [index];
    }
    setVoteError('');
    setSelections(prev => ({ ...prev, [poll.id]: next }));
  };

  const handleVote = async (poll) => {
    const chosen = selections[poll.id] || [];
    if (!chosen.length) {
      setVoteError('Select at least one option before casting your ballot.');
      return;
    }
    setVoteError('');
    setSubmittingId(poll.id);
    try {
      const res = await fetch('/api/polls', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        // No email is sent: the server uses the session when logged in, and
        // a hashed IP address otherwise. Clients cannot choose their own key.
        body: JSON.stringify({ action: 'vote', pollId: poll.id, optionIndices: chosen })
      });
      const data = await res.json();
      if (data.polls) setPolls(data.polls);
      if (res.ok && data.success) {
        setSelections(prev => ({ ...prev, [poll.id]: [] }));
      } else if (res.status === 409) {
        setVoteError("You've already voted in this poll.");
      } else {
        setVoteError(data.error || 'Failed to submit vote.');
      }
    } catch (err) {
      setVoteError('Network error. Please try again.');
    } finally {
      setSubmittingId(null);
    }
  };

  const pollsList = Array.isArray(polls) ? polls : [];

  return (
    <div className="space-y-8">
      {/* HEADER */}
      <div className="border-b border-sp-bronze pb-4 flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
        <div>
          <h1 className="font-serif text-3xl font-bold text-sp-gold tracking-wide flex items-center gap-2 uppercase">
            <BarChart3 className="w-8 h-8 text-sp-copper" /> Community Polls
          </h1>
          <p className="text-xs text-text-warm/60 mt-1">
            Help steer the server. Everyone can vote — no account required.
          </p>
        </div>
        <div className="shrink-0 px-3 py-1.5 rounded-lg border border-sp-bronze/40 bg-neutral-900/40 text-[10px] text-text-warm/70 flex items-start gap-2 max-w-md">
          <Info className="w-3.5 h-3.5 text-sp-copper shrink-0 mt-0.5" />
          <span>
            Logged in? Your ballot is tied to your account. Otherwise one vote is allowed per IP address.
          </span>
        </div>
      </div>

      {loadError && (
        <div className="bg-crimson/10 border border-crimson/40 text-rose-300 text-xs px-4 py-3 rounded-lg flex items-start justify-between gap-3">
          <span className="flex items-start gap-2"><AlertCircle className="w-4 h-4 shrink-0" /> {loadError}</span>
          <button onClick={() => { setLoadError(''); fetchPolls(); }} className="text-rose-300/60 hover:text-white cursor-pointer shrink-0" title="Retry">
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      )}

      {voteError && (
        <div className="bg-crimson/10 border border-crimson/40 text-rose-300 text-xs px-4 py-3 rounded-lg flex items-start justify-between gap-3">
          <span className="flex items-start gap-2"><AlertCircle className="w-4 h-4 shrink-0" /> {voteError}</span>
          <button onClick={() => setVoteError('')} className="text-rose-300/60 hover:text-white cursor-pointer shrink-0">
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      )}

      {loading ? (
        <div className="text-center py-12 text-text-warm/40 text-sm">Reading the ballot box...</div>
      ) : pollsList.length === 0 ? (
        <div className="text-center py-12 text-text-warm/40 text-sm bg-neutral-900/10 border border-sp-bronze/20 rounded-xl">
          No active polls right now. Check back later!
        </div>
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {pollsList.map((poll) => {
            const options = Array.isArray(poll.options) ? poll.options : [];
            const totalVotes = options.reduce((sum, opt) => sum + (opt.votes || 0), 0);
            const chosen = selections[poll.id] || [];

            return (
              <div
                key={poll.id}
                id={`poll-${poll.id}`}
                className={`bg-sp-dark border-2 p-5 rounded-xl space-y-4 steampunk-border shadow-xl transition-all ${
                  highlightedId === String(poll.id) ? 'border-sp-gold ring-2 ring-sp-gold/50' : 'border-sp-bronze/70'
                }`}
              >
                {/* QUESTION + SHARE */}
                <div className="flex items-start justify-between gap-3 border-b border-sp-bronze/25 pb-3">
                  <h2 className="font-serif text-base font-bold text-white leading-relaxed text-left">
                    {poll.question}
                  </h2>
                  <button
                    onClick={(e) => copyShareLink(poll, e)}
                    title="Copy share link"
                    className={`p-1 rounded-sm transition-colors cursor-pointer shrink-0 ${
                      copiedId === poll.id ? 'text-emerald-400' : 'text-text-warm/30 hover:text-sp-gold'
                    }`}
                  >
                    {copiedId === poll.id ? <Check className="w-3.5 h-3.5" /> : <Share2 className="w-3.5 h-3.5" />}
                  </button>
                </div>

                <div className="text-[10px] uppercase font-bold tracking-wider text-sp-gold/80">
                  {poll.allowMultiple
                    ? poll.maxSelections
                      ? `Choose up to ${poll.maxSelections} options`
                      : 'Choose any number of options'
                    : 'Choose one option'}
                </div>

                {poll.hasVoted ? (
                  /* RESULTS — shown after casting a ballot */
                  <div className="space-y-3">
                    {options.map((option, optIdx) => {
                      const votes = option.votes || 0;
                      const pct = totalVotes > 0 ? Math.round((votes / totalVotes) * 100) : 0;
                      return (
                        <div key={optIdx} className="space-y-1">
                          <div className="flex justify-between gap-3 text-[11px] text-text-warm/80">
                            <span className="font-semibold text-left">{option.text}</span>
                            <span className="shrink-0">{votes} votes ({pct}%)</span>
                          </div>
                          <div className="w-full bg-neutral-900 h-2 rounded-full overflow-hidden border border-sp-bronze/20">
                            <div className="bg-sp-gold h-full rounded-full transition-all duration-500" style={{ width: `${pct}%` }} />
                          </div>
                        </div>
                      );
                    })}
                    <div className="flex items-center gap-1.5 text-[10px] text-sp-gold font-semibold uppercase pt-1">
                      <Check className="w-3.5 h-3.5" /> Ballot registered
                    </div>
                  </div>
                ) : (
                  /* BALLOT — single choice = round markers, multi = squares */
                  <div className="space-y-2">
                    {options.map((option, optIdx) => {
                      const selected = chosen.includes(optIdx);
                      return (
                        <button
                          key={optIdx}
                          type="button"
                          onClick={() => toggleOption(poll, optIdx)}
                          aria-pressed={selected}
                          className={`w-full text-left px-3 py-2.5 text-xs rounded-md border flex items-center gap-3 transition-all cursor-pointer ${
                            selected
                              ? 'bg-sp-gold/15 border-sp-gold text-white'
                              : 'bg-neutral-900 border-sp-bronze/40 text-text-warm/90 hover:border-sp-gold/60 hover:text-white'
                          }`}
                        >
                          <span className={`w-4 h-4 shrink-0 flex items-center justify-center border ${
                            poll.allowMultiple ? 'rounded-sm' : 'rounded-full'
                          } ${selected ? 'border-sp-gold bg-sp-gold text-black' : 'border-sp-bronze'}`}>
                            {selected && <Check className="w-3 h-3" />}
                          </span>
                          <span>{option.text}</span>
                        </button>
                      );
                    })}
                    <button
                      type="button"
                      onClick={() => handleVote(poll)}
                      disabled={!chosen.length || submittingId === poll.id}
                      className="w-full mt-2 py-2.5 bg-sp-gold hover:bg-white disabled:opacity-40 disabled:cursor-not-allowed border border-transparent rounded-lg text-xs font-bold uppercase tracking-wider text-black transition-all cursor-pointer font-serif"
                    >
                      {submittingId === poll.id ? 'Casting ballot...' : 'Cast my vote'}
                    </button>
                  </div>
                )}

                <div className="flex justify-between items-center text-[9px] text-text-warm/40 pt-2 border-t border-sp-bronze/10">
                  <span>Total: {totalVotes} votes</span>
                  {user && !poll.hasVoted && <span>Voting as {user.email}</span>}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
