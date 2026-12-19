import type { LucideIcon } from 'lucide-react-native';
import CalendarCheck from 'lucide-react-native/icons/calendar-check';
import BellOff from 'lucide-react-native/icons/bell-off';
import CalendarClock from 'lucide-react-native/icons/calendar-clock';
import CalendarX from 'lucide-react-native/icons/calendar-x';
import ChevronLeft from 'lucide-react-native/icons/chevron-left';
import ChevronRight from 'lucide-react-native/icons/chevron-right';
import Pause from 'lucide-react-native/icons/pause';
import { useState } from 'react';
import { ActivityIndicator, Pressable, SectionList, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import type { CalendarEvent, CalendarEventType } from '@/domain/models/academic';
import type { Substitution } from '@/domain/models/substitution';
import {
  isOverdue,
  matchesFilters,
  NO_FILTERS,
  type SubstitutionFilters,
} from '@/domain/policies/substitution-filters';
import { groupByDay } from '@/domain/policies/week-agenda';
import { monthOf } from '@/domain/time/month-grid';
import type { Week } from '@/domain/time/week';
import {
  AppText,
  Banner,
  CalendarSheet,
  ChipButton,
  Fab,
  FilterChips,
  OfflineBanner,
  RemovableChip,
  StateBlock,
  SubstitutionCard,
} from '@/presentation/components';
import { formatCardDay, formatDayMonth, formatWeekRange } from '@/presentation/format/date-time';
import type { WeekState } from '@/presentation/hooks/useWeekSubstitutions';
import { t } from '@/presentation/i18n';
import { filterChips } from '@/presentation/screens/filters/filter-chips';
import type { FilterLabels } from '@/presentation/screens/filters/FiltersSheet';
import { theme } from '@/presentation/theme';

export interface WeekScreenProps {
  state: WeekState;
  events: CalendarEvent[];
  week: Week;
  isCurrentWeek: boolean;
  onMoveWeek: (amount: -1 | 1) => void;
  onCurrentWeek: () => void;
  onPickDate: (date: string) => void;
  today: string;
  awaiting: Substitution[];
  toReview: Substitution[];
  filters: SubstitutionFilters;
  labels: FilterLabels;
  meId: string;
  isAdmin: boolean;
  onChangeFilters: (filters: SubstitutionFilters) => void;
  onOpenFilters: () => void;
  inactiveIds?: ReadonlySet<string>;
  notificationsOff?: { onEnable: () => void; onDismiss: () => void } | null;
  offline: boolean;
  onOpen: (id: string) => void;
  onNew: () => void;
  onRetry: () => void;
}

const noteIcons: Record<CalendarEventType, LucideIcon> = {
  HOLIDAY: CalendarX,
  RECESS: Pause,
  SCHOOL_SATURDAY: CalendarCheck,
};

function noteText(event: CalendarEvent): string {
  const day =
    event.startDate === event.endDate
      ? formatCardDay(event.startDate)
      : `${formatDayMonth(event.startDate)} – ${formatDayMonth(event.endDate)}`;
  if (event.type === 'SCHOOL_SATURDAY' && event.followsWeekday) {
    return t.week.noteSaturday(day, t.calendar.weekdaysLong[event.followsWeekday]);
  }
  return t.week.note(day, t.calendar.type[event.type], event.description);
}

function dayTitle(date: string): string {
  const weekday = t.week.weekdayNames[new Date(`${date}T12:00:00Z`).getUTCDay()]!;
  return t.week.dayHeader(weekday, formatDayMonth(date));
}

export function WeekScreen({
  state,
  events,
  week,
  isCurrentWeek,
  onMoveWeek,
  onCurrentWeek,
  onPickDate,
  today,
  awaiting,
  toReview,
  filters,
  labels,
  meId,
  isAdmin,
  onChangeFilters,
  onOpenFilters,
  inactiveIds,
  notificationsOff,
  offline,
  onOpen,
  onNew,
  onRetry,
}: WeekScreenProps) {
  const [picking, setPicking] = useState(false);
  const items: Substitution[] = state.status === 'ready' ? state.items : [];
  const waitingIds = new Set(awaiting.map((item) => item.id));
  const sections = groupByDay(items, today, week)
    .map((group) => ({
      ...group,
      data: group.items.filter((entry) =>
        matchesFilters(entry.substitution, filters, today, entry.swapDay),
      ),
    }))
    .filter((group) => group.data.length > 0);
  const chips = filterChips(filters, labels, meId);
  const filtered = filters.teacherId !== null || chips.length > 0;

  const header = (
    <View style={styles.header}>
      <AppText variant="titleLg" accessibilityRole="header">
        {t.week.title}
      </AppText>
      <View style={styles.navigator}>
        <Pressable
          testID="week-previous"
          accessibilityRole="button"
          accessibilityLabel={t.week.previousWeek}
          onPress={() => onMoveWeek(-1)}
          style={styles.arrow}
        >
          <ChevronLeft size={theme.size.icon.lg} color={theme.color.text.primary} />
        </Pressable>
        <View style={styles.range}>
          <Pressable
            testID="week-range"
            accessibilityRole="button"
            accessibilityHint={t.week.pickDateHint}
            hitSlop={8}
            onPress={() => setPicking(true)}
          >
            <AppText variant="titleMd" accessibilityLiveRegion="polite">
              {formatWeekRange(week.start, week.end)}
            </AppText>
          </Pressable>
          {isCurrentWeek ? null : (
            <Pressable
              testID="current-week"
              accessibilityRole="button"
              accessibilityLabel={t.week.currentWeekLabel}
              hitSlop={14}
              onPress={onCurrentWeek}
            >
              <AppText variant="labelSm" tone="link" style={styles.link}>
                {t.week.currentWeek}
              </AppText>
            </Pressable>
          )}
        </View>
        <Pressable
          testID="week-next"
          accessibilityRole="button"
          accessibilityLabel={t.week.nextWeek}
          onPress={() => onMoveWeek(1)}
          style={styles.arrow}
        >
          <ChevronRight size={theme.size.icon.lg} color={theme.color.text.primary} />
        </Pressable>
      </View>
      {notificationsOff ? (
        <Banner
          kind="warning"
          icon={BellOff}
          text={t.push.offText}
          action={{ label: t.push.enable, onPress: notificationsOff.onEnable }}
          dismiss={{ label: t.push.dismiss, onPress: notificationsOff.onDismiss }}
        />
      ) : null}
      {awaiting.length > 0 ? (
        <Banner
          kind="action"
          text={t.week.awaiting(awaiting.length)}
          action={{ label: t.week.answerNow, onPress: () => onOpen(awaiting[0]!.id) }}
        />
      ) : null}
      {toReview.length > 0 ? (
        <Banner
          kind="warning"
          icon={CalendarClock}
          text={t.week.toReview(toReview.length)}
          action={{ label: t.week.reviewNow, onPress: () => onOpen(toReview[0]!.id) }}
        />
      ) : null}
      <View style={styles.chips}>
        <FilterChips<'all' | 'mine' | ''>
          label={t.week.scope}
          options={[
            { value: 'all', label: t.week.all },
            { value: 'mine', label: t.week.mine },
          ]}
          value={filters.teacherId === null ? 'all' : filters.teacherId === meId ? 'mine' : ''}
          onChange={(scope) =>
            onChangeFilters({ ...filters, teacherId: scope === 'mine' ? meId : null })
          }
        />
        <ChipButton
          testID="open-filters"
          label={t.week.filters(chips.length)}
          onPress={onOpenFilters}
        />
      </View>
      {chips.length > 0 ? (
        <View style={styles.chips}>
          {chips.map((chip) => (
            <RemovableChip
              key={chip.key}
              label={chip.label}
              removeLabel={t.week.removeFilter(chip.label)}
              onRemove={() => onChangeFilters({ ...filters, ...chip.remove })}
            />
          ))}
        </View>
      ) : null}
      {events.map((event) => {
        const Icon = noteIcons[event.type];
        return (
          <View key={event.id} style={styles.note}>
            <Icon size={theme.size.icon.sm} color={theme.color.feedback.warning.fg} />
            <AppText variant="bodySm" style={styles.noteText}>
              {noteText(event)}
            </AppText>
          </View>
        );
      })}
    </View>
  );

  let body = null;
  if (state.status === 'error') {
    body = (
      <StateBlock
        kind="error"
        title={t.states.errorTitle}
        code={`ERR-WEEK-${state.code}`}
        actionLabel={t.states.retry}
        onAction={onRetry}
      />
    );
  } else if (state.status === 'loading') {
    body = (
      <View style={styles.loading} accessibilityLiveRegion="polite">
        <ActivityIndicator color={theme.color.action.primary} />
        <AppText variant="bodySm" tone="secondary">
          {t.states.loading}
        </AppText>
      </View>
    );
  } else if (sections.length === 0) {
    body =
      filtered && items.length > 0 ? (
        <StateBlock
          kind="empty"
          title={t.week.filteredTitle}
          description={t.week.filteredText}
          actionLabel={t.week.clearFilters}
          onAction={() => onChangeFilters(NO_FILTERS)}
        />
      ) : (
        <StateBlock
          kind="empty"
          title={t.week.emptyTitle}
          description={t.week.emptyText}
          actionLabel={t.screens.newSubstitution}
          onAction={onNew}
        />
      );
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      {offline ? <OfflineBanner /> : null}
      <SectionList
        sections={body ? [] : sections}
        keyExtractor={(item) => `${item.substitution.id}${item.swapDay ? '-swap' : ''}`}
        stickySectionHeadersEnabled
        ListHeaderComponent={header}
        ListEmptyComponent={body}
        contentContainerStyle={styles.content}
        ItemSeparatorComponent={Separator}
        renderSectionHeader={({ section }) => (
          <View style={styles.dayHeader}>
            <AppText variant="overline" tone="secondary" accessibilityRole="header">
              {dayTitle(section.date)}
            </AppText>
            {section.isToday ? (
              <View style={styles.today}>
                <AppText variant="labelSm" tone="onPrimary">
                  {t.week.today}
                </AppText>
              </View>
            ) : null}
          </View>
        )}
        renderItem={({ item }) => (
          <SubstitutionCard
            substitution={item.substitution}
            swapDay={item.swapDay}
            awaitingYou={waitingIds.has(item.substitution.id)}
            overdue={isAdmin && isOverdue(item.substitution, today)}
            inactiveIds={inactiveIds}
            onPress={() => onOpen(item.substitution.id)}
          />
        )}
      />
      <Fab testID="new-substitution" label={t.screens.newSubstitution} onPress={onNew} />
      {picking ? (
        <CalendarSheet
          visible
          value={null}
          initialMonth={monthOf(week.start)}
          today={today}
          texts={t.calendarSheet}
          onConfirm={(date) => {
            setPicking(false);
            onPickDate(date);
          }}
          onClose={() => setPicking(false)}
        />
      ) : null}
    </SafeAreaView>
  );
}

function Separator() {
  return <View style={styles.separator} />;
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { flexGrow: 1, paddingHorizontal: theme.space[4], paddingBottom: 96 },
  header: { gap: theme.space[3], paddingTop: theme.space[4], paddingBottom: theme.space[2] },
  navigator: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  arrow: {
    minWidth: theme.size.touch.min,
    minHeight: theme.size.touch.min,
    alignItems: 'center',
    justifyContent: 'center',
  },
  range: { alignItems: 'center' },
  link: { textDecorationLine: 'underline' },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: theme.space[2] },
  note: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  noteText: { flex: 1, color: theme.color.feedback.warning.fg },
  loading: { alignItems: 'center', gap: theme.space[2], paddingVertical: theme.space[6] },
  dayHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[2],
    minHeight: 40,
    paddingTop: theme.space[5],
    paddingBottom: theme.space[2],
    backgroundColor: theme.color.bg.canvas,
  },
  today: {
    paddingHorizontal: theme.space[2],
    paddingVertical: 2,
    borderRadius: theme.radius.pill,
    backgroundColor: theme.color.action.primary,
  },
  separator: { height: theme.space[2] },
});
