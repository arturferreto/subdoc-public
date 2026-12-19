import { createApiClient } from '../client';

function captureFetch() {
  const requests: Request[] = [];
  const fetchMock = jest.fn(async (input: Request) => {
    requests.push(input);
    return new Response(JSON.stringify({}), {
      status: 200,
      headers: { 'Content-Type': 'application/json' },
    });
  });
  return { requests, fetchMock: fetchMock as unknown as typeof globalThis.fetch };
}

describe('createApiClient', () => {
  it('sends X-App-Version and no Authorization while signed out', async () => {
    const { requests, fetchMock } = captureFetch();
    const client = createApiClient({
      baseUrl: 'https://api.test',
      appVersion: '0.1.0',
      fetch: fetchMock,
    });

    await client.GET('/v1/me');

    expect(requests[0]?.url).toBe('https://api.test/v1/me');
    expect(requests[0]?.headers.get('X-App-Version')).toBe('0.1.0');
    expect(requests[0]?.headers.has('Authorization')).toBe(false);
  });

  it('adds the bearer token from the provider', async () => {
    const { requests, fetchMock } = captureFetch();
    const client = createApiClient({
      baseUrl: 'https://api.test',
      appVersion: '0.1.0',
      getIdToken: async () => 'id-token',
      fetch: fetchMock,
    });

    await client.GET('/v1/me');

    expect(requests[0]?.headers.get('Authorization')).toBe('Bearer id-token');
  });

  it('quotes a bare If-Match version', async () => {
    const { requests, fetchMock } = captureFetch();
    const client = createApiClient({
      baseUrl: 'https://api.test',
      appVersion: '0.1.0',
      fetch: fetchMock,
    });

    await client.GET('/v1/me', { headers: { 'If-Match': '3' } });

    expect(requests[0]?.headers.get('If-Match')).toBe('"3"');
  });
});
