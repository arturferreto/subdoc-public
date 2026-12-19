import { ApiError, NetworkError } from '@/domain/errors';
import type { CalendarEvent } from '@/domain/models/academic';
import type {
  Candidate,
  DraftValidation,
  ScheduleOccurrence,
  Substitution,
  TimeSlotSnapshot,
} from '@/domain/models/substitution';
import type { YearMonth } from '@/domain/time/month-grid';
import type { DayAvailability } from '@/presentation/components';
import { formatDayMonth, formatShortDay } from '@/presentation/format/date-time';
import { byText } from '@/presentation/format/text-search';
import { messageForCode, t } from '@/presentation/i18n';

const texts = t.newSubstitution;

export interface Choice {
  value: string;
  label: string;
}

export type FormStep = 1 | 2 | 3 | 4;

export const SWAP_ENTRY = 'swap';

function unique(items: Choice[]): Choice[] {
  const seen = new Map(items.map((item) => [item.value, item]));
  return [...seen.values()].sort(byText((item) => item.label));
}

export function lessonChoices(
  occurrences: readonly ScheduleOccurrence[],
  courseId: string | null,
  classId: string | null,
): { courses: Choice[]; classes: Choice[]; subjects: Choice[] } {
  return {
    courses: unique(occurrences.map((o) => ({ value: o.courseId, label: o.courseName }))),
    classes: unique(
      occurrences
        .filter((o) => o.courseId === courseId)
        .map((o) => ({ value: o.classId, label: o.className })),
    ),
    subjects: unique(
      occurrences
        .filter((o) => o.classId === classId)
        .map((o) => ({ value: o.offeringId, label: o.subjectName })),
    ),
  };
}

export function slotsOn(
  occurrences: readonly ScheduleOccurrence[],
  offeringId: string,
  date: string,
): TimeSlotSnapshot[] {
  const slots = occurrences
    .filter((o) => o.offeringId === offeringId && o.date === date)
    .flatMap((o) => o.timeSlots);
  return [...new Map(slots.map((slot) => [slot.id, slot])).values()].sort((a, b) =>
    a.startTime.localeCompare(b.startTime),
  );
}

export function timeRanges(slots: readonly TimeSlotSnapshot[]): string {
  const ranges: { start: string; end: string }[] = [];
  for (const slot of [...slots].sort((a, b) => a.startTime.localeCompare(b.startTime))) {
    const last = ranges.at(-1);
    if (last && last.end === slot.startTime) last.end = slot.endTime;
    else ranges.push({ start: slot.startTime, end: slot.endTime });
  }
  return ranges.map((range) => `${range.start}–${range.end}`).join(', ');
}

export function weekdayOf(date: string): number {
  return new Date(`${date}T12:00:00Z`).getUTCDay();
}

export function addDaysTo(date: string, days: number): string {
  const day = new Date(`${date}T12:00:00Z`);
  day.setUTCDate(day.getUTCDate() + days);
  return day.toISOString().slice(0, 10);
}

function joinNames(names: readonly string[]): string {
  return names.length < 2
    ? (names[0] ?? '')
    : `${names.slice(0, -1).join(', ')} ${texts.and} ${names.at(-1)}`;
}

export function weekdaysText(occurrences: readonly ScheduleOccurrence[], offeringId: string) {
  const days = new Set(
    occurrences.filter((o) => o.offeringId === offeringId).map((o) => weekdayOf(o.date)),
  );
  const mondayFirst = [1, 2, 3, 4, 5, 6, 0].filter((day) => days.has(day));
  return joinNames(mondayFirst.map((day) => texts.weekdayNames[day]!));
}

function closingEvent(events: readonly CalendarEvent[], date: string) {
  return events.find(
    (event) =>
      event.isActive &&
      event.type !== 'SCHOOL_SATURDAY' &&
      event.startDate <= date &&
      date <= event.endDate,
  );
}

