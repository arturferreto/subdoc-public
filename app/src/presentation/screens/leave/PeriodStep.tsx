import type { UseQueryResult } from '@tanstack/react-query';
import Ban from 'lucide-react-native/icons/ban';
import CalendarCheck from 'lucide-react-native/icons/calendar-check';
import CalendarDays from 'lucide-react-native/icons/calendar-days';
import CalendarX from 'lucide-react-native/icons/calendar-x';
import type { LucideIcon } from 'lucide-react-native';
import PartyPopper from 'lucide-react-native/icons/party-popper';
import UserIcon from 'lucide-react-native/icons/user';
import { StyleSheet, View } from 'react-native';

import type { CalendarEvent } from '@/domain/models/academic';
import type { LeavePeriod } from '@/domain/models/leave';
import type { LeaveSummary } from '@/domain/policies/leave';
import { monthOf } from '@/domain/time/month-grid';
import { AppText, DateField, SelectField, type DayAvailability } from '@/presentation/components';
import { formatCardDay, formatDayMonth } from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';
import { dateLegend, timeRanges } from '@/presentation/screens/substitution-form/substitution-form';
import { theme } from '@/presentation/theme';

import { commitmentLine, dayRange, saturdayWeekday, skippedLine } from './leave-format';
import { NoticePanel } from './NoticePanel';

const texts = t.leave;

export interface PeriodStepProps {
  meName: string;
  teacher: {
    value: string | null;
    valueLabel: string | null;
    options: { value: string; label: string; description?: string }[];
    onChange: (id: string) => void;
  } | null;
  otherName: string | null;
  from: string | null;
  to: string | null;
  onFrom: (date: string) => void;
  onTo: (date: string) => void;
  rangeError: string | null;
  today: string;
  events: readonly CalendarEvent[];
  period: UseQueryResult<LeavePeriod> | null;
  summary: LeaveSummary | null;
  onOpenSubstitution: (id: string) => void;
}

const dayState =
  (today: string) =>
  (date: string): DayAvailability =>
    date < today
      ? { kind: 'unavailable', reason: t.newSubstitution.dayPast }
      : { kind: 'available' };

export function PeriodStep({
  meName,
  teacher,
  otherName,
  from,
  to,
  onFrom,
  onTo,
  rangeError,
  today,
  events,
  period,
  summary,
  onOpenSubstitution,
}: PeriodStepProps) {
  const sheet = {
    today,
    dayState: dayState(today),
    legend: (month: { year: number; month: number }) => dateLegend(events, month),
    texts: t.calendarSheet,
    placeholder: texts.datePlaceholder,
  };
  const commitments = period?.data?.commitments ?? [];
  return (
    <>
      <AppText variant="titleMd" accessibilityRole="header">
        {teacher ? texts.periodTitleOther : texts.periodTitleSelf}
      </AppText>
      {teacher ? (
        <SelectField
          testID="leave-teacher"
          label={texts.teacherLabel}
          value={teacher.value}
          valueLabel={teacher.valueLabel}
          placeholder={texts.teacherPlaceholder}
          sheetTitle={texts.teacherSheet}
          options={teacher.options}
          onChange={teacher.onChange}
          helper={texts.teacherHelp}
          closeLabel={texts.close}
          emptyText={texts.noTeachers}
          search={{ label: t.catalog.filterLabel, clearLabel: t.catalog.clearSearch }}
        />
      ) : (
        <View style={styles.requester}>
          <UserIcon size={18} color={theme.color.text.secondary} />
          <AppText variant="bodySm" tone="secondary" style={styles.flex}>
            {t.newSubstitution.requesterSelf(meName)}
          </AppText>
        </View>
      )}
      <DateField
        {...sheet}
        testID="leave-from"
        label={texts.fromLabel}
        value={from}
        initialMonth={monthOf(from ?? today)}
        onChange={onFrom}
        disabled={teacher !== null && teacher.value === null}
      />
      <DateField
        {...sheet}
        testID="leave-to"
        label={texts.toLabel}
        value={to}
        initialMonth={monthOf(to ?? from ?? today)}
        onChange={onTo}
        helper={rangeError ? null : texts.rangeHelp}
        error={rangeError}
        disabled={teacher !== null && teacher.value === null}
      />
      {period && from && to ? (
        <PeriodSummary
          period={period}
          summary={summary}
          otherName={otherName}
          from={from}
          to={to}
        />
      ) : null}
      {commitments.length > 0 ? (
        <NoticePanel
          kind="warning"
          testID="leave-commitments"
          title={
            otherName
              ? texts.commitmentsOther(otherName, commitments.length)
              : texts.commitmentsSelf(commitments.length)
          }
          lines={[...commitments.map(commitmentLine), texts.commitmentsText(commitments.length)]}
          actions={commitments.map((commitment, index) => ({
            label:
              commitments.length === 1
                ? texts.seeSubstitution
                : `${texts.seeSubstitution} ${index + 1}`,
            onPress: () => onOpenSubstitution(commitment.substitutionId),
          }))}
        />
      ) : null}
    </>
  );
}

