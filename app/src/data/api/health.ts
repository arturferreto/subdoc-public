import { z } from 'zod';

import type { components } from './schema.gen';

export type HealthStatus = components['schemas']['HealthStatus'];

export const healthStatusSchema = z.object({
  status: z.enum(['UP', 'DOWN']),
  version: z.string(),
  time: z.iso.datetime({ offset: true }),
  firestore: z.enum(['UP', 'DOWN']),
}) satisfies z.ZodType<HealthStatus>;

export type HealthErrorKind =
  'not-configured' | 'network' | 'timeout' | 'invalid-response' | 'http';

export class HealthCheckError extends Error {
  constructor(
    readonly kind: HealthErrorKind,
    readonly httpStatus?: number,
  ) {
    super(`Health check failed: ${kind}${httpStatus ? ` (${httpStatus})` : ''}`);
    this.name = 'HealthCheckError';
  }
}

export interface FetchHealthOptions {
  apiUrl: string | null;
  timeoutMs?: number;
  fetch?: typeof globalThis.fetch;
}

const DEFAULT_TIMEOUT_MS = 10_000;

export async function fetchHealth(options: FetchHealthOptions): Promise<HealthStatus> {
  if (!options.apiUrl) {
    throw new HealthCheckError('not-configured');
  }
  const doFetch = options.fetch ?? globalThis.fetch;
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), options.timeoutMs ?? DEFAULT_TIMEOUT_MS);

  let response: Response;
  try {
    response = await doFetch(`${options.apiUrl}/v1/health`, {
      method: 'GET',
      headers: { Accept: 'application/json' },
      signal: controller.signal,
    });
  } catch {
    throw new HealthCheckError(controller.signal.aborted ? 'timeout' : 'network');
  } finally {
    clearTimeout(timer);
  }

  if (!response.ok && response.status !== 503) {
    throw new HealthCheckError('http', response.status);
  }

  let body: unknown;
  try {
    body = await response.json();
  } catch {
    throw new HealthCheckError('invalid-response', response.status);
  }
  const parsed = healthStatusSchema.safeParse(body);
  if (!parsed.success) {
    throw new HealthCheckError('invalid-response', response.status);
  }
  return parsed.data;
}