export function dateDayState(
  today: string,
  events: readonly CalendarEvent[],
): (date: string) => DayAvailability {
  return (date) => {
    if (date < today) return { kind: 'unavailable', reason: texts.dayPast };
    const closed = closingEvent(events, date);
    return closed && closed.type !== 'SCHOOL_SATURDAY'
      ? {
          kind: 'holiday',
          reason: texts.dayClosed(texts.closedType[closed.type], closed.description),
        }
      : { kind: 'available' };
  };
}

export function dateLegend(events: readonly CalendarEvent[], month: YearMonth): string[] {
  const prefix = `${month.year}-${String(month.month).padStart(2, '0')}`;
  return events
    .filter((event) => event.isActive)
    .filter((event) => event.startDate.slice(0, 7) <= prefix && prefix <= event.endDate.slice(0, 7))
    .sort((a, b) => a.startDate.localeCompare(b.startDate))
    .map((event) => {
      const day = formatDayMonth(event.startDate);
      if (event.type === 'SCHOOL_SATURDAY') {
        const follows = event.followsWeekday ? weekdayIndex[event.followsWeekday] : 1;
        return texts.legendSaturday(day, texts.weekdayNames[follows]!);
      }
      return texts.legendClosed(day, texts.closedType[event.type], event.description);
    });
}

const weekdayIndex = { MONDAY: 1, TUESDAY: 2, WEDNESDAY: 3, THURSDAY: 4, FRIDAY: 5 } as const;

export function closedDateMessage(
  date: string,
  today: string,
  events: readonly CalendarEvent[],
): string | null {
  if (date < today) return texts.pastDate;
  const closed = closingEvent(events, date);
  return closed && closed.type !== 'SCHOOL_SATURDAY'
    ? texts.closedDate(formatDayMonth(date), texts.closedType[closed.type], closed.description)
    : null;
}

export interface LessonCheck {
  lines: string[];
  slotIds: string[];
  openId?: string;
}

export function describeValidation(
  validation: DraftValidation,
  requesterName: string | null,
  date: string,
): LessonCheck | null {
  const conflicts = validation.conflicts.filter((conflict) => conflict.side !== 'SWAP');
  const rules = validation.fieldErrors.flatMap(({ code }) => {
    switch (code) {
      case 'DATE_IN_PAST':
        return [texts.pastDate];
      case 'NON_SCHOOL_DAY':
        return [texts.nonSchoolDay(date ? formatDayMonth(date) : '')];
      case 'LESSON_NOT_IN_REQUESTER_SCHEDULE':
        return [requesterName ? texts.notInScheduleOther(requesterName) : texts.notInScheduleSelf];
      case 'REQUESTER_NOT_ELIGIBLE':
        return [
          requesterName ? texts.requesterInactive(requesterName) : texts.requesterInactiveSelf,
        ];
      default:
        return [];
    }
  });
  const lines = [...conflicts.map((conflict) => conflictLine(conflict, requesterName)), ...rules];
  if (lines.length === 0) return null;
  const openId = text(
    conflicts.find((conflict) => conflict.conflicting_substitution_id)?.conflicting_substitution_id,
  );
  return {
    lines,
    slotIds: conflicts.map((conflict) => text(conflict.time_slot_id)).filter(Boolean),
    ...(openId ? { openId } : {}),
  };
}

export interface SaveProblem {
  lines: string[];
  hint: string;
  step: FormStep;
  action: string;
  field?: string;
  openId?: string;
  swapView?: 'teacher' | 'lesson';
}

const SUBSTITUTE_CODES = new Set([
  'REQUESTER_IS_SUBSTITUTE',
  'SUBSTITUTE_SCHEDULE_CONFLICT',
  'SUBSTITUTE_REGULAR_CLASS_CONFLICT',
]);

const text = (value: unknown) => (typeof value === 'string' ? value : '');

