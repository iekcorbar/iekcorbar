import fs from 'node:fs';
import path from 'node:path';
import { config } from './config.js';

/** Four read-only tools for the staff assistant. No shell, no writes, no arbitrary paths. */
const FILES = {
  config: path.join(config.root, 'knowledge', 'staff', 'config-live.md'),
  database: path.join(config.root, 'knowledge', 'staff', 'db-live.md'),
};

const TOOLS = new Set(['read_config', 'grep_config', 'db_select', 'server_status']);

function sectionIndex(file, prefix) {
  const out = new Map();
  if (!fs.existsSync(file)) return out;
  const lines = fs.readFileSync(file, 'utf8').split('\n');
  let current = null;
  let buffer = [];
  for (const line of lines) {
    if (line.startsWith(`## ${prefix}`)) {
      if (current) out.set(current, `${out.get(current) || ''}\n${buffer.join('\n')}`);
      current = line.slice(3 + prefix.length).replace(/ \(part \d+\)$/, '');
      buffer = [line];
    } else if (current) {
      buffer.push(line);
    }
  }
  if (current) out.set(current, `${out.get(current) || ''}\n${buffer.join('\n')}`);
  return out;
}

function readConfig({ path: wanted }) {
  const key = String(wanted || '').replace(/\\/g, '/').replace(/^\/+/, '');
  if (!key || key.includes('..') || !/\.(yml|yaml|properties)$/i.test(key)) {
    return 'That path is not allowed.';
  }
  const index = sectionIndex(FILES.config, 'Server config: ');
  const match = [...index.entries()].find(([name]) => name.endsWith(key) || name === key);
  if (!match) return `No config section found for ${key}.`;
  return match[1].slice(0, 6000);
}

function grepConfig({ query }) {
  const q = String(query || '').trim().toLowerCase();
  if (q.length < 3 || q.length > 120) return 'Please give a search term of 3-120 characters.';
  const text = fs.existsSync(FILES.config) ? fs.readFileSync(FILES.config, 'utf8') : '';
  const terms = q.split(/\s+/).filter((t) => t.length >= 3);
  const lines = text.split('\n');
  const hits = [];
  let heading = '';
  for (const line of lines) {
    if (line.startsWith('## ')) heading = line;
    if (terms.some((term) => line.toLowerCase().includes(term)) && !line.startsWith('## ')) {
      hits.push(`${heading}\n${line}`);
      if (hits.length >= 12) break;
    }
  }
  return hits.length ? hits.join('\n').slice(0, 6000) : 'No matching config lines found.';
}

function dbSelect({ db, table }) {
  const wanted = `${String(db || '').toLowerCase().replace(/^s30266_/, '')} :: ${String(table || '').toLowerCase()}`;
  const index = sectionIndex(FILES.database, 'DB: ');
  let match = [...index.entries()].find(([key]) => key.toLowerCase().replace(/^s30266_/, '') === wanted);
  if (!match) {
    // The model sometimes names the wrong database; a unique table name is enough.
    const tableKey = String(table || '').toLowerCase();
    const candidates = [...index.entries()].filter(([key]) => key.toLowerCase().split(' :: ')[1] === tableKey);
    if (candidates.length) match = candidates[0];
  }
  if (!match) return 'That database/table is not in the allowed snapshot.';
  return match[1].slice(0, 6000);
}

async function serverStatus() {
  try {
    const response = await fetch('https://iekcorbar.com/api/status', { signal: AbortSignal.timeout(10_000) });
    if (!response.ok) return `Status API returned ${response.status}.`;
    const data = await response.json();
    const safe = {
      online: data.online,
      players: data.players ?? data.count,
      maxPlayers: data.max ?? data.maxPlayers,
      version: data.version,
      motd: data.motd,
    };
    return JSON.stringify(safe).slice(0, 2000);
  } catch (error) {
    return `Status API unavailable: ${error?.message || error}`;
  }
}

export function isToolCall(text) {
  try {
    const value = JSON.parse(String(text || '').trim());
    if (value && TOOLS.has(value.tool) && value.args && typeof value.args === 'object') return value;
    return null;
  } catch {
    return null;
  }
}

export async function executeTool(tool, args = {}) {
  if (!TOOLS.has(tool)) return 'That tool is not allowed.';
  try {
    if (tool === 'read_config') return readConfig(args);
    if (tool === 'grep_config') return grepConfig(args);
    if (tool === 'db_select') return dbSelect(args);
    if (tool === 'server_status') return await serverStatus();
  } catch (error) {
    return `Tool failed: ${error?.message || error}`;
  }
  return 'Unknown tool.';
}

export const TOOL_DESCRIPTIONS = [
  'read_config {path} - read one live config file (e.g. plugins/EliteMobs/custombosses/events_craftenmine/craftenmines_bane.yml)',
  'grep_config {query} - search all live config files for a term',
  'db_select {db, table} - read the allowed snapshot of one database table',
  'server_status {} - fetch public online/players/version status',
].join('\n');
