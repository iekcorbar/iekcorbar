import { spawn, spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { config } from './config.js';

function cliEnv() {
  return {
    ...process.env,
    XDG_CONFIG_HOME: config.cliConfigDir,
    XDG_DATA_HOME: config.cliDataDir,
  };
}

/** When the CLI runs in another container, make sure its deny-all config exists there. */
function prepareCli() {
  if (!config.cliContainer) return true;
  const cfg = fs.readFileSync(path.join(config.root, 'opencode.json'), 'utf8');
  const quoted = `'${cfg.replace(/'/g, `'\\''`)}'`;
  const script = `mkdir -p /tmp/botcfg && printf %s ${quoted} > /tmp/botcfg/opencode.json`;
  const result = spawnSync(config.cliBin, ['exec', config.cliContainer, 'sh', '-c', script], {
    encoding: 'utf8',
    timeout: 15_000,
  });
  if (result.error || result.status !== 0) {
    throw new Error(`Could not prepare CLI config in ${config.cliContainer}: ${safeError(result.stderr || result.error?.message)}`);
  }
  return true;
}

function generateViaCli(prompt) {
  const modelRef = `${config.opencode.provider}/${config.opencode.model}`;
  return new Promise((resolve, reject) => {
    const child = spawn(config.cliBin, [...config.cliArgs, 'run', '--pure', '--format', 'json', '-m', modelRef, prompt], {
      cwd: config.root,
      env: cliEnv(),
    });
    let stdout = '';
    let stderr = '';
    child.stdout.on('data', (chunk) => { stdout += chunk; });
    child.stderr.on('data', (chunk) => { stderr += chunk; });
    child.on('error', reject);
    child.on('close', (code) => {
      if (code !== 0) {
        return reject(new Error(`opencode run exited ${code}: ${safeError(stderr)}`));
      }
      const text = stdout
        .split('\n')
        .map((line) => { try { return JSON.parse(line); } catch { return null; } })
        .filter((event) => event?.type === 'text' && event?.part?.text)
        .map((event) => event.part.text)
        .join('\n')
        .trim();
      resolve(text);
    });
  });
}

function ensureModelCli() {
  const result = spawnSync(config.cliBin, [...config.cliArgs, 'models'], {
    cwd: config.root,
    env: cliEnv(),
    encoding: 'utf8',
    timeout: 20_000,
  });
  const modelRef = `${config.opencode.provider}/${config.opencode.model}`;
  if (result.error) throw result.error;
  if (!String(result.stdout || '').includes(modelRef)) {
    throw new Error(`Model ${modelRef} not found in \`opencode models\` on this machine.`);
  }
  return true;
}

function requestHeaders() {
  const auth = Buffer.from(`opencode:${config.opencode.password}`).toString('base64');
  return {
    Authorization: `Basic ${auth}`,
    'Content-Type': 'application/json',
    // Provider credentials are resolved from the active Location; without this
    // header the generate route can report "Model not found" even though the
    // model appears in /api/model for another location.
    'x-opencode-directory': config.opencode.directory,
  };
}

function safeError(body) {
  return String(body || '').replace(/[A-Za-z0-9_-]{32,}/g, '[redacted]').slice(0, 300);
}

/** Stateless, tool-free text generation (V2 HTTP on dev, V1 CLI on the VPS). */
export async function generateText(prompt) {
  if (config.backend === 'cli') return generateViaCli(prompt);
  const response = await fetch(`${config.opencode.url}/api/experimental/generate/text`, {
    method: 'POST',
    headers: requestHeaders(),
    body: JSON.stringify({
      prompt,
      model: { id: config.opencode.model, providerID: config.opencode.provider },
    }),
    signal: AbortSignal.timeout(120_000),
  });
  if (!response.ok) {
    throw new Error(`OpenCode generate ${response.status}: ${safeError(await response.text())}`);
  }
  const json = await response.json();
  return String(json?.data?.text || '').trim();
}

/** Fail fast at startup with a clear message if the configured model is absent. */
export async function ensureModel() {
  if (config.backend === 'cli') {
    prepareCli();
    return ensureModelCli();
  }
  const response = await fetch(`${config.opencode.url}/api/model`, {
    headers: requestHeaders(),
    signal: AbortSignal.timeout(15_000),
  });
  if (!response.ok) {
    throw new Error(`OpenCode API ${response.status}: ${safeError(await response.text())}`);
  }
  const json = await response.json();
  const found = (Array.isArray(json?.data) ? json.data : []).some(
    (m) => m.providerID === config.opencode.provider &&
      (m.id === config.opencode.model || m.modelID === config.opencode.model)
  );
  if (!found) {
    throw new Error(
      `Model ${config.opencode.provider}/${config.opencode.model} not found at ${config.opencode.url} ` +
      `in location ${config.opencode.directory}. Check OPENCODE_MODEL_* and OPENCODE_DIRECTORY.`
    );
  }
  return true;
}