export function conflictLine(
  conflict: Record<string, unknown>,
  requesterName: string | null,
): string {
  const day = formatShortDay(text(conflict.date));
  const start = text(conflict.start_time);
  const end = text(conflict.end_time);
  const when = texts.when(day, start, end);
  switch (conflict.code) {
    case 'REQUESTER_SCHEDULE_CONFLICT':
      return requesterName
        ? texts.requesterBusyOther(requesterName, when)
        : texts.requesterBusySelf(when);
    case 'CLASS_SCHEDULE_CONFLICT':
      return texts.classBusy(text(conflict.class_name), when);
    case 'DUPLICATE_SUBSTITUTION':
      return texts.duplicate(
        text(conflict.teacher_name),
        text(conflict.class_name),
        day,
        start,
        end,
      );
    case 'REQUESTER_IS_SUBSTITUTE':
      return texts.requesterIsSubstitute;
    case 'SUBSTITUTE_SCHEDULE_CONFLICT':
      return texts.substituteBusy(text(conflict.teacher_name), when);
    case 'SUBSTITUTE_REGULAR_CLASS_CONFLICT':
      return texts.substituteHasClass(
        text(conflict.teacher_name),
        text(conflict.subject_name),
        text(conflict.class_name),
        when,
      );
    default:
      return messageForCode('SCHEDULE_CONFLICT');
  }
}

const overlap = (a: readonly TimeSlotSnapshot[], b: readonly TimeSlotSnapshot[]) =>
  a.some((x) => b.some((y) => x.startTime < y.endTime && y.startTime < x.endTime));

const firstStart = (lesson: ScheduleOccurrence) =>
  lesson.timeSlots.map((slot) => slot.startTime).sort()[0] ?? '';

export function swapLessons(
  occurrences: readonly ScheduleOccurrence[],
  original: { date: string; timeSlots: readonly TimeSlotSnapshot[] },
): ScheduleOccurrence[] {
  return occurrences
    .filter(
      (lesson) =>
        lesson.date > original.date ||
        (lesson.date === original.date && !overlap(lesson.timeSlots, original.timeSlots)),
    )
    .sort((a, b) => a.date.localeCompare(b.date) || firstStart(a).localeCompare(firstStart(b)));
}

function swapRuleLine(code: string, swapTeacher: string, count: number, swapDate: string) {
  switch (code) {
    case 'SWAP_DIFFERENT_CLASS':
      return texts.swapDifferentClass;
    case 'SWAP_TOO_MANY_TIME_SLOTS':
      return texts.swapTooManySlots(count);
    case 'SWAP_DATE_BEFORE_ORIGINAL':
      return texts.swapBeforeOriginal;
    case 'SWAP_OVERLAPS_ORIGINAL':
      return texts.swapOverlapsOriginal;
    case 'SWAP_LESSON_NOT_IN_SCHEDULE':
      return texts.swapNotInSchedule(swapTeacher);
    case 'SWAP_DATE_TOO_FAR':
      return texts.swapTooFar;
    case 'DATE_IN_PAST':
      return texts.pastDate;
    case 'NON_SCHOOL_DAY':
      return texts.nonSchoolDay(swapDate ? formatDayMonth(swapDate) : '');
    default:
      return null;
  }
}

export function swapProblemLines(
  conflicts: readonly Record<string, unknown>[],
  fieldErrors: readonly { field: string; code: string }[],
  swapTeacher: string,
  originalCount: number,
  requesterName: string | null,
  swapDate: string,
): string[] {
  const busy = conflicts
    .filter((conflict) => conflict.side === 'SWAP')
    .map((conflict) =>
      conflictLine({ ...conflict, teacher_name: requesterName ?? 'você' }, requesterName),
    );
  const rules = fieldErrors
    .filter((problem) => problem.field.startsWith('class_swap.'))
    .flatMap((problem) => swapRuleLine(problem.code, swapTeacher, originalCount, swapDate) ?? []);
  if (rules.length === 0 && busy.length === 1) {
    return [`${texts.swapSidePrefix} ${busy[0]!.replace(/^Você /, 'você ')}`];
  }
  const lines = [...busy, ...rules];
  if (lines.length === 0) return [];
  return [
    texts.swapSidePrefix,
    ...lines.map((line) => `• ${line.charAt(0).toUpperCase()}${line.slice(1)}`),
  ];
}

