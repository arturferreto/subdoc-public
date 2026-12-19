import { renderHook } from '@testing-library/react-native';
import type { ReactNode } from 'react';

import type { UserRepository } from '@/data/repositories/user-repository';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { emptyAcademicRepositories, fakeNotificationRepository } from '@/test-utils/catalog';

import { unreadBadge, useUnreadCount } from '../useNotifications';

jest.mock('@/firebase', () => ({}));

function wrapperWith(notifications: ReturnType<typeof fakeNotificationRepository>) {
  const repositories = {
    users: {} as UserRepository,
    ...emptyAcademicRepositories(),
    notifications,
  };
  return function Wrapper({ children }: { children: ReactNode }) {
    return <RepositoriesProvider repositories={repositories}>{children}</RepositoriesProvider>;
  };
}

describe('the tab counter', () => {
  it.each([
    [0, undefined],
    [1, 1],
    [12, 12],
    [99, 99],
    [100, '99+'],
  ])('%s unread shows %s', (count, badge) => {
    expect(unreadBadge(count)).toBe(badge);
  });

  it('counts the unread ones of the user, live', async () => {
    const notifications = fakeNotificationRepository([], 3);

    const { result } = await renderHook(() => useUnreadCount('u-ana'), {
      wrapper: wrapperWith(notifications),
    });

    expect(result.current).toBe(3);
    expect(notifications.watchUnread).toHaveBeenCalledWith('u-ana', expect.anything());
  });

  it('opens no listener without a user', async () => {
    const notifications = fakeNotificationRepository([], 3);

    const { result } = await renderHook(() => useUnreadCount(undefined), {
      wrapper: wrapperWith(notifications),
    });

    expect(result.current).toBe(0);
    expect(notifications.watchUnread).not.toHaveBeenCalled();
  });
});
