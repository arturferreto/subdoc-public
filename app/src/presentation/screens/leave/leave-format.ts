import type { CalendarEvent } from '@/domain/models/academic';
import type { LeaveLesson, SubstituteCommitment } from '@/domain/models/leave';
import { formatCardDay, formatDayMonth } from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';
import { timeRanges } from '@/presentation/screens/substitution-form/substitution-form';

const texts = t.leave;

export function dayRange(first: string, last: string): string {
  if (first === last) return formatCardDay(first);
  return texts.dayRange(formatCardDay(first), formatCardDay(last).toLowerCase());
}

export function lessonHeadline(lesson: LeaveLesson): string {
  return `${timeRanges(lesson.timeSlots)} · ${texts.periods(lesson.timeSlots.length)}`;
}

export function lessonSubline(lesson: Pick<LeaveLesson, 'subjectName' | 'className'>): string {
  return `${lesson.subjectName} · ${lesson.className}`;
}

export function lessonLine(lesson: LeaveLesson): string {
  return `${formatCardDay(lesson.date)} · ${timeRanges(lesson.timeSlots)} · ${lesson.subjectName}`;
}

export function skippedLine(event: CalendarEvent): string {
  return texts.skipped(
    dayRange(event.startDate, event.endDate),
    texts.closedKind[event.type] ?? '',
    event.description,
  );
}

const weekdayIndex = { MONDAY: 1, TUESDAY: 2, WEDNESDAY: 3, THURSDAY: 4, FRIDAY: 5 } as const;

export function saturdayWeekday(event: CalendarEvent): string {
  const index = event.followsWeekday ? weekdayIndex[event.followsWeekday] : 1;
  return t.newSubstitution.weekdayNames[index] ?? '';
}

export function commitmentLine(commitment: SubstituteCommitment): string {
  return texts.commitment(
    `${formatCardDay(commitment.date)} · ${commitment.startTime}–${commitment.endTime} · ${
      commitment.subjectName
    } · ${commitment.className}`,
    commitment.teacherName,
  );
}

export function leaveSpan(from: string, to: string): string {
  return texts.dayRange(formatDayMonth(from), formatDayMonth(to));
}
