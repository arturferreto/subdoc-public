import { createHash } from 'node:crypto';

export const host = process.env.FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8085';
export const projectId = process.env.SEED_PROJECT_ID ?? 'demo-subdoc';

if (!projectId.startsWith('demo-')) {
  console.error(`Refusing to seed "${projectId}": only demo-* emulator projects are allowed.`);
  process.exit(1);
}

const base = `http://${host}/v1/projects/${projectId}/databases/(default)/documents`;

function value(item) {
  if (item === null || item === undefined) return { nullValue: null };
  if (typeof item === 'boolean') return { booleanValue: item };
  if (Number.isInteger(item)) return { integerValue: String(item) };
  if (item instanceof Date) return { timestampValue: item.toISOString() };
  if (Array.isArray(item)) return { arrayValue: { values: item.map(value) } };
  if (typeof item === 'object') return { mapValue: fields(item) };
  return { stringValue: String(item) };
}

function fields(data) {
  const out = {};
  for (const [key, item] of Object.entries(data)) {
    out[key] = value(item);
  }
  return { fields: out };
}

export async function put(path, data) {
  for (let attempt = 1; ; attempt++) {
    const response = await fetch(`${base}/${path}`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer owner' },
      body: JSON.stringify(fields(data)),
    });
    if (response.ok) return;
    if (response.status !== 499 || attempt === 5) {
      throw new Error(`${path}: ${response.status} ${await response.text()}`);
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
  }
}

export async function update(path, data) {
  const mask = Object.keys(data)
    .map((field) => `updateMask.fieldPaths=${encodeURIComponent(field)}`)
    .join('&');
  const response = await fetch(`${base}/${path}?${mask}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json', Authorization: 'Bearer owner' },
    body: JSON.stringify(fields(data)),
  });
  if (!response.ok) {
    throw new Error(`${path}: ${response.status} ${await response.text()}`);
  }
}

export function audit(active, at, by) {
  return {
    is_active: active,
    created_at: at,
    created_by_id: by,
    updated_at: at,
    updated_by_id: by,
    version: 1,
  };
}

export function normalize(text) {
  return text.normalize('NFC').trim().replace(/\s+/g, ' ').toLowerCase();
}

export function uniqueKeyPath(kind, normalized) {
  const hash = createHash('sha256').update(normalized, 'utf8').digest('hex');
  return `unique_keys/${kind}__${hash}`;
}
