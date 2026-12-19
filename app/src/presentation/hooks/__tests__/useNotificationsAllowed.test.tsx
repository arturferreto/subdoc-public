import { act, renderHook, waitFor } from '@testing-library/react-native';

import { useNotificationsOffStrip } from '../useNotificationsAllowed';

const mockAllowed = jest.fn();
const mockDismissed = jest.fn();
const mockDismiss = jest.fn(async () => undefined);
jest.mock('@/services/push', () => ({
  notificationsAllowed: () => mockAllowed(),
  notificationsOffDismissed: () => mockDismissed(),
  dismissNotificationsOff: () => mockDismiss(),
}));

beforeEach(() => jest.clearAllMocks());

describe('useNotificationsOffStrip (M7-5)', () => {
  it('shows the strip only with push denied, until dismissed on this device', async () => {
    mockAllowed.mockResolvedValue(false);
    mockDismissed.mockResolvedValue(false);
    const { result } = await renderHook(() => useNotificationsOffStrip());
    await waitFor(() => expect(result.current.shown).toBe(true));

    await act(async () => result.current.dismiss());
    expect(result.current.shown).toBe(false);
    expect(mockDismiss).toHaveBeenCalled();
  });

  it('leaves it out with push allowed, or when it was dismissed before', async () => {
    mockAllowed.mockResolvedValue(true);
    mockDismissed.mockResolvedValue(false);
    const allowed = await renderHook(() => useNotificationsOffStrip());
    await waitFor(() => expect(mockAllowed).toHaveBeenCalled());
    expect(allowed.result.current.shown).toBe(false);

    mockAllowed.mockResolvedValue(false);
    mockDismissed.mockResolvedValue(true);
    const dismissed = await renderHook(() => useNotificationsOffStrip());
    await waitFor(() => expect(mockDismissed).toHaveBeenCalledTimes(2));
    expect(dismissed.result.current.shown).toBe(false);
  });
});
