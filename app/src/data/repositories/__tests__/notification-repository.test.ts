import { createApiClient } from '@/data/api/client';
import { subscribeToQuery, updateDocument } from '@/firebase';

import { UNREAD_CAP } from '@/domain/models/notification';

import { createNotificationRepository } from '../notification-repository';

jest.mock('@/firebase', () => ({
  updateDocument: jest.fn(async () => undefined),
  subscribeToQuery: jest.fn(() => () => undefined),
}));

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
  return { repository: createNotificationRepository(client), requests };
}

const at = (iso: string) => ({ toDate: () => new Date(iso) });
const doc = (id: string, fields: Record<string, unknown> = {}) => ({
  id,
  fields: {
    user_id: 'u-ana',
    substitution_id: 'sub-1',
    type: 'SUBSTITUTE_REQUESTED',
    title: 'Indicação para substituir',
    message: 'Qui, 22/10',
    is_read: false,
    created_at: at('2026-10-13T12:00:00Z'),
    delivery: { status: 'SENT' },
    ...fields,
  },
});

beforeEach(() => jest.clearAllMocks());

describe('notification repository (M7, C-20)', () => {
  it("lists the user's newest first, one more than the page to know there are older ones", () => {
    const { repository } = setup();
    const listener = { onData: jest.fn(), onError: jest.fn() };
    jest.mocked(subscribeToQuery).mockImplementation((_path, _filters, l) => {
      l.onData([doc('n-1'), doc('bad', { title: 3 }), doc('n-2'), doc('n-3')], true);
      return () => undefined;
    });

    repository.watchPage('u-ana', 3, listener);

    expect(subscribeToQuery).toHaveBeenCalledWith(
      'notifications',
      [{ field: 'user_id', op: '==', value: 'u-ana' }],
      expect.anything(),
      { orderByDesc: 'created_at', limit: 4, metadataChanges: true },
    );
    expect(listener.onData).toHaveBeenCalledWith(
      [
        expect.objectContaining({ id: 'n-1', isRead: false, substitutionId: 'sub-1' }),
        expect.objectContaining({ id: 'n-2' }),
      ],
      true,
      true,
    );
  });

  it('reads the one achievement of ACHIEVEMENT_UNLOCKED and leaves an unknown code out (C-32)', () => {
    const { repository } = setup();
    const listener = { onData: jest.fn(), onError: jest.fn() };
    jest.mocked(subscribeToQuery).mockImplementation((_path, _filters, l) => {
      l.onData(
        [
          doc('n-1', { type: 'ACHIEVEMENT_UNLOCKED', achievement_code: 'LIFESAVER' }),
          doc('n-2', { type: 'ACHIEVEMENT_UNLOCKED', achievement_code: 'NEW_ONE' }),
          doc('n-3', { type: 'LEVEL_UP', achievement_code: null }),
          doc('n-4'),
        ],
        false,
      );
      return () => undefined;
    });

    repository.watchPage('u-ana', 10, listener);

    const items = listener.onData.mock.calls[0]![0] as { achievementCode: string | null }[];
    expect(items.map((item) => item.achievementCode)).toEqual(['LIFESAVER', null, null, null]);
  });

  it('counts the unread ones up to the cap of the tab counter', () => {
    const { repository } = setup();
    const listener = { onData: jest.fn(), onError: jest.fn() };
    jest.mocked(subscribeToQuery).mockImplementation((_path, _filters, l) => {
      l.onData([doc('n-1'), doc('n-2')], false);
      return () => undefined;
    });

    repository.watchUnread('u-ana', listener);

    expect(subscribeToQuery).toHaveBeenCalledWith(
      'notifications',
      [
        { field: 'user_id', op: '==', value: 'u-ana' },
        { field: 'is_read', op: '==', value: false },
      ],
      expect.anything(),
      { limit: UNREAD_CAP },
    );
    expect(listener.onData).toHaveBeenCalledWith(2);
  });

  it('marks one as read with the server time, the only write the Rules take', async () => {
    await setup().repository.markRead('n-1');

    expect(updateDocument).toHaveBeenCalledWith('notifications/n-1', { is_read: true }, [
      'read_at',
    ]);
  });

  it('never writes outside notifications/{id} (ARQ-07)', async () => {
    await setup().repository.markRead('../users/u-ana');

    expect(updateDocument).not.toHaveBeenCalled();
  });

  it('marks all as read through the API, accepting the 204', async () => {
    const { repository, requests } = setup();

    await repository.markAllRead();

    expect(requests[0]!.method).toBe('POST');
    expect(requests[0]!.url).toBe('https://api.test/v1/notifications/read-all');
  });
});
