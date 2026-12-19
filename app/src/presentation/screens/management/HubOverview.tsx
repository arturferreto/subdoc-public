import CalendarClock from 'lucide-react-native/icons/calendar-clock';
import CalendarX from 'lucide-react-native/icons/calendar-x';
import TriangleAlert from 'lucide-react-native/icons/triangle-alert';
import UserRoundSearch from 'lucide-react-native/icons/user-round-search';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFocusEffect } from 'expo-router';
import { useCallback } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import type { DashboardQuery } from '@/data/repositories/dashboard-repository';
import type { AcademicTerm } from '@/domain/models/academic';
import type { Dashboard, DashboardPending } from '@/domain/models/dashboard';
import type { HistoryPreset } from '@/domain/policies/substitution-filters';
import { AppText, ListCard, ListRow, SectionHeader } from '@/presentation/components';
import { useLiveList } from '@/presentation/hooks/useLiveList';
import type { UsersState } from '@/presentation/hooks/useUsers';
import { t } from '@/presentation/i18n';
import { formatShortDay } from '@/presentation/format/date-time';
import { previousLabel } from '@/presentation/screens/dashboard/dashboard-format';
import { CardSkeleton, Trend } from '@/presentation/screens/dashboard/DashboardParts';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { theme } from '@/presentation/theme';

const texts = t.management;

export interface HubSummary {
  semester: number | null;
  count: number;
  trend: { change: number; text: string } | null;
  requesters: number;
  activeTeachers: number | null;
}

export type OverviewState =
  | { status: 'loading' }
  | { status: 'error' }
  | {
      status: 'ready';
      pending: DashboardPending;
      termMissing: boolean;
      summary: HubSummary | null;
    };

const PENDING_KEY = ['dashboard-pending'];
const SEMESTER: DashboardQuery = {
  period: 'SEMESTER',
  dateFrom: null,
  dateTo: null,
  teacherId: null,
  courseId: null,
  classId: null,
  subjectId: null,
  type: null,
};

function toSummary(data: Dashboard, terms: readonly AcademicTerm[], users: UsersState): HubSummary {
  return {
    semester: terms.find((term) => term.id === data.termId)?.semester ?? null,
    count: data.currentCount,
    trend:
      data.deltaPercent === null
        ? null
        : {
            change: data.deltaPercent,
            text: t.dashboard.deltaPercent(
              Math.round(data.deltaPercent),
              previousLabel('SEMESTER', data, terms),
            ),
          },
    requesters: data.requestersCount,
    activeTeachers:
      users.status === 'ready'
        ? users.users.filter((user) => user.isActive && user.role === 'TEACHER').length
        : null,
  };
}

export function useHubOverview(
  users: UsersState,
  today: string,
): { state: OverviewState; retry: () => void } {
  const { dashboard, academicTerms } = useRepositories();
  const queryClient = useQueryClient();
  const termList = useLiveList(academicTerms, true);
  const terms = termList.state.status === 'ready' ? termList.state.items : [];
  const termMissing =
    termList.state.status === 'ready' &&
    !terms.some((term) => term.isActive && term.endDate >= today);
  const summaryOn = termList.state.status === 'ready' && !termMissing;
  const pending = useQuery({ queryKey: PENDING_KEY, queryFn: () => dashboard.pending() });
  const summary = useQuery({
    queryKey: ['dashboard', SEMESTER],
    queryFn: () => dashboard.read(SEMESTER),
    enabled: summaryOn,
  });

  useFocusEffect(
    useCallback(() => {
      for (const queryKey of [PENDING_KEY, ['dashboard', SEMESTER]]) {
        if (queryClient.getQueryData(queryKey) !== undefined) {
          void queryClient.invalidateQueries({ queryKey, exact: true });
        }
      }
    }, [queryClient]),
  );

  let state: OverviewState;
  if (pending.isError || summary.isError || termList.state.status === 'error') {
    state = { status: 'error' };
  } else if (!pending.data || termList.state.status === 'loading' || (summaryOn && !summary.data)) {
    state = { status: 'loading' };
  } else {
    state = {
      status: 'ready',
      pending: pending.data,
      termMissing,
      summary: summaryOn && summary.data ? toSummary(summary.data, terms, users) : null,
    };
  }
  const retry = () => {
    void pending.refetch();
    if (summaryOn) void summary.refetch();
    if (termList.state.status === 'error') termList.retry();
  };
  return { state, retry };
}

