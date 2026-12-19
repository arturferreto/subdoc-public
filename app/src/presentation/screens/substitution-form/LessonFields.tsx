import { useQuery } from '@tanstack/react-query';
import { useEffect } from 'react';
import { StyleSheet, View } from 'react-native';

import type { ScheduleOccurrence, Substitution } from '@/domain/models/substitution';
import { monthOf, todayIn } from '@/domain/time/month-grid';
import {
  AppText,
  Banner,
  DateField,
  FilterChips,
  SelectField,
  TextField,
} from '@/presentation/components';
import { formatDateField } from '@/presentation/format/date-time';
import { useLiveList } from '@/presentation/hooks/useLiveList';
import { t } from '@/presentation/i18n';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';

import { ConflictPanel } from './candidates';
import { SlotChips } from './parts';
import {
  addDaysTo,
  closedDateMessage,
  dateDayState,
  dateLegend,
  lessonChoices,
  slotsOn,
  weekdayOf,
  weekdaysText,
  type Choice,
  type LessonCheck,
} from './substitution-form';

const texts = t.newSubstitution;

const WINDOW_DAYS = 27;

const WEEKDAY_KEYS = [
  'SUNDAY',
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
] as const;

export interface LessonDraft {
  courseId: string | null;
  classId: string | null;
  offeringId: string | null;
  date: string | null;
  slotIds: string[] | null;
}

export const EMPTY_LESSON: LessonDraft = {
  courseId: null,
  classId: null,
  offeringId: null,
  date: null,
  slotIds: null,
};

const only = (choices: readonly Choice[]) => (choices.length === 1 ? choices[0]!.value : null);
export const labelOf = (choices: readonly Choice[], value: string | null) =>
  choices.find((choice) => choice.value === value)?.label ?? null;

export interface LessonModelArgs {
  requesterId: string | null;
  otherName: string | null;
  draft: LessonDraft;
  current?: ScheduleOccurrence | null;
}

export function useLessonModel({ requesterId, otherName, draft, current = null }: LessonModelArgs) {
  const { substitutions, calendarEvents } = useRepositories();
  const session = useSessionService();
  const events = useLiveList(calendarEvents, true);
  const eventItems = events.state.status === 'ready' ? events.state.items : [];
  const today = todayIn();
  const windowEnd = addDaysTo(today, WINDOW_DAYS);
  const extra = current ? [current] : [];
  const keepsCurrent = current !== null && draft.date === current.date;

  const lessons = useQuery({
    queryKey: ['schedule-occurrences', requesterId, today, windowEnd],
    queryFn: () => substitutions.occurrences(requesterId!, today, windowEnd),
    enabled: requesterId !== null,
  });
  const inWindow = draft.date !== null && draft.date >= today && draft.date <= windowEnd;
  const closedMessage =
    draft.date && !keepsCurrent ? closedDateMessage(draft.date, today, eventItems) : null;
  const farDayEnabled =
    requesterId !== null && draft.date !== null && !inWindow && !closedMessage && !keepsCurrent;
  const farDay = useQuery({
    queryKey: ['schedule-occurrences', requesterId, draft.date, draft.date],
    queryFn: () => substitutions.occurrences(requesterId!, draft.date!, draft.date!),
    enabled: farDayEnabled,
  });
  const failure = lessons.error ?? farDay.error;
  useEffect(() => {
    if (failure) session.handleApiError(failure);
  }, [failure, session]);

  const own = lessons.data ?? [];
  const occurrences = [...own, ...extra];
  const dayData = (inWindow ? lessons.data : farDay.data) ?? (keepsCurrent ? [] : undefined);
  const dayPending = inWindow ? lessons.isPending : farDayEnabled && farDay.isPending;
  const courses = lessonChoices(occurrences, null, null).courses;
  const courseId = draft.courseId ?? only(courses);
  const classes = lessonChoices(occurrences, courseId, null).classes;
  const classId = draft.classId ?? only(classes);
  const subjects = lessonChoices(occurrences, courseId, classId).subjects;
  const offeringId = draft.offeringId ?? only(subjects);
  const lesson = occurrences.find((o) => o.offeringId === offeringId) ?? null;
  const slots =
    offeringId && draft.date && dayData
      ? slotsOn([...dayData, ...extra], offeringId, draft.date)
      : [];
  const slotIds = (draft.slotIds ?? (slots.length === 1 ? [slots[0]!.id] : [])).filter((id) =>
    slots.some((slot) => slot.id === id),
  );
  const days = offeringId ? weekdaysText(own, offeringId) : '';
  const noLesson =
    lesson && draft.date && dayData && slots.length === 0
      ? (() => {
          const onDay = t.timetable.weekdayPlural[WEEKDAY_KEYS[weekdayOf(draft.date)]!];
          return otherName
            ? texts.noLessonOther(otherName, lesson.subjectName, lesson.className, onDay, days)
            : texts.noLessonSelf(lesson.subjectName, lesson.className, onDay, days);
        })()
      : null;
  const dateError = closedMessage ?? noLesson;
  const ready =
    requesterId !== null &&
    offeringId !== null &&
    draft.date !== null &&
    !dateError &&
    slotIds.length > 0;

  return {
    today,
    eventItems,
    lessons,
    farDay,
    inWindow,
    own,
    courses,
    courseId,
    classes,
    classId,
    subjects,
    offeringId,
    lesson,
    slots,
    slotIds,
    chosen: slots.filter((slot) => slotIds.includes(slot.id)),
    days,
    dateError,
    dayPending,
    ready,
  };
}

