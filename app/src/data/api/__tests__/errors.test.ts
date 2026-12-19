import { ApiError } from '@/domain/errors';

import { call } from '../call';
import { createApiClient } from '../client';
import { toApiError } from '../errors';

function client(answer: () => Response) {
  return createApiClient({
    baseUrl: 'https://api.test',
    appVersion: '0.1.0',
    getIdToken: async () => 'token',
    fetch: (async () => answer()) as unknown as typeof globalThis.fetch,
  });
}

describe('API errors (C-24)', () => {
  it('keeps the pt-BR message of a field problem, for a screen that shows it as it is', () => {
    const error = toApiError(400, {
      code: 'VALIDATION_ERROR',
      errors: [
        { field: 'file', code: 'TOO_MANY_ROWS', message: 'O arquivo tem mais de 5.000 linhas.' },
      ],
    });

    expect(error.fieldErrors).toEqual([
      { field: 'file', code: 'TOO_MANY_ROWS', message: 'O arquivo tem mais de 5.000 linhas.' },
    ]);
  });

  it('reads the wait of a 429 from Retry-After', async () => {
    const api = client(
      () =>
        new Response(JSON.stringify({ code: 'RATE_LIMITED' }), {
          status: 429,
          headers: { 'Content-Type': 'application/problem+json', 'Retry-After': '30' },
        }),
    );

    const error = await call((signal) => api.GET('/v1/me', { signal })).catch(
      (caught: unknown) => caught,
    );

    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status: 429, code: 'RATE_LIMITED', retryAfterSeconds: 30 });
  });

  it('reads no wait from a Retry-After date or none at all', () => {
    expect(toApiError(429, {}, 'Wed, 21 Oct 2026 07:28:00 GMT').retryAfterSeconds).toBeNull();
    expect(toApiError(429, {}).retryAfterSeconds).toBeNull();
  });
});
