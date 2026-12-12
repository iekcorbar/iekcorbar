import fs from 'node:fs';
import path from 'node:path';
import { config } from './config.js';

const STOPWORDS = new Set(
  'the a an and or but if then than this that these those is are was were be been being do does did ' +
  'how what why when where who which can could would should have has had with for from to in on at by ' +
  'it its of my your our their there here about into out up down get got i you we they he she please ' +
  'server minecraft iekcorbar'.split(/\s+/)
);

function tokenize(text) {
  return new Set(
    String(text || '')
      .replace(/([a-z])([A-Z])/g, '$1 $2')
      .toLowerCase()
      .split(/[^a-z0-9]+/)
      .filter((word) => word.length >= 3 && !STOPWORDS.has(word))
      // Light singularisation so "elitemob" matches "EliteMobs", etc.
      .map((word) => (word.length > 4 && word.endsWith('s') && !/(ss|us|is)$/.test(word) ? word.slice(0, -1) : word))
  );
}

function loadMarkdown(dir, scope) {
  if (!fs.existsSync(dir)) return [];
  const out = [];
  for (const file of fs.readdirSync(dir).filter((f) => f.endsWith('.md'))) {
    const raw = fs.readFileSync(path.join(dir, file), 'utf8');
    const docTitle = (raw.match(/^#\s+(.+)$/m) || [])[1] || file;
    for (const [index, section] of raw.split(/^## /m).entries()) {
      const lines = section.split('\n');
      const title = index === 0 ? docTitle : (lines.shift() || '').trim() || docTitle;
      const text = lines.join('\n').trim();
      if (!text) continue;
      out.push({
        scope,
        source: index === 0 ? file : `${file}#${title}`,
        title,
        text,
      });
    }
  }
  return out;
}

function loadWikiSeeds(dir) {
  if (!fs.existsSync(dir)) return [];
  const out = [];
  for (const file of fs.readdirSync(dir).filter((f) => f.endsWith('.json'))) {
    let data;
    try {
      data = JSON.parse(fs.readFileSync(path.join(dir, file), 'utf8'));
    } catch {
      continue;
    }
    for (const page of Array.isArray(data?.pages) ? data.pages : []) {
      const text = String(page.content || '').trim();
      if (!text) continue;
      out.push({
        scope: 'public',
        source: `wiki:${page.slug || page.title}`,
        title: String(page.title || page.slug || 'Wiki'),
        text,
      });
    }
  }
  return out;
}

const knowledgeDir = path.join(config.root, 'knowledge');
const pinnedPaths = ['pinned-live.md', 'config-summary-live.md'];
const pinnedStaff = pinnedPaths
  .map((name) => path.join(knowledgeDir, 'staff', name))
  .filter((file) => fs.existsSync(file))
  .map((file) => fs.readFileSync(file, 'utf8').trim())
  .filter(Boolean)
  .join('\n\n');
// A live snapshot from the public wiki API replaces the bundled seeds when
// present, so the bot never answers from an outdated copied seed.
const hasLiveWiki = fs.existsSync(path.join(knowledgeDir, 'public', 'wiki-live.md'));
const chunks = [
  ...loadMarkdown(path.join(knowledgeDir, 'public'), 'public'),
  ...loadMarkdown(path.join(knowledgeDir, 'staff'), 'staff'),
  ...(hasLiveWiki ? [] : loadWikiSeeds(path.join(knowledgeDir, 'wiki-seeds'))),
];

for (const chunk of chunks) {
  chunk._tokens = tokenize(`${chunk.title} ${chunk.text}`);
  chunk._titleTokens = tokenize(chunk.title);
}

/** Scope isolation: a public question can NEVER see a staff chunk. */
export function retrieve(question, scope, { maxChars = 7500, maxChunks = 6 } = {}) {
  const isStaff = scope === 'staff';
  // Staff answers never use the public website wiki as a source.
  const pool = isStaff ? chunks.filter((chunk) => chunk.scope === 'staff') : chunks.filter((chunk) => chunk.scope === 'public');
  const normalisedQuestion = String(question || '')
    .replace(/\bhp\b/gi, 'health')
    .replace(/\bhoog\b/gi, 'high')
    .replace(/\bbaas\b/gi, 'boss')
    .replace(/\bbazen\b/gi, 'boss');
  const query = tokenize(normalisedQuestion);
  // Natural-language aliases for internal document names.
  const aliases = { board: 'projectbord', prikbord: 'projectbord', handbook: 'handleiding', manual: 'handleiding' };
  for (const [word, alias] of Object.entries(aliases)) {
    if (query.has(word)) query.add(alias);
  }
  const phrase = normalisedQuestion.toLowerCase().trim().slice(0, 80);

  let ranked = [];
  if (query.size) {
    // Rare terms (a name, a plugin id) say more than common ones ("project").
    const documentFrequency = new Map();
    for (const token of query) {
      let count = 0;
      for (const chunk of pool) if (chunk._tokens.has(token)) count += 1;
      documentFrequency.set(token, count);
    }
    ranked = pool
      .map((chunk) => {
        let score = 0;
        for (const token of query) {
          const weight = 1 + Math.log(1 + pool.length / (1 + (documentFrequency.get(token) || 0)));
          if (chunk._titleTokens.has(token)) score += 4 * weight;
          if (chunk._tokens.has(token)) score += weight;
        }
        if (phrase.length > 8 && chunk.text.toLowerCase().includes(phrase)) score += 8;
        return { chunk, score };
      })
      .filter((entry) => entry.score > 0)
      .sort((a, b) => b.score - a.score)
      .slice(0, maxChunks);
  }

  if (!ranked.length) {
    const fallback = pool.find((chunk) => chunk.source.startsWith('join-and-accounts.md'));
    if (fallback) ranked = [{ chunk: fallback, score: 0 }];
  }

  const parts = [];
  let used = 0;
  for (const { chunk } of ranked) {
    const piece = `### ${chunk.title} (source: ${chunk.source})\n${chunk.text}`;
    if (parts.length && used + piece.length > maxChars) break;
    parts.push(piece);
    used += piece.length;
  }
  // Staff always get the current project board, independent of search terms.
  const prefix = isStaff && pinnedStaff ? `${pinnedStaff}\n\n` : '';
  return prefix + parts.join('\n\n');
}

export function knowledgeStats() {
  return {
    public: chunks.filter((c) => c.scope === 'public').length,
    staff: chunks.filter((c) => c.scope === 'staff').length,
  };
}
