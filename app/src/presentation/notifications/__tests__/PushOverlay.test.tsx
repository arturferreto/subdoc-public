import { act, fireEvent, render, screen } from '@testing-library/react-native';
import { AccessibilityInfo } from 'react-native';

import type { UserRepository } from '@/data/repositories/user-repository';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import type { PushMessage } from '@/services/push';
import { emptyAcademicRepositories } from '@/test-utils/catalog';

import { PushOverlay } from '../PushOverlay';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));
jest.mock('@/firebase', () => ({}));

let mockForeground: ((message: PushMessage) => void) | null = null;
let mockOpened: ((message: PushMessage) => void) | null = null;
let mockOpening: PushMessage | null = null;
jest.mock('@/services/push', () => ({
  ...jest.requireActual('@/services/push'),
  onForegroundPush: (listener: (message: PushMessage) => void) => {
    mockForeground = listener;
    return () => undefined;
  },
  onOpenedPush: (listener: (message: PushMessage) => void) => {
    mockOpened = listener;
    return () => undefined;
  },
  openingPush: async () => mockOpening,
}));

let sequence = 0;
function message(overrides: Record<string, string> = {}): PushMessage {
  sequence += 1;
  return {
    data: {
      notification_id: `n-${sequence}`,
      substitution_id: 'sub-1',
      type: 'SUBSTITUTE_REQUESTED',
      recipient_id: 'u-ana',
      ...overrides,
    },
    title: 'Indicação para substituir',
    body: 'Henrique Teste · Qui, 22/10 · 13:30–15:10 · Física · 1º Ano',
  };
}

async function show() {
  const repositories = { users: {} as UserRepository, ...emptyAcademicRepositories() };
  await render(
    <RepositoriesProvider repositories={repositories}>
      <PushOverlay meId="u-ana" />
    </RepositoriesProvider>,
  );
  return repositories.notifications;
}

beforeEach(() => {
  mockPush.mockClear();
  mockOpening = null;
});

describe('PushOverlay', () => {
  it('shows a push that arrives with the app open, and opens it as read', async () => {
    const notifications = await show();
    const push = message();
    await act(async () => mockForeground?.(push));

    expect(screen.getByText('Indicação para substituir')).toBeOnTheScreen();
    expect(screen.getByText(t.push.now)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('push-banner'));

    expect(notifications.markRead).toHaveBeenCalledWith(push.data.notification_id);
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]',
      params: { id: 'sub-1' },
    });
    expect(screen.queryByTestId('push-banner')).toBeNull();
  });

  it('drops a push for another account and one seen already (C-19, ARQ-13)', async () => {
    await show();
    await act(async () => mockForeground?.(message({ recipient_id: 'u-bia' })));
    expect(screen.queryByTestId('push-banner')).toBeNull();

    const repeated = message();
    await act(async () => mockForeground?.(repeated));
    await fireEvent.press(screen.getByTestId('push-banner'));
    await act(async () => mockForeground?.(repeated));
    expect(screen.queryByTestId('push-banner')).toBeNull();
  });

  it('opens the detail of a notification tapped from the background or a closed app', async () => {
    mockOpening = message({ substitution_id: 'sub-cold' });
    const notifications = await show();
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]',
      params: { id: 'sub-cold' },
    });

    const tapped = message({ substitution_id: 'sub-warm' });
    await act(async () => mockOpened?.(tapped));
    expect(mockPush).toHaveBeenLastCalledWith({
      pathname: '/substitutions/[id]',
      params: { id: 'sub-warm' },
    });
    expect(notifications.markRead).toHaveBeenCalledWith(tapped.data.notification_id);
  });
});

describe('PushOverlay and achievements (C-32)', () => {
  it('opens the leave of a push about many of its lessons, and its lesson without it (C-37)', async () => {
    await show();

    await act(async () => mockOpened?.(message({ leave_id: 'lv-1' })));
    expect(mockPush).toHaveBeenLastCalledWith({ pathname: '/leaves/[id]', params: { id: 'lv-1' } });

    await act(async () => mockOpened?.(message()));
    expect(mockPush).toHaveBeenLastCalledWith({
      pathname: '/substitutions/[id]',
      params: { id: 'sub-1' },
    });
  });

  it('opens the detail of one achievement, and the Conquistas screen for several or a level', async () => {
    await show();

    await act(async () =>
      mockOpened?.(message({ type: 'ACHIEVEMENT_UNLOCKED', achievement_code: 'LIFESAVER' })),
    );
    expect(mockPush).toHaveBeenLastCalledWith({
      pathname: '/achievements',
      params: { code: 'LIFESAVER' },
    });

    await act(async () => mockOpened?.(message({ type: 'ACHIEVEMENT_UNLOCKED' })));
    expect(mockPush).toHaveBeenLastCalledWith({ pathname: '/achievements' });

    await act(async () => mockOpened?.(message({ type: 'LEVEL_UP' })));
    expect(mockPush).toHaveBeenLastCalledWith({ pathname: '/achievements' });
  });
});

describe('PushOverlay and screen readers (WCAG 2.2.1)', () => {
  afterEach(() => {
    jest.useRealTimers();
    jest.restoreAllMocks();
  });

  it('leaves by itself after 6 s without a screen reader', async () => {
    jest.useFakeTimers();
    jest.spyOn(AccessibilityInfo, 'isScreenReaderEnabled').mockResolvedValue(false);
    await show();
    await act(async () => mockForeground?.(message()));
    expect(screen.getByTestId('push-banner')).toBeOnTheScreen();

    await act(async () => {
      jest.advanceTimersByTime(6_000);
    });

    expect(screen.queryByTestId('push-banner')).toBeNull();
  });

  it('stays while a screen reader is on, announced, until opened or put away', async () => {
    jest.useFakeTimers();
    jest.spyOn(AccessibilityInfo, 'isScreenReaderEnabled').mockResolvedValue(true);
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibility');
    await show();
    const push = message();
    await act(async () => mockForeground?.(push));

    expect(announce).toHaveBeenCalledWith(`${push.title}. ${push.body}`);
    await act(async () => {
      jest.advanceTimersByTime(30_000);
    });
    expect(screen.getByTestId('push-banner')).toBeOnTheScreen();

    await fireEvent(screen.getByTestId('push-banner'), 'accessibilityAction', {
      nativeEvent: { actionName: 'dismiss' },
    });
    expect(screen.queryByTestId('push-banner')).toBeNull();
  });
});
