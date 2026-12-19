import { act, screen } from '@testing-library/react-native';
import { Stack } from 'expo-router';
import { renderRouter } from 'expo-router/testing-library';
import { Text } from 'react-native';

import type { UserRepository, UsersListener } from '@/data/repositories/user-repository';
import type { ManagedUser } from '@/domain/models/user';
import { t } from '@/presentation/i18n';
import { ManagementScreen } from '@/presentation/screens/management/ManagementScreen';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import { emptyAcademicRepositories } from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { EditUserRoute, NewUserRoute, UsersListRoute } from '../routes';

jest.mock('@/firebase', () => ({}));

const maria: ManagedUser = {
  id: 'u-maria',
  name: 'Maria Souza',
  email: 'maria@school.example',
  role: 'TEACHER',
  isActive: true,
  photoUrl: null,
  lastLoginAt: null,
  linked: true,
  version: 3,
};

function signedInAs(role: 'ADMIN' | 'TEACHER'): SessionState {
  return {
    status: 'signedIn',
    me: makeMe({ id: 'u-admin', role }),
    offline: false,
    notificationPrompt: false,
  };
}

function fakeSession(initial: SessionState) {
  let state = initial;
  const listeners = new Set<() => void>();
  const service = {
    getState: () => state,
    subscribe: (listener: () => void) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    handleApiError: jest.fn(),
  } as unknown as SessionService;
  return {
    service,
    set(next: SessionState) {
      state = next;
      listeners.forEach((listener) => listener());
    },
  };
}

function fakeRepository(users: ManagedUser[]) {
  const unsubscribe = jest.fn();
  const watchAll = jest.fn((listener: UsersListener) => {
    listener.onData(users, false);
    return unsubscribe;
  });
  const repository = { watchAll } as unknown as UserRepository;
  return { repository, watchAll, unsubscribe };
}

function routes(service: SessionService, repository: UserRepository) {
  return {
    _layout: () => (
      <SessionProvider service={service}>
        <RepositoriesProvider
          repositories={{
            users: repository,
            ...emptyAcademicRepositories(),
          }}
        >
          <Stack />
        </RepositoriesProvider>
      </SessionProvider>
    ),
    index: () => <Text>home</Text>,
    management: ManagementScreen,
    'management/users/index': UsersListRoute,
    'management/users/new': NewUserRoute,
    'management/users/[id]': EditUserRoute,
  };
}

describe('Gestão › Usuários guard', () => {
  it.each([
    '/management',
    '/management/users',
    '/management/users/new',
    '/management/users/u-maria',
  ])(
    'shows "Sem permissão" to a TEACHER on %s without opening the users listener',
    async (initialUrl) => {
      const session = fakeSession(signedInAs('TEACHER'));
      const { repository, watchAll } = fakeRepository([maria]);
      await renderRouter(routes(session.service, repository), { initialUrl });

      expect(screen.getByText(t.states.noPermissionTitle)).toBeOnTheScreen();
      expect(watchAll).not.toHaveBeenCalled();
    },
  );

  it('opens the users listener for an ADMIN', async () => {
    const session = fakeSession(signedInAs('ADMIN'));
    const { repository, watchAll } = fakeRepository([maria]);
    await renderRouter(routes(session.service, repository), {
      initialUrl: '/management/users',
    });

    expect(screen.queryByText(t.states.noPermissionTitle)).toBeNull();
    expect(screen.getByText('Maria Souza')).toBeOnTheScreen();
    expect(watchAll).toHaveBeenCalled();
  });

  it('swaps an open form for "Sem permissão" and closes the listener when the ADMIN is demoted', async () => {
    const session = fakeSession(signedInAs('ADMIN'));
    const { repository, unsubscribe } = fakeRepository([maria]);
    await renderRouter(routes(session.service, repository), {
      initialUrl: '/management/users/u-maria',
    });
    expect(screen.queryByText(t.states.noPermissionTitle)).toBeNull();

    await act(async () => session.set(signedInAs('TEACHER')));

    expect(screen.getByText(t.states.noPermissionTitle)).toBeOnTheScreen();
    expect(unsubscribe).toHaveBeenCalled();
  });
});
