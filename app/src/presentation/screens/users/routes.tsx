import { Stack, useLocalSearchParams, useRouter } from 'expo-router';
import { useState } from 'react';

import { HeaderTextButton, StateScreen, useToast } from '@/presentation/components';
import { useUsers } from '@/presentation/hooks/useUsers';
import { t } from '@/presentation/i18n';
import { canAccessManagement } from '@/presentation/navigation/guards';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe, useSessionService } from '@/presentation/session/SessionContext';
import { appConfig } from '@/services/config';
import { useIsOnline } from '@/services/connectivity';

import { useUserFormModel } from './useUserFormModel';
import { UserFormScreen } from './UserFormScreen';
import { UsersListScreen } from './UsersListScreen';

export function NoPermissionScreen() {
  const router = useRouter();
  return (
    <StateScreen
      kind="noPermission"
      title={t.states.noPermissionTitle}
      description={t.states.noPermissionText}
      actionLabel={t.states.backToHome}
      onAction={() => router.replace('/')}
    />
  );
}

export function UsersListRoute() {
  const me = useMe();
  const router = useRouter();
  const { users } = useRepositories();
  const { state, retry } = useUsers(users, canAccessManagement(me));
  const online = useIsOnline();
  const [query, setQuery] = useState('');
  const [showInactive, setShowInactive] = useState(false);

  if (!canAccessManagement(me)) {
    return <NoPermissionScreen />;
  }
  const openNew = () => router.push('/management/users/new');

  return (
    <>
      <Stack.Screen
        options={{
          headerRight: () => (
            <HeaderTextButton
              label={`+ ${t.users.add}`}
              accessibilityLabel={t.users.add}
              onPress={openNew}
              disabled={!online}
            />
          ),
        }}
      />
      <UsersListScreen
        state={state}
        query={query}
        onQueryChange={setQuery}
        showInactive={showInactive}
        onShowInactiveChange={setShowInactive}
        offline={!online}
        onOpenUser={(id) => router.push({ pathname: '/management/users/[id]', params: { id } })}
        onAdd={openNew}
        onRetry={retry}
      />
    </>
  );
}

function UserFormRoute({ mode, userId }: { mode: 'create' | 'edit'; userId: string | null }) {
  const me = useMe();
  const router = useRouter();
  const showToast = useToast();
  const session = useSessionService();
  const { users: repository } = useRepositories();
  const { state, retry } = useUsers(repository, canAccessManagement(me));
  const online = useIsOnline();
  const users = state.status === 'ready' ? state.users : [];
  const user = userId ? (users.find((candidate) => candidate.id === userId) ?? null) : null;

  const model = useUserFormModel({
    mode,
    user,
    users,
    selfId: me?.id ?? null,
    allowedEmailDomain: appConfig.allowedEmailDomain,
    repository,
    onDone: (toast) => {
      router.back();
      if (toast) {
        showToast(toast);
      }
    },
    onToast: showToast,
    onOpenUser: (id) => router.replace({ pathname: '/management/users/[id]', params: { id } }),
    onSessionError: (error) => session.handleApiError(error),
  });

  if (!canAccessManagement(me)) {
    return <NoPermissionScreen />;
  }
  if (mode === 'edit') {
    if (state.status === 'error') {
      return (
        <StateScreen
          kind="error"
          title={t.states.errorTitle}
          code={`ERR-USERS-${state.code}`}
          actionLabel={t.states.retry}
          onAction={retry}
        />
      );
    }
    if (state.status === 'ready' && !user) {
      return <StateScreen kind="empty" title={t.users.notFoundTitle} />;
    }
    if (!model.base) {
      return <StateScreen kind="empty" title={t.states.loading} />;
    }
  }

  return (
    <>
      {mode === 'edit' && model.base ? <Stack.Screen options={{ title: model.base.name }} /> : null}
      <UserFormScreen mode={mode} model={model} offline={!online} />
    </>
  );
}

export function NewUserRoute() {
  return <UserFormRoute mode="create" userId={null} />;
}

export function EditUserRoute() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return <UserFormRoute mode="edit" userId={id ?? null} />;
}
