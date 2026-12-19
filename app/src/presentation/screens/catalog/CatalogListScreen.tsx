import type { LucideIcon } from 'lucide-react-native';
import type { ReactNode } from 'react';
import { ActivityIndicator, ScrollView, StyleSheet, View } from 'react-native';

import {
  AppText,
  Button,
  ListCard,
  ListRow,
  OfflineBanner,
  SearchField,
  SectionHeader,
  StateBlock,
  SwitchRow,
} from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

export interface CatalogRow {
  id: string;
  title: string;
  subtitle?: string;
  inactive: boolean;
}

export interface CatalogSection {
  key: string;
  title: string | null;
  rows: CatalogRow[];
}

export type CatalogListStatus =
  | { status: 'loading' }
  | { status: 'error'; code: string }
  | {
      status: 'ready';
      total: number;
      active: number;
    };

export interface CatalogListScreenProps {
  list: CatalogListStatus;
  sections: readonly CatalogSection[];
  query: string;
  onQueryChange: (query: string) => void;
  showInactive: boolean;
  onShowInactiveChange: (value: boolean) => void;
  offline: boolean;
  highlightId: string | null;
  onOpen: (id: string) => void;
  onRetry: () => void;
  errorPrefix: string;
  empty: {
    icon: LucideIcon;
    title: string;
    text: string;
    action: ReactNode;
  };
}

export function CatalogListScreen({
  list,
  sections,
  query,
  onQueryChange,
  showInactive,
  onShowInactiveChange,
  offline,
  highlightId,
  onOpen,
  onRetry,
  errorPrefix,
  empty,
}: CatalogListScreenProps) {
  if (list.status === 'error') {
    return (
      <View style={styles.screen}>
        <StateBlock
          kind="error"
          title={t.states.errorTitle}
          code={`${errorPrefix}-${list.code}`}
          actionLabel={t.states.retry}
          onAction={onRetry}
        />
      </View>
    );
  }

  const shown = sections.reduce((sum, section) => sum + section.rows.length, 0);
  const total = list.status === 'ready' ? list.total : 0;

  function body() {
    if (list.status === 'loading') {
      return (
        <View style={styles.loading} accessibilityLiveRegion="polite">
          <ActivityIndicator color={theme.color.action.primary} />
          <AppText variant="bodySm" tone="secondary">
            {t.states.loading}
          </AppText>
        </View>
      );
    }
    if (total === 0) {
      return (
        <StateBlock
          kind="empty"
          icon={empty.icon}
          title={empty.title}
          description={empty.text}
          actions={empty.action}
        />
      );
    }
    if (shown === 0 && query.trim()) {
      return (
        <StateBlock
          kind="empty"
          title={t.catalog.noResultsTitle}
          description={t.catalog.noResultsText}
          actionLabel={t.catalog.clearSearch}
          onAction={() => onQueryChange('')}
        />
      );
    }
    if (shown === 0) {
      return (
        <StateBlock
          kind="empty"
          title={t.catalog.allInactiveTitle}
          description={t.catalog.allInactiveText}
          actions={
            <Button
              compact
              variant="secondary"
              label={t.catalog.showInactive}
              onPress={() => onShowInactiveChange(true)}
            />
          }
        />
      );
    }
    return sections.map((section) =>
      section.rows.length === 0 ? null : (
        <View key={section.key} style={styles.section}>
          {section.title ? <SectionHeader title={section.title} /> : null}
          <ListCard>
            {section.rows.map((row) => (
              <ListRow
                key={row.id}
                testID={`row-${row.id}`}
                title={row.title}
                subtitle={row.subtitle}
                inactive={row.inactive}
                inactiveLabel={t.catalog.inactive}
                highlighted={row.id === highlightId}
                onPress={() => onOpen(row.id)}
              />
            ))}
          </ListCard>
        </View>
      ),
    );
  }

  const hasRecords = total > 0;

  return (
    <View style={styles.screen}>
      {offline ? <OfflineBanner /> : null}
      <ScrollView contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
        {hasRecords ? (
          <>
            <SearchField
              label={t.catalog.filterLabel}
              value={query}
              onChangeText={onQueryChange}
              clearLabel={t.catalog.clearSearch}
            />
            <SwitchRow
              label={t.catalog.showInactive}
              value={showInactive}
              onValueChange={onShowInactiveChange}
              testID="show-inactive"
            />
          </>
        ) : null}
        {body()}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[3], flexGrow: 1 },
  section: { gap: theme.space[2] },
  loading: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingVertical: theme.space[6],
    justifyContent: 'center',
  },
});
