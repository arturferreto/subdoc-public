import { createApiClient } from '@/data/api/client';

import { createDeviceRepository } from '../device-repository';

function setup() {
  const requests: Request[] = [];
  const fetchMock = jest.fn(async (input: Request) => {
    requests.push(input);
    return new Response(null, { status: 204 });
  });
  const client = createApiClient({
    baseUrl: 'https://api.test',
    appVersion: '0.1.0',
    getIdToken: async () => 'token',
    fetch: fetchMock as unknown as typeof globalThis.fetch,
  });
  return { repository: createDeviceRepository(client), requests };
}

describe('device repository (M7 B1)', () => {
  it('registers this install with its FCM token, platform and version', async () => {
    const { repository, requests } = setup();

    await repository.register('install-1', 'fcm-token', 'ANDROID', '0.1.0');

    expect(requests[0]!.method).toBe('PUT');
    expect(requests[0]!.url).toBe('https://api.test/v1/me/devices/install-1');
    expect(await requests[0]!.json()).toEqual({
      fcm_token: 'fcm-token',
      platform: 'ANDROID',
      app_version: '0.1.0',
    });
  });

  it('unregisters it, accepting the 204', async () => {
    const { repository, requests } = setup();

    await repository.unregister('install-1');

    expect(requests[0]!.method).toBe('DELETE');
    expect(requests[0]!.url).toBe('https://api.test/v1/me/devices/install-1');
  });
});
