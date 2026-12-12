import fs from 'node:fs';
import path from 'node:path';
import { config } from '../src/config.js';

/** Refresh the public wiki snapshot bundled with the bot. */
const source = path.join(config.root, '..', 'src', 'lib', 'wiki-seeds');
const target = path.join(config.root, 'knowledge', 'wiki-seeds');

if (!fs.existsSync(source)) {
  console.error(`No wiki seeds at ${source}`);
  process.exit(1);
}
fs.mkdirSync(target, { recursive: true });
let count = 0;
for (const file of fs.readdirSync(source).filter((f) => f.endsWith('.json'))) {
  fs.copyFileSync(path.join(source, file), path.join(target, file));
  count += 1;
}
console.log(`Synced ${count} public wiki seed files into ${target}`);
