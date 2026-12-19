import { renderHook } from '@testing-library/react-native';
import { AppState, type AppStateStatus } from 'react-native';

import type { SessionService } from '@/services/session';

import {
  SESSION_CHECK_INTERVAL_MS,
  useForegroundSessionChecks,
} from '../useForegroundSessionChecks';

describe('useForegroundSessionChecks', () => {
  let changeListener: ((state: AppStateStatus) => void) | null = null;
  const remove = jest.fn();

  beforeEach(() => {
    jest.useFakeTimers();
    changeListener = null;
    Object.defineProperty(AppState, 'currentState', { value: 'active', configurable: true });
    jest.spyOn(AppState, 'addEventListener').mockImplementation((_type, listener) => {
      changeListener = listener as (state: AppStateStatus) => void;
      return { remove } as unknown as ReturnType<typeof AppState.addEventListener>;
    });
  });

  afterEach(() => {
    jest.useRealTimers();
    jest.restoreAllMocks();
  });

  function session() {
    return { refresh: jest.fn(async () => undefined) } as unknown as SessionService & {
      refresh: jest.Mock;
    };
  }

  it('checks every 15 minutes while in the foreground', async () => {
    const service = session();
    await renderHook(() => useForegroundSessionChecks(service, true));

    jest.advanceTimersByTime(SESSION_CHECK_INTERVAL_MS);
    expect(service.refresh).toHaveBeenCalledTimes(1);
    jest.advanceTimersByTime(SESSION_CHECK_INTERVAL_MS);
    expect(service.refresh).toHaveBeenCalledTimes(2);
  });

  it('checks when the app comes back and stops the timer in the background', async () => {
    const service = session();
    await renderHook(() => useForegroundSessionChecks(service, true));

    changeListener?.('background');
    jest.advanceTimersByTime(SESSION_CHECK_INTERVAL_MS * 2);
    expect(service.refresh).not.toHaveBeenCalled();

    changeListener?.('active');
    expect(service.refresh).toHaveBeenCalledTimes(1);
  });

  it('does nothing while signed out and cleans up on unmount', async () => {
    const service = session();
    const { rerender, unmount } = await renderHook(
      ({ enabled }: { enabled: boolean }) => useForegroundSessionChecks(service, enabled),
      { initialProps: { enabled: false } },
    );
    jest.advanceTimersByTime(SESSION_CHECK_INTERVAL_MS);
    expect(service.refresh).not.toHaveBeenCalled();

    await rerender({ enabled: true });
    await unmount();
    jest.advanceTimersByTime(SESSION_CHECK_INTERVAL_MS);

    expect(remove).toHaveBeenCalled();
    expect(service.refresh).not.toHaveBeenCalled();
  });
});
