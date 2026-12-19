import { fetchHealth, HealthCheckError } from '../health';

const upBody = {
  status: 'UP',
  version: '0.1.0',
  time: '2026-10-13T15:00:00Z',
  firestore: 'UP',
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('fetchHealth', () => {
  it('calls /v1/health on the configured API and parses the body', async () => {
    const fetchMock = jest.fn().mockResolvedValue(jsonResponse(upBody));

    const result = await fetchHealth({ apiUrl: 'https://api.test', fetch: fetchMock });

    expect(result).toEqual(upBody);
    expect(fetchMock).toHaveBeenCalledWith(
      'https://api.test/v1/health',
      expect.objectContaining({ method: 'GET' }),
    );
  });

  it('treats 503 with a valid body as a DOWN result', async () => {
    const downBody = { ...upBody, status: 'DOWN', firestore: 'DOWN' };
    const fetchMock = jest.fn().mockResolvedValue(jsonResponse(downBody, 503));

    await expect(fetchHealth({ apiUrl: 'https://api.test', fetch: fetchMock })).resolves.toEqual(
      downBody,
    );
  });

  it('fails with not-configured when there is no API URL', async () => {
    await expect(fetchHealth({ apiUrl: null })).rejects.toMatchObject({ kind: 'not-configured' });
  });

  it('fails with http on other error statuses', async () => {
    const fetchMock = jest.fn().mockResolvedValue(jsonResponse({}, 500));

    await expect(
      fetchHealth({ apiUrl: 'https://api.test', fetch: fetchMock }),
    ).rejects.toMatchObject({ kind: 'http', httpStatus: 500 });
  });

  it('fails with invalid-response when the body does not match the schema', async () => {
    const fetchMock = jest.fn().mockResolvedValue(jsonResponse({ status: 'OK' }));

    await expect(
      fetchHealth({ apiUrl: 'https://api.test', fetch: fetchMock }),
    ).rejects.toMatchObject({ kind: 'invalid-response' });
  });

  it('fails with network when fetch rejects', async () => {
    const fetchMock = jest.fn().mockRejectedValue(new TypeError('Network request failed'));

    const error = await fetchHealth({ apiUrl: 'https://api.test', fetch: fetchMock }).catch(
      (e: unknown) => e,
    );
    expect(error).toBeInstanceOf(HealthCheckError);
    expect(error).toMatchObject({ kind: 'network' });
  });

  it('fails with timeout when the API does not answer in time', async () => {
    const fetchMock = jest.fn(
      (_url: RequestInfo | URL, init?: RequestInit) =>
        new Promise<Response>((_resolve, reject) => {
          init?.signal?.addEventListener('abort', () => reject(new Error('aborted')));
        }),
    );

    await expect(
      fetchHealth({ apiUrl: 'https://api.test', fetch: fetchMock, timeoutMs: 10 }),
    ).rejects.toMatchObject({ kind: 'timeout' });
  });
});
