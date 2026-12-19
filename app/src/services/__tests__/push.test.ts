import type { DeviceRepository } from '@/data/repositories/device-repository';

import { createPushRegistration, firstTime, installationId, openingPush, readPush } from '../push';

const mockGetOpeningPush = jest.fn();
jest.mock('@/firebase', () => ({ getOpeningPush: () => mockGetOpeningPush() }));
const mockStore = new Map<string, string>();
jest.mock('expo-secure-store', () => ({
  getItemAsync: jest.fn(async (key: string) => mockStore.get(key) ?? null),
  setItemAsync: jest.fn(async (key: string, value: string) => {
    mockStore.set(key, value);
  }),
}));
jest.mock('expo-crypto', () => ({ randomUUID: jest.fn(() => 'random-id-1') }));

function setup(token: () => Promise<string> = async () => 'token-1') {
  let refresh: ((token: string) => void) | null = null;
  const devices = {
    register: jest.fn(async () => undefined),
    unregister: jest.fn(async () => undefined),
  } satisfies DeviceRepository;
  const stopRefresh = jest.fn();
  const readInstallation = jest.fn(async () => 'install-1');
  const onTokenRefresh = jest.fn((listener: (token: string) => void) => {
    refresh = listener;
    return stopRefresh;
  });
  const registration = createPushRegistration({
    devices,
    installationId: readInstallation,
    token,
    onTokenRefresh,
    platform: 'ANDROID',
    appVersion: '0.1.0',
  });
  return {
    registration,
    devices,
    stopRefresh,
    readInstallation,
    onTokenRefresh,
    refresh: (value: string) => refresh?.(value),
  };
}

describe('push registration (M7)', () => {
  it('registers the install with its token, and again with each new token', async () => {
    const { registration, devices, refresh } = setup();

    await registration.start();
    refresh('token-2');

    expect(devices.register).toHaveBeenNthCalledWith(1, 'install-1', 'token-1', 'ANDROID', '0.1.0');
    expect(devices.register).toHaveBeenNthCalledWith(2, 'install-1', 'token-2', 'ANDROID', '0.1.0');
  });

  it('lets a failed registration wait for the next session', async () => {
    const { registration, devices } = setup();
    devices.register.mockRejectedValueOnce(new Error('network'));

    await expect(registration.start()).resolves.toBeUndefined();
  });

  it('stops listening and unregisters, never waiting long for the network', async () => {
    jest.useFakeTimers();
    try {
      const { registration, devices, stopRefresh } = setup();
      await registration.start();
      devices.unregister.mockImplementation(() => new Promise(() => undefined));

      const stopped = registration.stop();
      await jest.advanceTimersByTimeAsync(3_000);
      await expect(stopped).resolves.toBeUndefined();
      expect(stopRefresh).toHaveBeenCalled();
      expect(devices.unregister).toHaveBeenCalledWith('install-1');
    } finally {
      jest.useRealTimers();
    }
  });
});

describe('push registration, start and stop in order', () => {
  it('never registers after a sign-out that came right after the sign-in', async () => {
    let giveToken: (token: string) => void = () => undefined;
    const { registration, devices } = setup(
      () =>
        new Promise<string>((resolve) => {
          giveToken = resolve;
        }),
    );

    const started = registration.start();
    const stopped = registration.stop();
    giveToken('token-1');
    await started;
    await stopped;

    expect(devices.register).not.toHaveBeenCalled();
    expect(devices.unregister).toHaveBeenCalledWith('install-1');
  });

  it('sends the DELETE only after a PUT already on its way', async () => {
    const order: string[] = [];
    let finishPut: () => void = () => undefined;
    const { registration, devices } = setup();
    devices.register.mockImplementation(
      () =>
        new Promise<undefined>((resolve) => {
          order.push('put');
          finishPut = () => {
            order.push('put done');
            resolve(undefined);
          };
        }),
    );
    devices.unregister.mockImplementation(async () => {
      order.push('delete');
      return undefined;
    });

    const started = registration.start();
    await new Promise((resolve) => setTimeout(resolve, 0));
    const stopped = registration.stop();
    finishPut();
    await started;
    await stopped;

    expect(order).toEqual(['put', 'put done', 'delete']);
  });

  it('registers again in the next session, reading the installation ID once', async () => {
    const { registration, devices, readInstallation } = setup();

    await registration.start();
    await registration.stop();
    await registration.start();

    expect(devices.register).toHaveBeenCalledTimes(2);
    expect(readInstallation).toHaveBeenCalledTimes(1);
  });

  it('leaves no timer behind once the DELETE answers', async () => {
    jest.useFakeTimers();
    try {
      const { registration } = setup();
      await registration.stop();
      expect(jest.getTimerCount()).toBe(0);
    } finally {
      jest.useRealTimers();
    }
  });

  it('never lets a token that does not come hold the sign-out', async () => {
    jest.useFakeTimers();
    try {
      const { registration, devices } = setup(() => new Promise<string>(() => undefined));
      void registration.start();
      await jest.advanceTimersByTimeAsync(0);

      const stopped = registration.stop();
      await jest.advanceTimersByTimeAsync(3_000);
      await expect(stopped).resolves.toBeUndefined();
      await jest.advanceTimersByTimeAsync(7_000);

      expect(devices.unregister).toHaveBeenCalledWith('install-1');
      expect(devices.register).not.toHaveBeenCalled();
    } finally {
      jest.useRealTimers();
    }
  });

  it('sends the DELETE of a sign-out at once, even while a start waits for the token', async () => {
    const { registration, devices } = setup(() => new Promise<string>(() => undefined));
    void registration.start();
    await new Promise((resolve) => setTimeout(resolve, 0));

    await registration.stop();

    expect(devices.unregister).toHaveBeenCalledWith('install-1');
    expect(devices.register).not.toHaveBeenCalled();
  });

  it('registers a token that comes after the wait, in its turn', async () => {
    jest.useFakeTimers();
    try {
      let giveToken: (token: string) => void = () => undefined;
      const { registration, devices } = setup(
        () =>
          new Promise<string>((resolve) => {
            giveToken = resolve;
          }),
      );
      await Promise.all([registration.start(), jest.advanceTimersByTimeAsync(10_000)]);
      expect(devices.register).not.toHaveBeenCalled();

      giveToken('token-late');
      await jest.advanceTimersByTimeAsync(0);

      expect(devices.register).toHaveBeenCalledWith('install-1', 'token-late', 'ANDROID', '0.1.0');
    } finally {
      jest.useRealTimers();
    }
  });

  it('listens to no token for a sign-in the sign-out cancelled', async () => {
    let giveId: (id: string) => void = () => undefined;
    const { registration, devices, readInstallation, onTokenRefresh } = setup();
    readInstallation.mockImplementation(
      () =>
        new Promise<string>((resolve) => {
          giveId = resolve;
        }),
    );

    const started = registration.start();
    await new Promise((resolve) => setTimeout(resolve, 0));
    const stopped = registration.stop();
    giveId('install-1');
    await started;
    await stopped;

    expect(onTokenRefresh).not.toHaveBeenCalled();
    expect(devices.register).not.toHaveBeenCalled();
    expect(devices.unregister).toHaveBeenCalledWith('install-1');
  });
});

