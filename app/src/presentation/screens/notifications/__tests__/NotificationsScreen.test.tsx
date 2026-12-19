import { act, fireEvent, render, screen } from '@testing-library/react-native';

import type { NotificationPageListener } from '@/data/repositories/notification-repository';
import type { UserRepository } from '@/data/repositories/user-repository';
import type { AppNotification } from '@/domain/models/notification';
import { ToastProvider } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import {
  emptyAcademicRepositories,
  fakeNotificationRepository,
  makeNotification,
} from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { NotificationsScreen } from '../NotificationsScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({
  useRouter: () => ({ push: mockPush }),
  useFocusEffect: (effect: () => () => void) =>
    jest.requireActual<typeof import('react')>('react').useEffect(effect, [effect]),
}));
jest.mock('@/firebase', () => ({}));
let mockOnline = true;
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => mockOnline }));

const texts = t.notifications;

const unread = makeNotification({ id: 'n-1', substitutionId: 'sub-1' });
const read = makeNotification({
  id: 'n-2',
  substitutionId: 'sub-2',
  type: 'SUBSTITUTE_ACCEPTED',
  title: 'Bia Teste aceitou',
  isRead: true,
});

let pages: { size: number; listener: NotificationPageListener }[];
const lastPage = () => pages[pages.length - 1]!;

async function show() {
  const state: SessionState = {
    status: 'signedIn',
    me: makeMe({ id: 'u-ana', name: 'Ana Teste' }),
    offline: false,
    notificationPrompt: false,
  };
  const service = {
    getState: () => state,
    subscribe: () => () => undefined,
  } as unknown as SessionService;
  const notifications = fakeNotificationRepository();
  notifications.watchPage.mockImplementation((_userId, size, listener) => {
    pages.push({ size, listener });
    return () => undefined;
  });
  const repositories = {
    users: {} as UserRepository,
    ...emptyAcademicRepositories(),
    notifications,
  };
  await render(
    <SessionProvider service={service}>
      <RepositoriesProvider repositories={repositories}>
        <ToastProvider>
          <NotificationsScreen />
        </ToastProvider>
      </RepositoriesProvider>
    </SessionProvider>,
  );
  return notifications;
}

async function answer(items: AppNotification[], more = false, fromCache = false) {
  await act(async () => lastPage().listener.onData(items, fromCache, more));
}

beforeEach(() => {
  jest.clearAllMocks();
  mockOnline = true;
  pages = [];
});

