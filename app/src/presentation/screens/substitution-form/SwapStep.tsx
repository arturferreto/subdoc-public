import type { UseQueryResult } from '@tanstack/react-query';
import { Pressable, StyleSheet } from 'react-native';

import type { Candidate, ScheduleOccurrence } from '@/domain/models/substitution';
import { AppText, Banner, StateBlock } from '@/presentation/components';
import { formatCardDay, formatDayMonth } from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';
import {
  SwapSummary,
  type SwapSummarySource,
} from '@/presentation/screens/substitution-detail/SwapSummary';
import { theme } from '@/presentation/theme';

import { CandidatePicker } from './candidates';
import { LessonOption, SlotChips } from './parts';
import { addDaysTo, timeRanges } from './substitution-form';

const texts = t.newSubstitution;
const firstName = (name: string) => name.split(' ')[0] ?? name;
const keyOf = (lesson: ScheduleOccurrence) =>
  `${lesson.date}-${lesson.offeringId}-${lesson.timeSlots[0]?.id ?? ''}`;

export function SwapTeacherView({
  className,
  candidates,
  online,
  selectedId,
  onSelect,
  onBack,
}: {
  className: string;
  candidates: UseQueryResult<Candidate[]>;
  online: boolean;
  selectedId: string | null;
  onSelect: (candidate: Candidate) => void;
  onBack: () => void;
}) {
  return (
    <>
      <AppText variant="titleMd" accessibilityRole="header">
        {texts.swapTeacherTitle}
      </AppText>
      <CandidatePicker
        candidates={candidates}
        online={online}
        selectedId={selectedId}
        onSelect={onSelect}
        help={texts.swapTeacherHelp(className)}
        empty={
          <StateBlock
            kind="empty"
            title={texts.swapNoTeachersTitle(className)}
            description={texts.swapNoTeachersText}
            actionLabel={texts.back}
            onAction={onBack}
          />
        }
      />
    </>
  );
}

export function SwapLessonView({
  teacherName,
  className,
  originalDate,
  originalCount,
  lessons,
  options,
  chosen,
  slotIds,
  problems,
  teacherProblems,
  onPick,
  onToggle,
  onOtherLesson,
  onOtherTeacher,
  empty,
}: {
  teacherName: string;
  className: string;
  originalDate: string;
  originalCount: number;
  lessons: UseQueryResult<ScheduleOccurrence[]>;
  options: readonly ScheduleOccurrence[];
  chosen: ScheduleOccurrence | null;
  slotIds: readonly string[];
  problems: readonly string[];
  teacherProblems: readonly string[];
  onPick: (lesson: ScheduleOccurrence) => void;
  onToggle: (slotId: string) => void;
  onOtherLesson: () => void;
  onOtherTeacher: () => void;
  empty?: { title: string; description: string };
}) {
  const first = firstName(teacherName);
  const title = (
    <AppText variant="titleMd" accessibilityRole="header">
      {texts.swapLessonTitle(first)}
    </AppText>
  );
  if (lessons.isPending) {
    return (
      <>
        {title}
        <AppText variant="bodySm" tone="secondary" accessibilityLiveRegion="polite">
          {t.states.loading}
        </AppText>
      </>
    );
  }
  if (lessons.isError) {
    return (
      <>
        {title}
        <Banner
          kind="error"
          text={texts.swapLessonsError}
          action={{ label: t.states.retry, onPress: () => void lessons.refetch() }}
        />
      </>
    );
  }
  if (options.length === 0) {
    return (
      <>
        {title}
        <StateBlock
          kind="empty"
          title={
            empty?.title ??
            texts.swapNoLessonsTitle(teacherName, className, formatDayMonth(originalDate))
          }
          description={empty?.description ?? texts.swapNoLessonsText}
          actionLabel={texts.swapOtherTeacher}
          onAction={onOtherTeacher}
        />
      </>
    );
  }
  return (
    <>
      {title}
      <AppText variant="bodySm" tone="secondary">
        {texts.swapLessonRange(
          first,
          className,
          formatDayMonth(originalDate),
          formatDayMonth(addDaysTo(originalDate, 27)),
        )}
      </AppText>
      {options.map((lesson) => {
        const key = keyOf(lesson);
        return (
          <LessonOption
            key={key}
            testID={`swap-lesson-${key}`}
            title={`${formatCardDay(lesson.date)} · ${timeRanges(lesson.timeSlots)}`}
            detail={texts.swapLessonMeta(
              lesson.subjectName,
              t.detail.swapPeriods(lesson.timeSlots.length),
              lesson.date === originalDate,
            )}
            selected={chosen !== null && keyOf(chosen) === key}
            onPress={() => onPick(lesson)}
          />
        );
      })}
      {chosen ? (
        <>
          <AppText variant="labelMd">{texts.swapSlotsTitle}</AppText>
          {chosen.timeSlots.length > originalCount ? (
            <>
              <AppText variant="bodySm" style={styles.error}>
                {texts.swapTooMany(originalCount)}
              </AppText>
              <AppText variant="bodySm" tone="secondary">
                {texts.swapTooManyHelp}
              </AppText>
            </>
          ) : null}
          <SlotChips slots={chosen.timeSlots} selected={slotIds} onToggle={onToggle} />
        </>
      ) : null}
      {problems.length > 0 ? (
        <Banner
          kind="error"
          text={problems.join('\n')}
          action={{ label: texts.swapOtherLesson, onPress: onOtherLesson }}
        />
      ) : null}
      {teacherProblems.length > 0 ? (
        <Banner
          kind="error"
          text={teacherProblems.join('\n')}
          action={{ label: texts.swapOtherTeacher, onPress: onOtherTeacher }}
        />
      ) : null}
      <AppText variant="bodySm" tone="tertiary">
        {texts.swapCalendarNote}
      </AppText>
    </>
  );
}

export function SwapCheckView({
  source,
  meId,
  onChangeLesson,
}: {
  source: SwapSummarySource;
  meId: string;
  onChangeLesson: () => void;
}) {
  return (
    <>
      <AppText variant="titleMd" accessibilityRole="header">
        {texts.swapSummaryTitle}
      </AppText>
      <SwapSummary substitution={source} meId={meId} />
      <Pressable
        testID="swap-change-lesson"
        accessibilityRole="button"
        onPress={onChangeLesson}
        hitSlop={12}
        style={styles.link}
      >
        <AppText variant="labelMd" tone="link" style={styles.underline}>
          {texts.swapChangeLesson}
        </AppText>
      </Pressable>
    </>
  );
}

const styles = StyleSheet.create({
  error: { color: theme.color.feedback.error.fg },
  link: { alignSelf: 'flex-start' },
  underline: { textDecorationLine: 'underline' },
});
