import { Stack, useRouter } from 'expo-router';
import CalendarDays from 'lucide-react-native/icons/calendar-days';
import ChevronLeft from 'lucide-react-native/icons/chevron-left';
import ChevronRight from 'lucide-react-native/icons/chevron-right';
import { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { ApiError } from '@/data/api/errors';
import type { DashboardQuery } from '@/data/repositories/dashboard-repository';
import { SubstitutionType } from '@/domain/enums';
import type { DashboardPeriod } from '@/domain/models/dashboard';
import {
  defaultPeriod,
  neighborPeriod,
  type PeriodDates,
} from '@/domain/policies/dashboard-period';
import { last30Days } from '@/domain/policies/history-range';
import { NO_FILTERS } from '@/domain/policies/substitution-filters';
import { monthOf, todayIn } from '@/domain/time/month-grid';
import {
  AppText,
  BottomSheet,
  Button,
  ChipButton,
  DateField,
  HeaderTextButton,
  OfflineBanner,
  OptionSheet,
  RemovableChip,
  SegmentedControl,
  StateBlock,
  type SheetOption,
} from '@/presentation/components';
import { useDashboard } from '@/presentation/hooks/useDashboard';
import { useLiveList } from '@/presentation/hooks/useLiveList';
import { useNow } from '@/presentation/hooks/useNow';
import { substitutionTypeLabel, t } from '@/presentation/i18n';
import { canAccessManagement } from '@/presentation/navigation/guards';
import { exportParams } from '@/presentation/screens/export/ExportScreen';
import {
  labelOf,
  useScopeOptions,
  useTeacherOptions,
} from '@/presentation/screens/filters/FiltersSheet';
import { NoPermissionScreen } from '@/presentation/screens/users/routes';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';

import { footerNote, periodSubtitle, periodTitle, previousLabel } from './dashboard-format';
import {
  CardSkeleton,
  DashboardChart,
  RequestersSheet,
  StatCard,
  TeacherCard,
  Trend,
} from './DashboardParts';

const texts = t.dashboard;
const PERIODS: DashboardPeriod[] = ['WEEK', 'MONTH', 'SEMESTER', 'YEAR', 'CUSTOM'];
const TYPES = Object.values(SubstitutionType);

type Filters = Pick<DashboardQuery, 'teacherId' | 'courseId' | 'classId' | 'subjectId' | 'type'>;
const NO_DASHBOARD_FILTERS: Filters = {
  teacherId: null,
  courseId: null,
  classId: null,
  subjectId: null,
  type: null,
};
type Picking = 'teacher' | 'course' | 'class' | 'subject' | 'type' | null;

function CustomSheet({
  initial,
  today,
  onApply,
  onClose,
}: {
  initial: { dateFrom: string; dateTo: string };
  today: string;
  onApply: (range: { dateFrom: string; dateTo: string }) => void;
  onClose: () => void;
}) {
  const [range, setRange] = useState(initial);
  const error = range.dateFrom > range.dateTo ? t.filters.rangeError : null;
  const field = (which: 'dateFrom' | 'dateTo') => (
    <View style={styles.flex}>
      <DateField
        short
        testID={which === 'dateFrom' ? 'custom-from' : 'custom-to'}
        label={which === 'dateFrom' ? t.filters.from : t.filters.to}
        value={range[which]}
        placeholder={t.filters.datePlaceholder}
        onChange={(date) => setRange({ ...range, [which]: date })}
        initialMonth={monthOf(range[which])}
        today={today}
        texts={t.calendarSheet}
        error={which === 'dateTo' ? error : null}
      />
    </View>
  );
  return (
    <BottomSheet
      visible
      title={texts.customTitle}
      onClose={onClose}
      closeLabel={t.actions.close}
      footer={
        <View style={styles.row}>
          <View style={styles.flex}>
            <Button variant="secondary" label={texts.cancel} onPress={onClose} />
          </View>
          <View style={styles.flex}>
            <Button
              testID="custom-apply"
              label={texts.apply}
              disabled={error !== null}
              onPress={() => onApply(range)}
            />
          </View>
        </View>
      }
    >
      <View style={styles.sheetBody}>
        <View style={styles.row}>
          {field('dateFrom')}
          {field('dateTo')}
        </View>
        <AppText variant="bodySm" tone="secondary">
          {texts.customHelp}
        </AppText>
      </View>
    </BottomSheet>
  );
}

function AdminDashboard() {
  const router = useRouter();
  const online = useIsOnline();
  const today = todayIn(useNow());
  const repositories = useRepositories();
  const termList = useLiveList(repositories.academicTerms, true);
  const terms = termList.state.status === 'ready' ? termList.state.items : [];
  const teachers = useTeacherOptions();
  const [chosen, setChosen] = useState<DashboardPeriod | null>(null);
  const period = chosen ?? (termList.state.status === 'loading' ? null : defaultPeriod(terms));
  const [dates, setDates] = useState<PeriodDates>({ dateFrom: null, dateTo: null });
  const [filters, setFilters] = useState<Filters>(NO_DASHBOARD_FILTERS);
  const scope = useScopeOptions(filters.courseId, filters.classId);
  const [picking, setPicking] = useState<Picking>(null);
  const [customOpen, setCustomOpen] = useState(false);
  const [requestersOpen, setRequestersOpen] = useState(false);
  const query: DashboardQuery | null = period ? { period, ...dates, ...filters } : null;
  const { main, swaps, retry } = useDashboard(query);
  const shown = main.data;
  const change = (patch: Partial<Filters>) => setFilters({ ...filters, ...patch });

  const pick = (next: DashboardPeriod) => {
    if (next === 'CUSTOM') {
      setCustomOpen(true);
      return;
    }
    setChosen(next);
    setDates({ dateFrom: null, dateTo: null });
  };
  const move = (direction: -1 | 1) =>
    shown && period ? neighborPeriod(period, shown, direction, terms) : null;
  const previous = move(-1);
  const next = move(1);

  const typeOptions = TYPES.map((type) => ({ value: type, label: substitutionTypeLabel[type] }));
  const chips: {
    key: Exclude<Picking, null>;
    label: string;
    value: string | null;
    options: SheetOption<string>[];
    clear: Partial<Filters>;
  }[] = [
    {
      key: 'teacher',
      label: t.filters.teacher,
      value: filters.teacherId,
      options: teachers.options,
      clear: { teacherId: null },
    },
    {
      key: 'course',
      label: t.filters.course,
      value: filters.courseId,
      options: scope.courses,
      clear: { courseId: null, classId: null, subjectId: null },
    },
    {
      key: 'class',
      label: t.filters.class,
      value: filters.classId,
      options: scope.classes,
      clear: { classId: null, subjectId: null },
    },
    {
      key: 'subject',
      label: t.filters.subject,
      value: filters.subjectId,
      options: scope.subjects,
      clear: { subjectId: null },
    },
    {
      key: 'type',
      label: t.filters.type,
      value: filters.type,
      options: typeOptions,
      clear: { type: null },
    },
  ];
  const sheet = chips.find((chip) => chip.key === picking);
  const choose = (key: Exclude<Picking, null>, value: string) => {
    if (key === 'teacher') change({ teacherId: value });
    if (key === 'course') change({ courseId: value, classId: null, subjectId: null });
    if (key === 'class') change({ classId: value, subjectId: null });
    if (key === 'subject') change({ subjectId: value });
    if (key === 'type') change({ type: TYPES.find((type) => type === value) ?? null });
    setPicking(null);
  };

  const noTerm =
    main.error instanceof ApiError && main.error.code === 'ACADEMIC_TERM_NOT_CONFIGURED';
  let body;
  if (noTerm) {
    body = (
      <StateBlock
        kind="empty"
        icon={CalendarDays}
        title={texts.noTermTitle}
        description={texts.noTermText}
        actionLabel={texts.noTermAction}
        onAction={() => router.push('/management/terms')}
      />
    );
  } else if (!shown) {
    if (!online) {
      body = (
        <StateBlock
          kind="offline"
          title={texts.offlineTitle}
          description={texts.offlineText}
          actionLabel={texts.retry}
          onAction={retry}
        />
      );
    } else if (main.isError) {
      body = (
        <StateBlock
          kind="error"
          title={texts.errorTitle}
          description={texts.errorText}
          actionLabel={texts.retry}
          onAction={retry}
        />
      );
    } else {
      body = (
        <View
          style={styles.cards}
          accessibilityLabel={texts.loading}
          accessibilityLiveRegion="polite"
        >
          {[0, 1, 2].map((index) => (
            <CardSkeleton key={index} />
          ))}
        </View>
      );
    }
  } else if (shown.currentCount === 0) {
    body = (
      <StateBlock
        kind="empty"
        icon={CalendarDays}
        title={texts.emptyTitle}
        description={texts.emptyText}
      />
    );
  } else {
    const against = previousLabel(period!, shown, terms);
    const totalTrend =
      shown.deltaPercent === null ? (
        <AppText variant="bodySm" tone="secondary">
          {texts.noPrevious}
        </AppText>
      ) : (
        <Trend
          change={shown.deltaPercent}
          text={texts.deltaPercent(Math.round(shown.deltaPercent), against)}
        />
      );
    const swapsCard = swaps ? (
      <StatCard
        testID="card-swaps"
        label={texts.swaps}
        value={swaps.current}
        note={
          shown.teacher ? (
            texts.swapsNote
          ) : (
            <Trend
              change={swaps.current - swaps.previous}
              text={texts.deltaCount(swaps.current - swaps.previous, against)}
            />
          )
        }
      />
    ) : (
      <CardSkeleton />
    );
    body = (
      <View style={styles.cards}>
        {shown.teacher ? <TeacherCard teacher={shown.teacher} /> : null}
        <View style={styles.row}>
          <StatCard
            testID="card-period"
            label={texts.totalPeriod}
            value={shown.currentCount}
            note={totalTrend}
          />
          <StatCard
            testID="card-ever"
            label={texts.totalEver}
            value={shown.totalCount}
            note={texts.totalEverNote}
          />
        </View>
        <View style={styles.row}>
          {shown.teacher ? (
            swaps ? (
              <StatCard
                testID="card-activities"
                label={texts.activities}
                value={shown.currentCount - swaps.current}
                note={texts.shareOfPeriod(
                  Math.round(((shown.currentCount - swaps.current) / shown.currentCount) * 100),
                )}
              />
            ) : (
              <CardSkeleton />
            )
          ) : (
            <StatCard
              testID="card-requesters"
              label={texts.requesters}
              value={shown.requestersCount}
              note={texts.seeList}
              onPress={() => setRequestersOpen(true)}
            />
          )}
          {swapsCard}
        </View>
        <DashboardChart dashboard={shown} />
        <AppText variant="bodySm" tone="secondary">
          {footerNote(period!, shown, today)}
        </AppText>
      </View>
    );
  }

  const exportFilters = {
    ...NO_FILTERS,
    ...filters,
    dateFrom: shown?.periodStart ?? null,
    dateTo: shown?.periodEnd ?? null,
  };

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <Stack.Screen
        options={{
          headerRight: () => (
            <HeaderTextButton
              label={texts.export}
              onPress={() =>
                router.push({ pathname: '/management/export', params: exportParams(exportFilters) })
              }
            />
          ),
        }}
      />
      {!online && shown ? <OfflineBanner /> : null}
      <ScrollView contentContainerStyle={styles.content}>
        <SegmentedControl
          label={texts.period}
          options={PERIODS.map((value) => ({ value, label: texts.periods[value] }))}
          value={period ?? 'SEMESTER'}
          onChange={pick}
        />
        <View style={styles.navigator}>
          <Pressable
            testID="period-previous"
            accessibilityRole="button"
            accessibilityLabel={texts.previous}
            accessibilityState={{ disabled: !previous }}
            disabled={!previous}
            hitSlop={12}
            onPress={() => previous && setDates(previous)}
          >
            <ChevronLeft
              size={theme.size.icon.md}
              color={previous ? theme.color.text.primary : theme.color.text.disabled}
            />
          </Pressable>
          <Pressable
            style={styles.title}
            disabled={period !== 'CUSTOM'}
            accessibilityRole={period === 'CUSTOM' ? 'button' : undefined}
            onPress={() => setCustomOpen(true)}
          >
            {shown && period && !noTerm ? (
              <>
                <AppText variant="titleMd" accessibilityRole="header">
                  {periodTitle(period, shown, terms)}
                </AppText>
                <AppText variant="bodySm" tone="secondary">
                  {periodSubtitle(period, shown)}
                </AppText>
              </>
            ) : (
              <AppText variant="titleMd" accessibilityRole="header">
                {texts.periods[period ?? 'SEMESTER']}
              </AppText>
            )}
          </Pressable>
          <Pressable
            testID="period-next"
            accessibilityRole="button"
            accessibilityLabel={texts.next}
            accessibilityState={{ disabled: !next }}
            disabled={!next}
            hitSlop={12}
            onPress={() => next && setDates(next)}
          >
            <ChevronRight
              size={theme.size.icon.md}
              color={next ? theme.color.text.primary : theme.color.text.disabled}
            />
          </Pressable>
        </View>
        <View style={styles.chips}>
          {chips.map((chip) =>
            chip.value ? (
              <RemovableChip
                key={chip.key}
                label={labelOf(chip.options, chip.value) ?? chip.label}
                removeLabel={t.week.removeFilter(labelOf(chip.options, chip.value) ?? chip.label)}
                onRemove={() => change(chip.clear)}
              />
            ) : (
              <ChipButton
                key={chip.key}
                testID={`dashboard-${chip.key}`}
                label={chip.label}
                onPress={() => setPicking(chip.key)}
              />
            ),
          )}
        </View>
        {body}
      </ScrollView>
      {sheet ? (
        <OptionSheet
          visible
          title={sheet.label}
          options={sheet.options}
          selected={sheet.value}
          onSelect={(value) => choose(sheet.key, value)}
          onClose={() => setPicking(null)}
          closeLabel={t.actions.close}
          emptyText={
            (sheet.key === 'class' || sheet.key === 'subject') && !filters.courseId
              ? t.filters.pickCourseFirst
              : t.filters.noOptions
          }
          search={
            sheet.key === 'teacher'
              ? { label: t.filters.searchTeacher, clearLabel: t.catalog.clearSearch }
              : undefined
          }
        />
      ) : null}
      {customOpen ? (
        <CustomSheet
          initial={
            period === 'CUSTOM' && shown
              ? { dateFrom: shown.periodStart, dateTo: shown.periodEnd }
              : last30Days(today)
          }
          today={today}
          onApply={(range) => {
            setChosen('CUSTOM');
            setDates(range);
            setCustomOpen(false);
          }}
          onClose={() => setCustomOpen(false)}
        />
      ) : null}
      {requestersOpen && shown ? (
        <RequestersSheet dashboard={shown} onClose={() => setRequestersOpen(false)} />
      ) : null}
    </SafeAreaView>
  );
}

export function DashboardScreen() {
  const me = useMe();
  return canAccessManagement(me) ? <AdminDashboard /> : <NoPermissionScreen />;
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[4] },
  flex: { flex: 1 },
  row: { flexDirection: 'row', gap: theme.space[3] },
  navigator: { flexDirection: 'row', alignItems: 'center', gap: theme.space[3] },
  title: { flex: 1, alignItems: 'center' },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: theme.space[2] },
  cards: { gap: theme.space[3] },
  sheetBody: { gap: theme.space[4], paddingBottom: theme.space[4] },
});
