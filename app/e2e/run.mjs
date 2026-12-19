#!/usr/bin/env node

import { execFileSync } from 'node:child_process';
import { readdirSync } from 'node:fs';
import { basename, dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const appId = process.env.APP_ID ?? 'com.arturferreto.subdoc.dev';
const flows =
  process.argv.length > 2
    ? process.argv.slice(2)
    : readdirSync(join(here, 'flows'))
        .filter((file) => file.endsWith('.yaml'))
        .sort()
        .map((file) => join(here, 'flows', file));

const failed = [];
for (const flow of flows) {
  const name = basename(flow, '.yaml');
  console.log(`\n== ${name}`);
  try {
    execFileSync('adb', ['shell', 'am', 'force-stop', appId], { stdio: 'inherit' });
    execFileSync(process.execPath, [join(here, 'seed.mjs'), name], { stdio: 'inherit' });
  } catch {
    failed.push(`${name} (seed)`);
    continue;
  }
  try {
    execFileSync('maestro', ['test', '-e', `APP_ID=${appId}`, flow], {
      stdio: 'inherit',
      shell: process.platform === 'win32',
    });
  } catch {
    failed.push(name);
  }
}
console.log(failed.length > 0 ? `\nFailed: ${failed.join(', ')}` : '\nEvery flow passed.');
process.exit(failed.length > 0 ? 1 : 0);