describe('NotificationsScreen (NOT-01)', () => {
  it('shows a skeleton until the first answer', async () => {
    const notifications = await show();

    expect(screen.getByLabelText(texts.loading)).toBeOnTheScreen();
    expect(notifications.watchPage).toHaveBeenCalledWith('u-ana', 20, expect.anything());
  });

  it('lists them newest first, the unread ones marked, with the note at the end', async () => {
    await show();
    await answer([unread, read]);

    expect(
      screen.getByRole('button', { name: /^Não lida\. Indicação para substituir\./ }),
    ).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: /^Bia Teste aceitou\./ })).toBeOnTheScreen();
    expect(screen.getByText(texts.footer)).toBeOnTheScreen();
  });

  it('marks an unread one as read and opens its substitution', async () => {
    const notifications = await show();
    await answer([unread, read]);

    await fireEvent.press(screen.getByText(unread.title));

    expect(notifications.markRead).toHaveBeenCalledWith('n-1');
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]',
      params: { id: 'sub-1' },
    });
  });

  it('opens the detail of the achievement a notification brings (C-32)', async () => {
    await show();
    const achievement = makeNotification({
      id: 'n-3',
      type: 'ACHIEVEMENT_UNLOCKED',
      achievementCode: 'LIFESAVER',
      title: 'Nova conquista: Salva-vidas',
    });
    await answer([achievement]);

    await fireEvent.press(screen.getByText(achievement.title));

    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/achievements',
      params: { code: 'LIFESAVER' },
    });
  });

  it('opens the leave of a notice about many of its lessons (C-37)', async () => {
    await show();
    const notice = makeNotification({
      id: 'n-4',
      leaveId: 'lv-1',
      title: 'Indicação para substituir 3 aulas',
    });
    await answer([notice]);

    await fireEvent.press(screen.getByText(notice.title));

    expect(mockPush).toHaveBeenCalledWith({ pathname: '/leaves/[id]', params: { id: 'lv-1' } });
  });

  it('opens a read one without writing again (the Rules refuse it)', async () => {
    const notifications = await show();
    await answer([unread, read]);

    await fireEvent.press(screen.getByText(read.title));

    expect(notifications.markRead).not.toHaveBeenCalled();
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]',
      params: { id: 'sub-2' },
    });
  });

  it('marks all as read, and tells when it fails', async () => {
    const notifications = await show();
    await answer([unread, read]);

    await fireEvent.press(screen.getByRole('button', { name: texts.markAll }));
    expect(notifications.markAllRead).toHaveBeenCalledTimes(1);

    notifications.markAllRead.mockRejectedValueOnce(new Error('network'));
    await fireEvent.press(screen.getByRole('button', { name: texts.markAll }));
    expect(await screen.findByText(texts.markAllError)).toBeOnTheScreen();
  });

  it('shows the empty state without the header action', async () => {
    await show();
    await answer([]);

    expect(screen.getByText(texts.emptyTitle)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: texts.markAll })).toBeNull();
  });

  it('waits for the server when the cache has nothing (online)', async () => {
    await show();
    await answer([], false, true);

    expect(screen.getByLabelText(texts.loading)).toBeOnTheScreen();
    expect(screen.queryByText(texts.emptyTitle)).toBeNull();
  });

  it('leaves the skeleton when the server confirms the empty cache (I-1)', async () => {
    mockOnline = false;
    await show();
    await answer([], false, true);
    expect(screen.getByText(t.offline.title)).toBeOnTheScreen();

    mockOnline = true;
    await answer([], false, false);

    expect(screen.getByText(texts.emptyTitle)).toBeOnTheScreen();
  });

  it('shows the error with a retry that listens again', async () => {
    await show();
    await act(async () => lastPage().listener.onError('unavailable'));

    expect(screen.getByText(texts.errorTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: t.history.retry }));

    expect(pages).toHaveLength(2);
    expect(screen.getByLabelText(texts.loading)).toBeOnTheScreen();
  });

  it('keeps the cached ones offline, saying they may be stale', async () => {
    mockOnline = false;
    await show();
    await answer([unread], false, true);

    expect(screen.getByText(texts.offline)).toBeOnTheScreen();
    expect(screen.getByText(unread.title)).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: texts.markAll })).toBeDisabled();
  });

  it('tells offline without a cache instead of "no notifications"', async () => {
    mockOnline = false;
    await show();
    await answer([], false, true);

    expect(screen.getByText(t.offline.title)).toBeOnTheScreen();
    expect(screen.queryByText(texts.emptyTitle)).toBeNull();
  });

  it('asks for one page more at the end, keeping the rows while it loads', async () => {
    await show();
    await answer([unread, read], true);
    expect(screen.queryByText(texts.footer)).toBeNull();

    await act(async () => {
      screen.getByTestId('notifications-list').props.onEndReached();
    });

    expect(lastPage().size).toBe(40);
    expect(screen.getByText(t.history.loadingMore)).toBeOnTheScreen();
    expect(screen.getByText(unread.title)).toBeOnTheScreen();
  });

  it('keeps the rows when the next page fails, with a retry', async () => {
    await show();
    await answer([unread, read], true);
    await act(async () => {
      screen.getByTestId('notifications-list').props.onEndReached();
    });
    await act(async () => lastPage().listener.onError('unavailable'));

    expect(screen.getByText(t.history.moreError)).toBeOnTheScreen();
    expect(screen.getByText(unread.title)).toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('button', { name: t.history.retryMore }));
    expect(pages).toHaveLength(3);
    expect(lastPage().size).toBe(40);
  });
});
