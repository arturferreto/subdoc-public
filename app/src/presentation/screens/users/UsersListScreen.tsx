import Users from 'lucide-react-native/icons/users';
import { ActivityIndicator, ScrollView, StyleSheet, View } from 'react-native';

import type { ManagedUser } from '@/domain/models/user';
import {
  AppText,
  Button,
  ListCard,
  ListRow,
  OfflineBanner,
  SearchField,
  StateBlock,
  SwitchRow,
} from '@/presentation/components';
import type { UsersState } from '@/presentation/hooks/useUsers';
import { roleLabel, t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import { filterUsers } from './filter-users';

export interface UsersListScreenProps {
  state: UsersState;
  query: string;
  onQueryChange: (query: string) => void;
  showInactive: boolean;
  onShowInactiveChange: (value: boolean) => void;
  offline: boolean;
  onOpenUser: (id: string) => void;
  onAdd: () => void;
  onRetry: () => void;
}

function subtitleOf(user: ManagedUser): string {
  const parts = [user.email, roleLabel[user.role]];
  if (!user.lastLoginAt) {
    parts.push(t.users.neverSignedIn);
  }
  return parts.join(' · ');
}

export function UsersListScreen({
  state,
  query,
  onQueryChange,
  showInactive,
  onShowInactiveChange,
  offline,
  onOpenUser,
  onAdd,
  onRetry,
}: UsersListScreenProps) {
  if (state.status === 'error') {
    return (
      <View style={styles.screen}>
        <StateBlock
          kind="error"
          title={t.states.errorTitle}
          code={`ERR-USERS-${state.code}`}
          actionLabel={t.states.retry}
          onAction={onRetry}
        />
      </View>
    );
  }

  const visible = state.status === 'ready' ? filterUsers(state.users, query, showInactive) : [];
  const hasAnyUser = state.status === 'ready' && state.users.length > 0;

  return (
    <View style={styles.screen}>
      {offline ? <OfflineBanner /> : null}
      <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
        <SearchField
          label={t.users.searchLabel}
          value={query}
          onChangeText={onQueryChange}
          clearLabel={t.users.clearSearch}
        />
        <SwitchRow
          label={t.users.showInactive}
          value={showInactive}
          onValueChange={onShowInactiveChange}
          testID="show-inactive"
        />

        {state.status === 'loading' ? (
          <View style={styles.loading} accessibilityLiveRegion="polite">
            <ActivityIndicator color={theme.color.action.primary} />
            <AppText variant="bodySm" tone="secondary">
              {t.states.loading}
            </AppText>
          </View>
        ) : visible.length > 0 ? (
          <>
            <AppText variant="caption" tone="tertiary">
              {t.users.count(visible.length)}
            </AppText>
            <ListCard>
              {visible.map((user) => (
                <ListRow
                  key={user.id}
                  testID={`user-${user.id}`}
                  title={user.name}
                  subtitle={subtitleOf(user)}
                  inactive={!user.isActive}
                  inactiveLabel={t.users.inactive}
                  onPress={() => onOpenUser(user.id)}
                />
              ))}
            </ListCard>
          </>
        ) : hasAnyUser ? (
          <StateBlock
            kind="empty"
            title={t.users.noResultsTitle}
            description={t.users.noResultsText}
            actionLabel={query ? t.users.clearSearch : undefined}
            onAction={query ? () => onQueryChange('') : undefined}
          />
        ) : (
          <StateBlock
            kind="empty"
            icon={Users}
            title={t.users.emptyTitle}
            description={t.users.emptyText}
            actions={<Button compact label={t.users.add} onPress={onAdd} disabled={offline} />}
          />
        )}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[3] },
  loading: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingVertical: theme.space[6],
    justifyContent: 'center',
  },
});