describe('readPush (C-19)', () => {
  const data = {
    notification_id: 'n-1',
    substitution_id: 'sub-1',
    type: 'SUBSTITUTE_ACCEPTED',
    recipient_id: 'u-ana',
  };

  it('takes the push for this user, with the texts of the server', () => {
    expect(readPush({ data, title: 'Bia aceitou', body: 'Qui, 22/10' }, 'u-ana')).toEqual({
      notificationId: 'n-1',
      substitutionId: 'sub-1',
      type: 'SUBSTITUTE_ACCEPTED',
      achievementCode: null,
      leaveId: null,
      title: 'Bia aceitou',
      body: 'Qui, 22/10',
    });
  });

  it('carries the one achievement of an ACHIEVEMENT_UNLOCKED, absent when there are several (C-32)', () => {
    const unlocked = { ...data, type: 'ACHIEVEMENT_UNLOCKED' };
    expect(
      readPush(
        { data: { ...unlocked, achievement_code: 'LIFESAVER' }, title: null, body: null },
        'u-ana',
      )?.achievementCode,
    ).toBe('LIFESAVER');
    expect(
      readPush({ data: unlocked, title: null, body: null }, 'u-ana')?.achievementCode,
    ).toBeNull();
  });

  it('carries the leave of a notice about many of its lessons (C-37)', () => {
    expect(
      readPush({ data: { ...data, leave_id: 'lv-1' }, title: null, body: null }, 'u-ana')?.leaveId,
    ).toBe('lv-1');
  });

  it('drops a push for another account on a shared device, or without its data', () => {
    expect(readPush({ data, title: null, body: null }, 'u-bia')).toBeNull();
    expect(
      readPush({ data: { ...data, substitution_id: '' }, title: null, body: null }, 'u-ana'),
    ).toBeNull();
  });
});

describe('openingPush', () => {
  it('reads the push that started the app once and gives it to every caller', async () => {
    const message = { data: { notification_id: 'n-1' }, title: null, body: null };
    mockGetOpeningPush.mockResolvedValueOnce(message).mockResolvedValue(null);

    const [celebration, overlay] = await Promise.all([openingPush(), openingPush()]);

    expect(celebration).toBe(message);
    expect(overlay).toBe(message);
    expect(await openingPush()).toBe(message);
    expect(mockGetOpeningPush).toHaveBeenCalledTimes(1);
  });
});

describe('firstTime (ARQ-13)', () => {
  it('is true only the first time a key comes', () => {
    expect(firstTime('n-once')).toBe(true);
    expect(firstTime('n-once')).toBe(false);
  });
});

describe('installationId', () => {
  it('is random, made once and kept in SecureStore', async () => {
    mockStore.clear();

    expect(await installationId()).toBe('random-id-1');
    expect(mockStore.get('push.installationId.v1')).toBe('random-id-1');
    mockStore.set('push.installationId.v1', 'kept-id');
    expect(await installationId()).toBe('kept-id');
  });
});
