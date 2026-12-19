import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

import { brand } from '@brand';

const { prepareBrand, sourceOf } = require('../../scripts/brand');

const BRAND = [
  'icon.png',
  'adaptive-icon-foreground.png',
  'adaptive-icon-monochrome.png',
  'splash-icon.png',
  'logo.png',
  'brand.json',
];
const app = path.join(__dirname, '..', '..');

function folder(names: string[], json = '{"logoLabel":"Campus Teste"}'): string {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'brand-test-'));
  for (const name of names) {
    fs.writeFileSync(path.join(dir, name), name === 'brand.json' ? json : name);
  }
  return dir;
}

describe('scripts/brand.js (V-07)', () => {
  it('copies a whole brand and writes the module the app imports as @brand', () => {
    const out = path.join(folder([]), 'brand');

    expect(prepareBrand(folder([...BRAND, 'logo@2x.png']), out)).toBe(true);

    expect(fs.readdirSync(out).sort()).toEqual([...BRAND, 'logo@2x.png', 'index.ts'].sort());
    expect(fs.readFileSync(path.join(out, 'logo.png'), 'utf8')).toBe('logo.png');
    const module = fs.readFileSync(path.join(out, 'index.ts'), 'utf8');
    expect(module).toContain("logo: require('./logo.png')");
    expect(module).toContain('logoLabel: "Campus Teste"');
  });

  it('refuses a brand that lacks a file, naming it', () => {
    const source = folder(BRAND.filter((name) => name !== 'splash-icon.png'));

    expect(() => prepareBrand(source, path.join(folder([]), 'brand'))).toThrow(/splash-icon\.png/);
  });

  it('refuses a brand.json without the logoLabel a screen reader says', () => {
    expect(() => prepareBrand(folder(BRAND, '{}'), path.join(folder([]), 'brand'))).toThrow(
      /logoLabel/,
    );
  });

  it('names brand.json when it is not valid JSON, or holds no object', () => {
    const out = path.join(folder([]), 'brand');

    expect(() => prepareBrand(folder(BRAND, '{label'), out)).toThrow(
      /brand\.json is not valid JSON/,
    );
    expect(() => prepareBrand(folder(BRAND, 'null'), out)).toThrow(/brand\.json needs "logoLabel"/);
  });

  it('runs on EAS before npm install, so before the prebuild that reads app.config.ts', () => {
    const { scripts } = JSON.parse(fs.readFileSync(path.join(app, 'package.json'), 'utf8'));

    expect(scripts['eas-build-pre-install']).toBe('node scripts/brand.js');
    expect(scripts['eas-build-post-install']).toBeUndefined();
  });

  it('removes the folder without a brand, so the app goes back to its neutral look', () => {
    const out = path.join(folder([]), 'brand');
    prepareBrand(folder(BRAND), out);

    expect(prepareBrand(null, out)).toBe(false);

    expect(fs.existsSync(out)).toBe(false);
  });

  it('reads the .tgz that EAS gives as a file variable, or the local folder', () => {
    const source = folder(BRAND);
    const archives = folder([]);
    execFileSync('tar', ['-czf', path.join(path.relative(source, archives), 'brand.tgz'), '.'], {
      cwd: source,
    });

    const extracted = sourceOf({ BRAND_ASSETS_ARCHIVE: path.join(archives, 'brand.tgz') });

    expect(fs.readdirSync(extracted).sort()).toEqual([...BRAND].sort());
    expect(sourceOf({ BRAND_ASSETS_DIR: source })).toBe(source);
    expect(sourceOf({})).toBeNull();
  });

  it('joins the archive from its parts _1, _2…, in numeric order, failing on a gap', () => {
    const source = folder(BRAND);
    const archives = folder([]);
    execFileSync('tar', ['-czf', path.join(path.relative(source, archives), 'brand.tgz'), '.'], {
      cwd: source,
    });
    const whole = fs.readFileSync(path.join(archives, 'brand.tgz'));
    const size = Math.ceil(whole.length / 11);
    const env: Record<string, string> = {};
    for (let index = 10; index >= 0; index -= 1) {
      const file = path.join(archives, `brand.tgz.${index + 1}`);
      fs.writeFileSync(file, whole.subarray(index * size, (index + 1) * size));
      env[`BRAND_ASSETS_ARCHIVE_${index + 1}`] = file;
    }

    expect(fs.readdirSync(sourceOf(env)).sort()).toEqual([...BRAND].sort());
    const gap = { ...env };
    delete gap.BRAND_ASSETS_ARCHIVE_2;
    expect(() => sourceOf(gap)).toThrow(/BRAND_ASSETS_ARCHIVE_2 is missing/);
  });
});

describe('the brand stays out of the repository (V-07)', () => {
  const inCheckout = (() => {
    try {
      execFileSync('git', ['rev-parse', '--is-inside-work-tree'], { cwd: app, stdio: 'ignore' });
      return true;
    } catch {
      return false;
    }
  })();

  (inCheckout ? it : it.skip)(
    'has git ignore what the script writes, with nothing of it tracked',
    () => {
      expect(() =>
        ['brand/logo.png', 'brand.tgz', 'brand.tgz.1'].forEach((file) =>
          execFileSync('git', ['check-ignore', '-q', file], { cwd: app }),
        ),
      ).not.toThrow();
      expect(execFileSync('git', ['ls-files', 'brand'], { cwd: app, encoding: 'utf8' })).toBe('');
    },
  );

  it('gives the tests the neutral brand, whatever a local build copied', () => {
    expect(brand).toBeNull();
  });
});