export function swapTeacherProblemLines(
  conflicts: readonly Record<string, unknown>[],
  fieldErrors: readonly { field: string; code: string }[],
  requesterName: string | null,
): string[] {
  return [
    ...conflicts
      .filter((conflict) => conflict.side !== 'SWAP' && SUBSTITUTE_CODES.has(text(conflict.code)))
      .map((conflict) => conflictLine(conflict, requesterName)),
    ...(fieldErrors.some((problem) => problem.code === 'SUBSTITUTE_NOT_ELIGIBLE')
      ? [messageForCode('SUBSTITUTE_NOT_ELIGIBLE')]
      : []),
  ];
}

export function swapSaveProblem(
  error: unknown,
  swapTeacher: string,
  originalCount: number,
  requesterName: string | null,
  swapDate: string,
): SaveProblem | null {
  if (!(error instanceof ApiError)) return null;
  if (error.code === 'SUBSTITUTE_NOT_ELIGIBLE') {
    return {
      lines: [messageForCode('SUBSTITUTE_NOT_ELIGIBLE')],
      hint: texts.nothingSaved,
      step: 3,
      swapView: 'teacher',
      action: texts.swapOtherTeacher,
    };
  }
  if (error.conflicts.some((conflict) => conflict.side !== 'SWAP')) return null;
  const lines = swapProblemLines(
    error.conflicts,
    error.fieldErrors,
    swapTeacher,
    originalCount,
    requesterName,
    swapDate,
  );
  return lines.length === 0
    ? null
    : {
        lines,
        hint: texts.nothingSaved,
        step: 3,
        swapView: 'lesson',
        action: texts.swapOtherLesson,
      };
}

type Marked = Pick<
  Substitution,
  | 'reviewReasonCode'
  | 'requesterId'
  | 'requesterName'
  | 'substituteId'
  | 'substituteName'
  | 'className'
  | 'date'
> &
  Partial<Pick<Substitution, 'reviewSide' | 'classSwap'>>;

export function reviewReason(s: Marked, meId: string): string | null {
  const requester = s.requesterId === meId ? null : s.requesterName;
  const substitute = s.substituteId === meId ? null : s.substituteName;
  const swap = s.reviewSide === 'SWAP' ? s.classSwap : null;
  const busy = swap ? requester : substitute;
  const hasBusy = swap ? true : s.substituteId !== null;
  switch (s.reviewReasonCode) {
    case 'SUBSTITUTE_REGULAR_CLASS_CONFLICT':
      return hasBusy ? t.review.hasClass(busy) : null;
    case 'SUBSTITUTE_SCHEDULE_CONFLICT':
      return hasBusy ? t.review.inSubstitution(busy) : null;
    case 'REQUESTER_SCHEDULE_CONFLICT':
      return t.review.inSubstitution(requester);
    case 'CLASS_SCHEDULE_CONFLICT':
      return t.review.classBusy(s.className);
    case 'DUPLICATE_SUBSTITUTION':
      return t.review.duplicate;
    case 'LESSON_NOT_IN_REQUESTER_SCHEDULE':
      return t.review.notInSchedule(requester);
    case 'SWAP_LESSON_NOT_IN_SCHEDULE':
      return s.classSwap
        ? t.review.swapNotInSchedule(
            s.classSwap.subjectName,
            formatShortDay(s.classSwap.date),
            substitute,
          )
        : null;
    case 'NON_SCHOOL_DAY':
      return t.review.nonSchoolDay(formatDayMonth(swap ? swap.date : s.date));
    case 'INACTIVE_REFERENCE':
      return t.review.inactive;
    case 'DEPENDENCY_LOST':
      return t.review.dependencyLost;
    default:
      return null;
  }
}

export function reviewStripText(s: Marked, meId: string): string {
  if (s.reviewReasonCode === 'PARTICIPANT_DEACTIVATED') {
    const day = s.reviewSide === 'SWAP' && s.classSwap ? s.classSwap.date : s.date;
    return t.review.participantDeactivated(formatDayMonth(day));
  }
  const reason = reviewReason(s, meId);
  return s.reviewSide === 'SWAP' ? t.review.swapStrip(reason) : t.review.strip(reason);
}

