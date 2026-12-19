import { act, renderHook } from '@testing-library/react-native';
import { AppState } from 'react-native';

import { useNow } from '../useNow';

describe('useNow', () => {
  beforeEach(() => jest.useFakeTimers({ now: new Date('2026-10-14T00:30:00Z') }));
  afterEach(() => jest.useRealTimers());

  it('refreshes at the next campus midnight', async () => {
    const { result } = await renderHook(() => useNow());
    const first = result.current.getTime();
    await act(async () => {
      jest.advanceTimersByTime(2.5 * 60 * 60 * 1000 + 1000);
    });
    expect(result.current.getTime()).toBeGreaterThan(first + 2.5 * 60 * 60 * 1000);
  });

  it('refreshes when the app returns to the foreground', async () => {
    let onChange: (state: string) => void = () => undefined;
    const remove = jest.fn();
    jest.spyOn(AppState, 'addEventListener').mockImplementation((_type, listener) => {
      onChange = listener as (state: string) => void;
      return { remove };
    });
    const { result } = await renderHook(() => useNow());
    const first = result.current.getTime();
    jest.setSystemTime(first + 60 * 60 * 1000);
    await act(async () => onChange('active'));
    expect(result.current.getTime()).toBe(first + 60 * 60 * 1000);
  });

  it('also refreshes right after a deadline still ahead (P31)', async () => {
    const deadline = new Date('2026-10-14T01:00:00Z');
    const { result } = await renderHook(() => useNow(deadline));
    await act(async () => {
      jest.advanceTimersByTime(30 * 60 * 1000 + 1000);
    });
    expect(result.current.getTime()).toBeGreaterThan(deadline.getTime());
  });
});