export type LessonModel = ReturnType<typeof useLessonModel>;

export function LockedLessonFields({
  lesson,
  helper,
  action,
}: {
  lesson: Pick<Substitution, 'courseName' | 'className' | 'subjectName' | 'date' | 'timeSlots'>;
  helper: string;
  action: { label: string; onPress: () => void };
}) {
  const locked = { locked: true, helper, action };
  return (
    <>
      <TextField {...locked} testID="course" label={texts.courseLabel} value={lesson.courseName} />
      <TextField {...locked} testID="class" label={texts.classLabel} value={lesson.className} />
      <TextField
        {...locked}
        testID="subject"
        label={texts.subjectLabel}
        value={lesson.subjectName}
      />
      <TextField
        {...locked}
        testID="date"
        label={texts.dateLabel}
        value={formatDateField(lesson.date)}
      />
      <View style={styles.group}>
        <AppText variant="labelMd">{texts.periodsLabel}</AppText>
        <SlotChips
          slots={lesson.timeSlots}
          selected={lesson.timeSlots.map((slot) => slot.id)}
          onToggle={() => undefined}
          disabled
        />
      </View>
    </>
  );
}

export function LessonFields({
  model,
  draft,
  change,
  otherName,
  shortcuts,
  disabled = false,
  check = null,
  onOpenRecord,
  dateHelper = null,
}: {
  model: LessonModel;
  draft: LessonDraft;
  change: (patch: Partial<LessonDraft>) => void;
  otherName: string | null;
  shortcuts: boolean;
  disabled?: boolean;
  check?: LessonCheck | null;
  onOpenRecord?: (id: string) => void;
  dateHelper?: string | null;
}) {
  const { lesson, days, today, eventItems } = model;
  const loading = !disabled && model.lessons.isPending;
  const sheet = {
    today,
    texts: t.calendarSheet,
    placeholder: t.calendarSheet.placeholder,
    dayState: dateDayState(today, eventItems),
    legend: (month: { year: number; month: number }) => dateLegend(eventItems, month),
  };

  return (
    <>
      {model.lessons.isError ? (
        <Banner
          kind="error"
          text={t.states.errorTitle}
          action={{ label: t.states.retry, onPress: () => void model.lessons.refetch() }}
        />
      ) : null}
      <SelectField
        testID="course"
        label={texts.courseLabel}
        value={model.courseId}
        valueLabel={labelOf(model.courses, model.courseId)}
        placeholder={loading ? t.states.loading : texts.coursePlaceholder}
        options={model.courses}
        onChange={(id) => change({ courseId: id, classId: null, offeringId: null, slotIds: null })}
        disabled={disabled || loading}
        closeLabel={texts.close}
        emptyText={texts.noOptions}
      />
      <SelectField
        testID="class"
        label={texts.classLabel}
        value={model.classId}
        valueLabel={labelOf(model.classes, model.classId)}
        placeholder={texts.classPlaceholder}
        helper={model.courseId ? null : texts.pickCourseFirst}
        options={model.classes}
        onChange={(id) => change({ classId: id, offeringId: null, slotIds: null })}
        disabled={!model.courseId}
        closeLabel={texts.close}
        emptyText={texts.noOptions}
      />
      <SelectField
        testID="subject"
        label={texts.subjectLabel}
        value={model.offeringId}
        valueLabel={labelOf(model.subjects, model.offeringId)}
        placeholder={texts.subjectPlaceholder}
        helper={otherName ? texts.subjectHelpOther : texts.subjectHelpSelf}
        options={model.subjects}
        onChange={(id) => change({ offeringId: id, slotIds: null })}
        disabled={!model.classId}
        closeLabel={texts.close}
        emptyText={texts.noOptions}
      />
      <DateField
        {...sheet}
        testID="date"
        label={texts.dateLabel}
        value={draft.date}
        initialMonth={monthOf(draft.date ?? today)}
        onChange={(date) => change({ date, slotIds: null })}
        error={model.dateError}
        helper={
          dateHelper ??
          (lesson && days
            ? otherName
              ? texts.daysOther(lesson.subjectName, otherName, lesson.className, days)
              : texts.daysSelf(lesson.subjectName, lesson.className, days)
            : null)
        }
      />
      {shortcuts ? (
        <FilterChips
          label={texts.dateLabel}
          options={[
            { value: today, label: texts.today },
            { value: addDaysTo(today, 1), label: texts.tomorrow },
          ]}
          value={draft.date ?? ''}
          onChange={(date) => change({ date, slotIds: null })}
        />
      ) : null}
      <View style={styles.group}>
        <AppText variant="labelMd">{texts.periodsLabel}</AppText>
        {model.slots.length > 0 ? (
          <>
            {check ? (
              <ConflictPanel
                lines={check.lines}
                openId={check.openId}
                onOpen={(id) => onOpenRecord?.(id)}
                onChangeSlots={() => change({ slotIds: [] })}
              />
            ) : null}
            <SlotChips
              conflictIds={check?.slotIds}
              slots={model.slots}
              selected={model.slotIds}
              onToggle={(id) =>
                change({
                  slotIds: model.slotIds.includes(id)
                    ? model.slotIds.filter((item) => item !== id)
                    : [...model.slotIds, id],
                })
              }
            />
            {lesson ? (
              <AppText variant="bodySm" tone="secondary">
                {otherName
                  ? texts.periodsHintOther(otherName, lesson.subjectName, lesson.className)
                  : texts.periodsHintSelf(lesson.subjectName, lesson.className)}
              </AppText>
            ) : null}
          </>
        ) : model.farDay.isError && !model.inWindow ? (
          <Banner
            kind="error"
            text={texts.periodsError}
            action={{ label: t.states.retry, onPress: () => void model.farDay.refetch() }}
          />
        ) : (
          <AppText variant="bodySm" tone="secondary">
            {model.offeringId && draft.date && !model.dateError && model.dayPending
              ? t.states.loading
              : texts.periodsPick}
          </AppText>
        )}
      </View>
    </>
  );
}

const styles = StyleSheet.create({
  group: { gap: theme.space[2] },
});