export function HubOverview({
  state,
  onOpenPending,
  onOpenTerms,
  onOpenDashboard,
  onRetry,
}: {
  state: OverviewState;
  onOpenPending: (preset: HistoryPreset) => void;
  onOpenTerms: () => void;
  onOpenDashboard: () => void;
  onRetry: () => void;
}) {
  const dashboardLink = (
    <Pressable
      testID="open-dashboard"
      accessibilityRole="link"
      hitSlop={12}
      onPress={onOpenDashboard}
      style={styles.link}
    >
      <AppText variant="labelMd" tone="link" style={styles.underline}>
        {texts.openDashboard}
      </AppText>
    </Pressable>
  );

  if (state.status === 'loading') {
    return (
      <View accessibilityLabel={texts.pendingLoading} accessibilityLiveRegion="polite">
        <SectionHeader title={texts.pending} />
        <CardSkeleton />
        <SectionHeader title={texts.summary(null)} />
        <CardSkeleton />
        {dashboardLink}
      </View>
    );
  }
  if (state.status === 'error') {
    return (
      <View>
        <SectionHeader title={texts.pending} />
        <View style={styles.error}>
          <TriangleAlert size={theme.size.icon.sm} color={theme.color.text.error} />
          <AppText variant="bodySm" tone="error">
            {texts.overviewError}
          </AppText>
          <Pressable accessibilityRole="button" hitSlop={12} onPress={onRetry}>
            <AppText variant="labelMd" tone="link" style={styles.underline}>
              {texts.overviewRetry}
            </AppText>
          </Pressable>
        </View>
      </View>
    );
  }

  const { pending, termMissing, summary } = state;
  const lines = [
    pending.withoutSubstitute > 0 ? (
      <ListRow
        key="pending"
        testID="pending-without-substitute"
        icon={UserRoundSearch}
        title={texts.withoutSubstitute(pending.withoutSubstitute)}
        subtitle={
          pending.nextWithoutSubstitute
            ? texts.nextWithoutSubstitute(
                formatShortDay(pending.nextWithoutSubstitute.date),
                pending.nextWithoutSubstitute.startTime,
              )
            : texts.withoutSubstituteHint
        }
        onPress={() => onOpenPending('pending')}
      />
    ) : null,
    pending.overdue > 0 ? (
      <ListRow
        key="overdue"
        testID="pending-overdue"
        icon={CalendarX}
        title={texts.overdue(pending.overdue)}
        subtitle={texts.overdueHint}
        onPress={() => onOpenPending('overdue')}
      />
    ) : null,
    pending.reviewRequired > 0 ? (
      <ListRow
        key="review"
        testID="pending-review"
        icon={CalendarClock}
        title={texts.reviewRequired(pending.reviewRequired)}
        subtitle={texts.reviewRequiredHint}
        onPress={() => onOpenPending('review')}
      />
    ) : null,
    termMissing ? (
      <ListRow
        key="term"
        testID="pending-term"
        icon={CalendarX}
        title={texts.termMissing}
        subtitle={texts.termMissingHint}
        onPress={onOpenTerms}
      />
    ) : null,
  ].filter(Boolean);

  return (
    <View>
      {lines.length > 0 ? (
        <>
          <SectionHeader title={texts.pending} />
          <ListCard>{lines}</ListCard>
        </>
      ) : null}
      {summary ? (
        <>
          <SectionHeader title={texts.summary(summary.semester)} />
          <View style={styles.row}>
            <View style={styles.box}>
              <AppText variant="bodySm" tone="secondary">
                {texts.summaryCount}
              </AppText>
              <AppText variant="display">{summary.count}</AppText>
              {summary.trend ? (
                <Trend change={summary.trend.change} text={summary.trend.text} />
              ) : (
                <AppText variant="bodySm" tone="secondary">
                  {t.dashboard.noPrevious}
                </AppText>
              )}
            </View>
            <View style={styles.box}>
              <AppText variant="bodySm" tone="secondary">
                {texts.summaryRequesters}
              </AppText>
              <AppText variant="display">{summary.requesters}</AppText>
              {summary.activeTeachers !== null ? (
                <AppText variant="bodySm" tone="secondary">
                  {texts.ofActive(summary.activeTeachers)}
                </AppText>
              ) : null}
            </View>
          </View>
          {dashboardLink}
        </>
      ) : (
        dashboardLink
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', gap: theme.space[3] },
  box: {
    flex: 1,
    gap: theme.space[1],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  link: { alignSelf: 'flex-start', paddingTop: theme.space[3] },
  underline: { textDecorationLine: 'underline' },
  error: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: theme.space[2],
  },
});