export function candidateReason(candidate: Candidate): string {
  const conflict = candidate.conflict;
  const start = text(conflict?.start_time);
  switch (conflict?.code) {
    case 'SUBSTITUTE_REGULAR_CLASS_CONFLICT':
      return texts.candidateBusyRegular(
        text(conflict.subject_name),
        text(conflict.class_name),
        start,
      );
    case 'SUBSTITUTE_SCHEDULE_CONFLICT':
      return texts.candidateBusySubstitution(start);
    default:
      return texts.candidateBusy;
  }
}

export function saveProblem(error: unknown, requesterName: string | null, date = ''): SaveProblem {
  const lesson = (lines: string[]): SaveProblem => ({
    lines,
    hint: `${texts.fixLesson} ${texts.nothingSaved}`,
    step: 1,
    action: texts.goToLesson,
  });
  if (error instanceof NetworkError) {
    return {
      lines: [texts.networkError],
      hint: texts.nothingSaved,
      step: 4,
      action: texts.tryAgain,
    };
  }
  const substituteProblem = (lines: string[]): SaveProblem => ({
    lines,
    hint: `${texts.pickAnotherSubstitute} ${texts.nothingSaved}`,
    step: 3,
    action: texts.goToSubstitute,
  });
  const apiError = error instanceof ApiError ? error : null;
  switch (apiError?.code) {
    case 'SCHEDULE_CONFLICT': {
      const onlySubstitute = apiError.conflicts.every((conflict) =>
        SUBSTITUTE_CODES.has(text(conflict.code)),
      );
      if (onlySubstitute && apiError.conflicts.length > 0) {
        return substituteProblem(apiError.conflicts.map((c) => conflictLine(c, requesterName)));
      }
      const duplicate = apiError.conflicts.find(
        (conflict) => conflict.code === 'DUPLICATE_SUBSTITUTION',
      );
      const openId = text(duplicate?.conflicting_substitution_id);
      return {
        ...lesson(apiError.conflicts.map((conflict) => conflictLine(conflict, requesterName))),
        ...(openId ? { openId } : {}),
      };
    }
    case 'SUBSTITUTE_NOT_ELIGIBLE':
      return substituteProblem([messageForCode('SUBSTITUTE_NOT_ELIGIBLE')]);
    case 'DATE_IN_PAST':
      return lesson([texts.pastDate]);
    case 'NON_SCHOOL_DAY':
      return lesson([texts.nonSchoolDay(date ? formatDayMonth(date) : '')]);
    case 'LESSON_NOT_IN_REQUESTER_SCHEDULE':
      return lesson([
        requesterName ? texts.notInScheduleOther(requesterName) : texts.notInScheduleSelf,
      ]);
    case 'REQUESTER_NOT_ELIGIBLE':
      return lesson([
        requesterName ? texts.requesterInactive(requesterName) : texts.requesterInactiveSelf,
      ]);
    case 'INACTIVE_REFERENCE':
      return lesson([messageForCode('INACTIVE_REFERENCE')]);
  }
  const fields = apiError?.fieldErrors ?? [];
  const justification = fields.find((problem) => problem.field === 'justification');
  if (justification) {
    const field =
      justification.code === 'MAX_LENGTH'
        ? texts.justificationTooLong
        : texts.justificationRequired;
    return {
      lines: [field],
      hint: texts.nothingSaved,
      step: 4,
      action: texts.goToJustification,
      field,
    };
  }
  if (fields.some((problem) => problem.code === 'ACTIVITY_DECLARATION_REQUIRED')) {
    return {
      lines: [messageForCode('VALIDATION_ERROR')],
      hint: texts.nothingSaved,
      step: 2,
      action: texts.goToMode,
    };
  }
  return {
    lines: [messageForCode(apiError?.code)],
    hint: texts.nothingSaved,
    step: 4,
    action: texts.tryAgain,
  };
}
