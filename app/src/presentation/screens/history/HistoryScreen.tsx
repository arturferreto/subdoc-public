import { useQueryClient } from '@tanstack/react-query';
import { useLocalSearchParams, useRouter } from 'expo-router';
import CalendarDays from 'lucide-react-native/icons/calendar-days';
import TriangleAlert from 'lucide-react-native/icons/triangle-alert';
import { useEffect, useMemo, useState } from 'react';
import { ActivityIndicator, FlatList, Pressable, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import type { HistoryLeave } from '@/domain/models/leave';
import type { SubstitutionSummary } from '@/domain/models/substitution';

import { last30Days } from '@/domain/policies/history-range';
import {
  isOverdue,
  NO_FILTERS,
  presetFilters,
  type HistoryPreset,
  type SubstitutionFilters,
} from '@/domain/policies/substitution-filters';
import { todayIn } from '@/domain/time/month-grid';
import {
  AppText,
  ChipButton,
  Fab,
  HeaderTextButton,
  OfflineBanner,
  RemovableChip,
  StateBlock,
  SubstitutionCard,
  useToast,
} from '@/presentation/components';
import { formatDayMonth } from '@/presentation/format/date-time';
import { historyKey, useHistory } from '@/presentation/hooks/useHistory';
import { inactiveOf } from '@/presentation/hooks/useInactive';
import { useNow } from '@/presentation/hooks/useNow';
import { t } from '@/presentation/i18n';
import { exportParams } from '@/presentation/screens/export/ExportScreen';
import { filterChips } from '@/presentation/screens/filters/filter-chips';
import {
  FiltersSheet,
  labelOf,
  TeacherSelect,
  useTeacherOptions,
  type FilterLabels,
} from '@/presentation/screens/filters/FiltersSheet';
import { RecordChoiceSheet } from '@/presentation/screens/leave/RecordChoiceSheet';
import { useMe } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';

import { LeaveHistoryRow } from './LeaveHistoryRow';

const texts = t.history;

function rangeText({ dateFrom, dateTo }: SubstitutionFilters): string | null {
  if (dateFrom && dateTo) return texts.rangeBoth(formatDayMonth(dateFrom), formatDayMonth(dateTo));
  if (dateFrom) return texts.rangeFrom(formatDayMonth(dateFrom));
  if (dateTo) return texts.rangeTo(formatDayMonth(dateTo));
  return null;
}

type Row =
  | { kind: 'lesson'; item: SubstitutionSummary }
  | { kind: 'leave'; leave: HistoryLeave; items: SubstitutionSummary[] };

function rowsOf(items: readonly SubstitutionSummary[]): Row[] {
  const rows: Row[] = [];
  for (const item of items) {
    const last = rows.at(-1);
    if (item.leave && last?.kind === 'leave' && last.leave.id === item.leave.id) {
      last.items.push(item);
    } else if (item.leave) {
      rows.push({ kind: 'leave', leave: item.leave, items: [item] });
    } else {
      rows.push({ kind: 'lesson', item });
    }
  }
  return rows;
}

function presetOf(param: string): HistoryPreset {
  const preset = param.split(':')[0];
  return preset === 'pending' || preset === 'overdue' ? preset : 'review';
}

function CardSkeleton() {
  return (
    <View style={styles.skeleton}>
      <View style={[styles.bar, styles.barTitle]} />
      <View style={[styles.bar, styles.barMeta]} />
      <View style={[styles.bar, styles.barBadge]} />
    </View>
  );
}

function Separator() {
  return <View style={styles.separator} />;
}

export function HistoryScreen() {
  const me = useMe();
  const router = useRouter();
  const online = useIsOnline();
  const today = todayIn(useNow());
  const isAdmin = me?.role === 'ADMIN';
  const [defaults] = useState<SubstitutionFilters>(() => ({
    ...NO_FILTERS,
    ...last30Days(today),
  }));
  const { preset } = useLocalSearchParams<{ preset?: string }>();
  const [filters, setFilters] = useState(
    preset ? presetFilters(presetOf(preset), today) : defaults,
  );
  const [labels, setLabels] = useState<FilterLabels>({});
  const [request, setRequest] = useState(preset);
  if (preset !== undefined && preset !== request) {
    setRequest(preset);
    setFilters(presetFilters(presetOf(preset), today));
    setLabels({});
  }
  const queryClient = useQueryClient();
  useEffect(() => {
    if (request === undefined) return;
    router.setParams({ preset: undefined });
    const key = historyKey(presetFilters(presetOf(request), today));
    if (queryClient.getQueryData(key)) void queryClient.invalidateQueries({ queryKey: key });
  }, [request, router, queryClient, today]);
  const [filtering, setFiltering] = useState(false);
  const [choosing, setChoosing] = useState(false);
  const [opened, setOpened] = useState<ReadonlyMap<string, boolean>>(() => new Map());
  const teachers = useTeacherOptions();
  const inactiveIds = useMemo(() => inactiveOf(teachers.list.state), [teachers.list.state]);
  const showToast = useToast();
  const { query, items, stalled } = useHistory(filters);
  const rows = useMemo(() => rowsOf(items), [items]);
  const refresh = async () => {
    const result = await query.refetch();
    if (result.isError) showToast(texts.refreshError, 'error');
  };

  const chips = filterChips(filters, labels);
  const defaultRange = filters.dateFrom === defaults.dateFrom && filters.dateTo === defaults.dateTo;
  const count = chips.filter((chip) => chip.key !== 'range' || !defaultRange).length;
  const onlyRange = chips.every((chip) => chip.key === 'range');
  const clear = () => {
    setFilters(defaults);
    setLabels({});
  };
  const loadMore = () => {
    if (query.hasNextPage && !query.isFetchingNextPage && !query.isFetchNextPageError && !stalled) {
      void query.fetchNextPage();
    }
  };

  const header = (
    <View style={styles.header}>
      <View style={styles.titleRow}>
        <AppText variant="titleLg" accessibilityRole="header" style={styles.title}>
          {texts.title}
        </AppText>
        {isAdmin ? (
          <HeaderTextButton
            label={texts.export}
            onPress={() =>
              router.push({ pathname: '/management/export', params: exportParams(filters) })
            }
          />
        ) : null}
      </View>
      <TeacherSelect
        testID="history-teacher"
        teachers={teachers}
        value={filters.teacherId}
        onChange={(teacherId) => {
          setFilters({ ...filters, teacherId });
          setLabels({ ...labels, teacher: labelOf(teachers.options, teacherId) });
        }}
      />
      <View style={styles.chips}>
        {chips.map((chip) => (
          <RemovableChip
            key={chip.key}
            label={chip.label}
            removeLabel={t.week.removeFilter(chip.label)}
            onRemove={() => setFilters({ ...filters, ...chip.remove })}
          />
        ))}
        <ChipButton
          testID="open-filters"
          label={t.week.filters(count)}
          onPress={() => setFiltering(true)}
        />
      </View>
    </View>
  );

  let body = null;
  if (!query.data) {
    if (!online) {
      body = (
        <StateBlock
          kind="offline"
          title={texts.offlineTitle}
          description={texts.offlineText}
          actionLabel={texts.retry}
          onAction={() => void query.refetch()}
        />
      );
    } else if (query.isError) {
      body = (
        <StateBlock
          kind="error"
          title={texts.errorTitle}
          description={texts.errorText}
          actionLabel={texts.retry}
          onAction={() => void query.refetch()}
        />
      );
    } else {
      body = (
        <View
          accessibilityLabel={texts.loading}
          accessibilityLiveRegion="polite"
          style={styles.list}
        >
          {[0, 1, 2, 3].map((index) => (
            <CardSkeleton key={index} />
          ))}
        </View>
      );
    }
  } else if (items.length === 0 && !query.hasNextPage) {
    const range = rangeText(filters);
    body = onlyRange ? (
      <StateBlock
        kind="empty"
        icon={CalendarDays}
        title={texts.emptyPeriodTitle}
        description={range ? texts.emptyPeriodText(range) : texts.emptyEverText}
        actionLabel={texts.changePeriod}
        onAction={() => setFiltering(true)}
      />
    ) : (
      <StateBlock
        kind="empty"
        icon={CalendarDays}
        title={texts.filteredTitle}
        description={texts.filteredText}
        actionLabel={texts.clearFilters}
        onAction={clear}
      />
    );
  }

  const footer = query.isFetchingNextPage ? (
    <View style={styles.footer} accessibilityLiveRegion="polite">
      <ActivityIndicator color={theme.color.action.primary} />
      <AppText variant="bodySm" tone="secondary">
        {texts.loadingMore}
      </AppText>
    </View>
  ) : query.isFetchNextPageError ? (
    <View style={styles.footer}>
      <TriangleAlert size={theme.size.icon.sm} color={theme.color.text.error} />
      <AppText variant="bodySm" tone="error">
        {texts.moreError}
      </AppText>
      <Pressable accessibilityRole="button" hitSlop={12} onPress={() => void query.fetchNextPage()}>
        <AppText variant="labelMd" tone="link" style={styles.link}>
          {texts.retryMore}
        </AppText>
      </Pressable>
    </View>
  ) : stalled ? (
    <View style={styles.footer}>
      <Pressable accessibilityRole="button" hitSlop={12} onPress={() => void query.fetchNextPage()}>
        <AppText variant="labelMd" tone="link">
          {texts.loadMore}
        </AppText>
      </Pressable>
    </View>
  ) : null;

  const isOpen = (row: Extract<Row, { kind: 'leave' }>) =>
    opened.get(row.leave.id) ?? (count > 0 && row.items.length < row.leave.lessonCount);
  const card = (item: SubstitutionSummary) => (
    <SubstitutionCard
      substitution={item}
      awaitingYou={item.status === 'WAITING_CONFIRMATION' && item.substituteId === me?.id}
      overdue={isAdmin && isOverdue(item, today)}
      inactiveIds={inactiveIds}
      onPress={() => router.push({ pathname: '/substitutions/[id]', params: { id: item.id } })}
    />
  );

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      {!online && query.data ? <OfflineBanner /> : null}
      <FlatList
        testID="history-list"
        data={body ? [] : rows}
        keyExtractor={(row) => (row.kind === 'lesson' ? row.item.id : `leave-${row.leave.id}`)}
        ListHeaderComponent={header}
        ListEmptyComponent={body}
        ListFooterComponent={footer}
        contentContainerStyle={styles.content}
        ItemSeparatorComponent={Separator}
        onEndReached={loadMore}
        onEndReachedThreshold={0.5}
        refreshing={query.isRefetching && !query.isFetchingNextPage}
        onRefresh={() => void refresh()}
        renderItem={({ item: row }) =>
          row.kind === 'lesson' ? (
            card(row.item)
          ) : (
            <LeaveHistoryRow
              leave={row.leave}
              items={row.items}
              expanded={isOpen(row)}
              onToggle={() =>
                setOpened((current) => new Map(current).set(row.leave.id, !isOpen(row)))
              }
              renderCard={card}
            />
          )
        }
      />
      <Fab
        testID="new-substitution"
        label={t.screens.newSubstitution}
        onPress={() => setChoosing(true)}
      />
      {filtering ? (
        <FiltersSheet
          value={filters}
          scope="history"
          isAdmin={isAdmin}
          today={today}
          defaults={defaults}
          onApply={(next, nextLabels) => {
            setFilters(next);
            setLabels(nextLabels);
            setFiltering(false);
          }}
          onClose={() => setFiltering(false)}
        />
      ) : null}
      {choosing ? <RecordChoiceSheet isAdmin={isAdmin} onClose={() => setChoosing(false)} /> : null}
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { flexGrow: 1, paddingHorizontal: theme.space[4], paddingBottom: 96 },
  header: { gap: theme.space[3], paddingTop: theme.space[4], paddingBottom: theme.space[3] },
  titleRow: { flexDirection: 'row', alignItems: 'center', gap: theme.space[3] },
  title: { flex: 1 },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: theme.space[2] },
  list: { gap: theme.space[2] },
  separator: { height: theme.space[2] },
  skeleton: {
    gap: theme.space[2],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  bar: {
    height: 12,
    borderRadius: theme.radius.sm,
    backgroundColor: theme.color.bg.surfacePressed,
  },
  barTitle: { width: '70%', height: 16 },
  barMeta: { width: '45%' },
  barBadge: { width: 112, height: 24, borderRadius: theme.radius.pill },
  footer: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'center',
    gap: theme.space[2],
    paddingVertical: theme.space[4],
  },
  link: { textDecorationLine: 'underline' },
});
