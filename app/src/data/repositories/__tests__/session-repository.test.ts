import { createApiClient } from '@/data/api/client';
import { ApiError, NetworkError, supportCode, toApiError } from '@/data/api/errors';

import { createSessionRepository } from '../session-repository';

const meDto = {
  id: 'user-1',
  name: 'Ana Teste',
  email: 'ana@school.example',
  role: 'TEACHER',
  is_active: true,
  photo_url: null,
  can_substitute: true,
  has_schedule: false,
};

function respond(status: number, body: unknown, contentType = 'application/json') {
  return jest.fn(
    async (_input: Request) =>
      new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } }),
  );
}

function repository(fetchMock: jest.Mock) {
  const client = createApiClient({
    baseUrl: 'https://api.test',
    appVersion: '0.1.0',
    getIdToken: async () => 'id-token',
    fetch: fetchMock as unknown as typeof globalThis.fetch,
  });
  return createSessionRepository(client);
}

describe('session repository', () => {
  it('POST /v1/session with the bearer token and maps Me', async () => {
    const fetchMock = respond(200, meDto);

    const me = await repository(fetchMock).startSession();

    const request = fetchMock.mock.calls[0]?.[0] as Request;
    expect(request.method).toBe('POST');
    expect(request.url).toBe('https://api.test/v1/session');
    expect(request.headers.get('Authorization')).toBe('Bearer id-token');
    expect(me).toEqual({
      id: 'user-1',
      name: 'Ana Teste',
      email: 'ana@school.example',
      role: 'TEACHER',
      isActive: true,
      photoUrl: null,
      canSubstitute: true,
      hasSchedule: false,
      termsAcceptance: null,
    });
  });

  it('POST /v1/me/terms-acceptance with the version and maps the acceptance', async () => {
    const fetchMock = respond(200, {
      ...meDto,
      terms_acceptance: { version: '1.0', accepted_at: '2026-11-06T17:32:00Z' },
    });

    const me = await repository(fetchMock).acceptTerms('1.0');

    const request = fetchMock.mock.calls[0]?.[0] as Request;
    expect(request.method).toBe('POST');
    expect(request.url).toBe('https://api.test/v1/me/terms-acceptance');
    await expect(request.json()).resolves.toEqual({ version: '1.0' });
    expect(me.termsAcceptance).toEqual({ version: '1.0', acceptedAt: '2026-11-06T17:32:00Z' });
  });

  it('GET /v1/me', async () => {
    const fetchMock = respond(200, meDto);

    await repository(fetchMock).getMe();

    const request = fetchMock.mock.calls[0]?.[0] as Request;
    expect(request.method).toBe('GET');
    expect(request.url).toBe('https://api.test/v1/me');
  });

  it('turns a Problem answer into an ApiError with its code', async () => {
    const fetchMock = respond(
      403,
      { type: 'urn:subdoc:problem:user-inactive', title: 'x', status: 403, code: 'USER_INACTIVE' },
      'application/problem+json',
    );

    await expect(repository(fetchMock).getMe()).rejects.toMatchObject({
      status: 403,
      code: 'USER_INACTIVE',
    });
  });

  it('turns a failed request into a NetworkError', async () => {
    const fetchMock = jest.fn().mockRejectedValue(new TypeError('Network request failed'));

    await expect(repository(fetchMock).getMe()).rejects.toBeInstanceOf(NetworkError);
  });
});

describe('API errors', () => {
  it('reads the code and trace id of a Problem and ignores anything else', () => {
    expect(toApiError(409, { code: 'ACCOUNT_LINK_CONFLICT', trace_id: 't1' })).toMatchObject({
      status: 409,
      code: 'ACCOUNT_LINK_CONFLICT',
      traceId: 't1',
    });
    expect(toApiError(502, 'Bad gateway')).toMatchObject({ status: 502, code: null });
  });

  it('builds support codes for the error states', () => {
    expect(supportCode(new ApiError(403, 'USER_INACTIVE'))).toBe('ERR-403-USER_INACTIVE');
    expect(supportCode(new ApiError(502, null))).toBe('ERR-502');
    expect(supportCode(new NetworkError())).toBe('ERR-NETWORK');
    expect(supportCode(new Error('x'))).toBe('ERR-UNKNOWN');
  });
});

describe('field errors', () => {
  it('keeps the field, code and message of each entry in errors[]', () => {
    const error = toApiError(400, {
      code: 'VALIDATION_ERROR',
      errors: [
        { field: 'email', code: 'INVALID_EMAIL_DOMAIN', message: 'x' },
        { field: 'name', code: 'MAX_LENGTH', message: 'y' },
        { nonsense: true },
      ],
    });

    expect(error.fieldErrors).toEqual([
      { field: 'email', code: 'INVALID_EMAIL_DOMAIN', message: 'x' },
      { field: 'name', code: 'MAX_LENGTH', message: 'y' },
    ]);
  });
});