function PeriodSummary({
  period,
  summary,
  otherName,
  from,
  to,
}: {
  period: UseQueryResult<LeavePeriod>;
  summary: LeaveSummary | null;
  otherName: string | null;
  from: string;
  to: string;
}) {
  if (period.isPending) {
    return (
      <View
        style={styles.card}
        accessible
        accessibilityLabel={texts.loading(formatDayMonth(from), formatDayMonth(to))}
        accessibilityLiveRegion="polite"
      >
        <View style={styles.summaryHead}>
          <View style={[styles.circle, styles.bone]} />
          <View style={[styles.flex, styles.boneTexts]}>
            <View style={[styles.boneBar, styles.boneWide]} />
            <View style={[styles.boneBar, styles.boneNarrow]} />
          </View>
        </View>
        <View style={[styles.boneBar, styles.boneFull]} />
        <AppText variant="bodySm" tone="secondary">
          {texts.loading(formatDayMonth(from), formatDayMonth(to))}
        </AppText>
      </View>
    );
  }
  if (period.isError || !summary) {
    return (
      <NoticePanel
        kind="error"
        testID="leave-period-error"
        title={texts.errorTitle}
        lines={[texts.errorText]}
        actions={[{ label: texts.retry, onPress: () => void period.refetch() }]}
      />
    );
  }
  const notes: { icon: LucideIcon; color: string; text: string }[] = [
    ...summary.skipped.map((event) => ({
      icon: PartyPopper,
      color: theme.color.feedback.warning.fg,
      text: skippedLine(event),
    })),
    ...summary.saturdays.map((event) => ({
      icon: CalendarCheck,
      color: theme.color.action.primary,
      text: texts.saturday(formatCardDay(event.startDate), saturdayWeekday(event)),
    })),
    ...summary.outside.map((lesson) => ({
      icon: Ban,
      color: theme.color.text.secondary,
      text: texts.outside(formatCardDay(lesson.date), timeRanges(lesson.timeSlots)),
    })),
  ];
  if (summary.lessons.length === 0) {
    return (
      <View style={styles.card} testID="leave-period-empty">
        <View style={styles.summaryHead}>
          <View style={[styles.circle, styles.emptyCircle]}>
            <CalendarX size={theme.size.icon.md} color={theme.color.text.secondary} />
          </View>
          <AppText variant="bodyStrong" style={styles.flex}>
            {otherName ? texts.emptyTitleOther(otherName) : texts.emptyTitleSelf}
          </AppText>
        </View>
        {notes.map((note) => (
          <Note key={note.text} {...note} />
        ))}
        <AppText variant="bodySm" tone="secondary">
          {texts.emptyText}
        </AppText>
      </View>
    );
  }
  return (
    <View style={styles.card} testID="leave-period-summary">
      <View style={styles.summaryHead}>
        <View style={styles.circle}>
          <CalendarDays size={theme.size.icon.md} color={theme.color.action.primary} />
        </View>
        <View style={styles.flex}>
          <AppText variant="bodyStrong">
            {otherName
              ? texts.summaryOther(otherName, summary.lessons.length, summary.days)
              : texts.summarySelf(summary.lessons.length, summary.days)}
          </AppText>
          <AppText variant="bodySm" tone="secondary">
            {texts.summaryRange(dayRange(summary.first!, summary.last!), summary.periods)}
          </AppText>
        </View>
      </View>
      {notes.length > 0 ? <View style={styles.divider} /> : null}
      {notes.map((note) => (
        <Note key={note.text} {...note} />
      ))}
    </View>
  );
}

function Note({ icon: Icon, color, text }: { icon: LucideIcon; color: string; text: string }) {
  return (
    <View style={styles.note}>
      <Icon size={18} color={color} />
      <AppText variant="bodySm" style={styles.flex}>
        {text}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  requester: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[2],
    padding: theme.space[3],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.bg.surfacePressed,
  },
  card: {
    gap: theme.space[3],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  summaryHead: { flexDirection: 'row', alignItems: 'center', gap: theme.space[3] },
  circle: {
    width: 40,
    height: 40,
    borderRadius: theme.radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: theme.color.action.primarySubtle,
  },
  emptyCircle: { backgroundColor: theme.color.bg.surfacePressed },
  divider: { height: 1, backgroundColor: theme.color.border.subtle },
  note: { flexDirection: 'row', alignItems: 'flex-start', gap: theme.space[2] },
  bone: { backgroundColor: theme.color.bg.surfacePressed },
  boneTexts: { gap: theme.space[2] },
  boneBar: {
    height: 14,
    borderRadius: theme.radius.sm,
    backgroundColor: theme.color.bg.surfacePressed,
  },
  boneWide: { width: '70%' },
  boneNarrow: { width: '45%' },
  boneFull: { width: '100%' },
});
