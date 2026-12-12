import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { config } from '../src/config.js';
import { isToolCall, executeTool } from '../src/tools.js';

test('only whitelisted tool calls are recognised', () => {
  assert.deepEqual(isToolCall('{"tool":"db_select","args":{"db":"s30266_iekcorbar_player_data","table":"PlayerData"}}').tool, 'db_select');
  assert.equal(isToolCall('{"tool":"shell","args":{"cmd":"ls"}}'), null);
  assert.equal(isToolCall('just prose'), null);
});

test('config tool rejects traversal and unknown paths', async () => {
  const bad = await executeTool('read_config', { path: '../../.env' });
  assert.match(bad, /not allowed/);
  const missing = await executeTool('read_config', { path: 'nope.yml' });
  assert.match(missing, /No config section/);
});

test('db_select only reads known snapshot tables', async () => {
  const dbFile = path.join(config.root, 'knowledge', 'staff', 'db-live.md');
  if (fs.existsSync(dbFile)) {
    const ok = await executeTool('db_select', { db: 's30266_iekcorbar_player_data', table: 'PlayerData' });
    assert.match(ok, /PlayerUUID|player/);
  }
  const bad = await executeTool('db_select', { db: 'secrets', table: 'users' });
  assert.match(bad, /not in the allowed snapshot/);
});

test('grep_config is bounded', async () => {
  const result = await executeTool('grep_config', { query: 'gift-window' });
  assert.ok(typeof result === 'string' && result.length <= 6000);
});
