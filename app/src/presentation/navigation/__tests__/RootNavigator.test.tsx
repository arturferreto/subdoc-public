import { act, screen } from '@testing-library/react-native';
import { renderRouter } from 'expo-router/testing-library';
import { Text } from 'react-native';

import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import { makeMe } from '@/test-utils/fixtures';

import { RootNavigator } from '../RootNavigator';

jest.mock('@/presentation/notifications/PushOverlay', () => ({ PushOverlay: () => null }));

function fakeSession(initial: SessionState) {
  let state = initial;
  const listeners = new Set<() => void>();
  const service = {
    getState: () => state,
    subscribe: (listener: () => void) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    refresh: jest.fn(async () => undefined),
    retryCheck: jest.fn(async () => undefined),
  } as unknown as SessionService;
  return {
    service,
    set(next: SessionState) {
      state = next;
      listeners.forEach((listener) => listener());
    },
  };
}

function routes(service: SessionService) {
  const screenFor = (label: string) =>
    function Placeholder() {
      return <Text>{label}</Text>;
    };
  return {
    _layout: () => (
      <SessionProvider service={service}>
        <RootNavigator />
      </SessionProvider>
    ),
    '(auth)/login': screenFor('login'),
    '(auth)/access-denied': screenFor('access-denied'),
    '(auth)/access-disabled': screenFor('access-disabled'),
    '(auth)/update-required': screenFor('update-required'),
    '(auth)/notification-permission': screenFor('notification-permission'),
    '(auth)/terms-acceptance': screenFor('terms-acceptance'),
    terms: screenFor('terms'),
    '(tabs)/_layout': {
      default: function TabsLayout() {
        const { Slot } = jest.requireActual('expo-router');
        return <Slot />;
      },
    },
    '(tabs)/index': screenFor('week'),
    'substitutions/new': screenFor('new'),
    'substitutions/[id]/index': screenFor('detail'),
    'substitutions/[id]/edit': screenFor('edit'),
    'management/users/index': screenFor('users'),
    'management/users/new': screenFor('new-user'),
    'management/users/[id]': screenFor('edit-user'),
    diagnostics: screenFor('diagnostics'),
  };
}

const signedIn: SessionState = {
  status: 'signedIn',
  me: makeMe(),
  offline: false,
  notificationPrompt: false,
};

describe('RootNavigator', () => {
  it('shows AUTH-01 while checking the saved session', async () => {
    const session = fakeSession({ status: 'checking' });
    await renderRouter(routes(session.service));

    expect(screen.getByText('Verificando acesso…')).toBeOnTheScreen();
  });

  it.each([
    [{ status: 'signedOut', signingIn: false, error: null }, 'login'],
    [{ status: 'denied', reason: 'inactive', email: 'a@school.example' }, 'access-denied'],
    [{ status: 'disabled' }, 'access-disabled'],
    [{ status: 'updateRequired' }, 'update-required'],
    [{ ...signedIn, notificationPrompt: true }, 'notification-permission'],
    [{ ...signedIn, me: makeMe({ termsAcceptance: null }) }, 'terms-acceptance'],
    [
      { ...signedIn, me: makeMe({ termsAcceptance: { version: '0.9', acceptedAt: 'x' } }) },
      'terms-acceptance',
    ],
    [
      { ...signedIn, me: makeMe({ termsAcceptance: null }), notificationPrompt: true },
      'terms-acceptance',
    ],
    [signedIn, 'week'],
  ] as const)('routes %j to %s', async (state, expected) => {
    const session = fakeSession(state as SessionState);
    await renderRouter(routes(session.service));

    expect(await screen.findByText(expected)).toBeOnTheScreen();
  });

  it('moves to the login when the session ends', async () => {
    const session = fakeSession(signedIn);
    await renderRouter(routes(session.service));
    expect(await screen.findByText('week')).toBeOnTheScreen();

    await act(async () => {
      session.set({ status: 'signedOut', signingIn: false, error: null });
    });

    expect(await screen.findByText('login')).toBeOnTheScreen();
  });

  it('holds a deep link and the prompt until the terms are accepted', async () => {
    const pending = {
      ...signedIn,
      me: makeMe({ termsAcceptance: null }),
      notificationPrompt: true,
    };
    const session = fakeSession(pending);
    await renderRouter(routes(session.service), { initialUrl: '/substitutions/new' });
    expect(await screen.findByText('terms-acceptance')).toBeOnTheScreen();
    expect(screen.queryByText('new')).toBeNull();

    await act(async () => {
      session.set({ ...pending, me: makeMe() });
    });

    expect(await screen.findByText('notification-permission')).toBeOnTheScreen();
  });

  it('refuses a deep link into the app while signed out', async () => {
    const session = fakeSession({ status: 'signedOut', signingIn: false, error: null });
    await renderRouter(routes(session.service), { initialUrl: '/substitutions/new' });

    expect(await screen.findByText('login')).toBeOnTheScreen();
    expect(screen.queryByText('new')).toBeNull();
  });
});
