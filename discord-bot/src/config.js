import 'dotenv/config';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));

/** Read the local OpenCode service registration if present (password + URL). */
function loadServiceInfo() {
  try {
    return JSON.parse(fs.readFileSync(path.join(os.homedir(), '.config/opencode/service.json'), 'utf8'));
  } catch {
    return {};
  }
}

const service = loadServiceInfo();
const env = process.env;

export const ROOT = path.resolve(HERE, '..');

export const config = Object.freeze({
  discordToken: env.DISCORD_TOKEN || '',
  publicChannelId: env.DISCORD_PUBLIC_CHANNEL_ID || '',
  staffChannelId: env.DISCORD_STAFF_CHANNEL_ID || '',
  // Comma-separated: several staff roles can be allowed (moderator, owner, helper).
  staffRoleIds: String(env.DISCORD_STAFF_ROLE_ID || '').split(',').map((id) => id.trim()).filter(Boolean),
  // Individual staff members can also be allowed by Discord user ID, even if
  // their roles are oddly cached or they have no staff role at all.
  staffUserIds: String(env.DISCORD_STAFF_USER_IDS || '').split(',').map((id) => id.trim()).filter(Boolean),
  opencode: Object.freeze({
    url: String(env.OPENCODE_API_URL || service.urls?.[0] || 'http://127.0.0.1:49374').replace(/\/+$/, ''),
    password: env.OPENCODE_PASSWORD || service.password || '',
    // The generate route resolves provider credentials from the active Location.
    // Use a directory where the opencode-go provider is configured (usually $HOME).
    directory: env.OPENCODE_DIRECTORY || os.homedir(),
    provider: env.OPENCODE_MODEL_PROVIDER || 'opencode-go',
    model: env.OPENCODE_MODEL_ID || 'hy4-flash',
  }),
  // "http" = V2 stateless generate API (local/dev). "cli" = V1 `opencode run`
  // with a deny-all permission config (used on the VPS, where OpenCode is V1).
  backend: env.OPENCODE_BACKEND || 'http',
  cliBin: env.OPENCODE_CLI_BIN || 'opencode',
  // Optional prefix for running the CLI through e.g. `docker exec ... opencode`.
  cliArgs: String(env.OPENCODE_CLI_ARGS || '').trim().split(/\s+/).filter(Boolean),
  cliContainer: env.OPENCODE_CLI_CONTAINER || '',
  cliConfigDir: env.OPENCODE_CLI_CONFIG_DIR || ROOT,
  cliDataDir: env.OPENCODE_CLI_DATA_DIR || path.join(ROOT, 'data'),
  historyLimit: Math.max(1, Number(env.HISTORY_LIMIT || 8)),
  cooldownMs: Math.max(0, Number(env.COOLDOWN_MS || 2500)),
  root: ROOT,
});

export function validateConfig() {
  const problems = [];
  if (!config.discordToken) problems.push('DISCORD_TOKEN');
  if (!config.publicChannelId) problems.push('DISCORD_PUBLIC_CHANNEL_ID');
  if (config.backend === 'http' && !config.opencode.password) {
    problems.push('OPENCODE_PASSWORD (or ~/.config/opencode/service.json)');
  }
  if (config.staffChannelId && !config.staffRoleIds.length && !config.staffUserIds.length) {
    problems.push('DISCORD_STAFF_ROLE_ID or DISCORD_STAFF_USER_IDS (required when DISCORD_STAFF_CHANNEL_ID is set)');
  }
  if (problems.length) {
    throw new Error(`Missing configuration: ${problems.join(', ')}`);
  }
}
