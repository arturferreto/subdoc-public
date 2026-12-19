import type { CalendarEvent } from '@/domain/models/academic';
import { LEAVE_MAX_DAYS, type LeaveLesson, type LessonDecision } from '@/domain/models/leave';

const dayNumber = (date: string) => Date.parse(`${date}T12:00:00Z`) / 86_400_000;

export function leaveRangeProblem(
  from: string,
  to: string,
  today: string,
): 'past' | 'order' | 'tooLong' | null {
  if (from < today) return 'past';
  if (to < from) return 'order';
  return dayNumber(to) - dayNumber(from) + 1 > LEAVE_MAX_DAYS ? 'tooLong' : null;
}

const byTime = (a: LeaveLesson, b: LeaveLesson) =>
  a.date.localeCompare(b.date) ||
  (a.timeSlots[0]?.startTime ?? '').localeCompare(b.timeSlots[0]?.startTime ?? '');

export interface LeaveSummary {
  lessons: LeaveLesson[];
  outside: LeaveLesson[];
  days: number;
  periods: number;
  first: string | null;
  last: string | null;
  skipped: CalendarEvent[];
  saturdays: CalendarEvent[];
}

export function summarizeLeave(
  lessons: LeaveLesson[],
  events: CalendarEvent[],
  from: string,
  to: string,
): LeaveSummary {
  const sorted = [...lessons].sort(byTime);
  const taken = sorted.filter((lesson) => lesson.openSubstitutionId === null);
  const inPeriod = (event: CalendarEvent) =>
    event.isActive && event.startDate <= to && event.endDate >= from;
  return {
    lessons: taken,
    outside: sorted.filter((lesson) => lesson.openSubstitutionId !== null),
    days: new Set(taken.map((lesson) => lesson.date)).size,
    periods: taken.reduce((sum, lesson) => sum + lesson.timeSlots.length, 0),
    first: taken[0]?.date ?? null,
    last: taken.at(-1)?.date ?? null,
    skipped: events
      .filter((event) => event.type !== 'SCHOOL_SATURDAY' && inPeriod(event))
      .sort((a, b) => a.startDate.localeCompare(b.startDate)),
    saturdays: events
      .filter((event) => event.type === 'SCHOOL_SATURDAY' && inPeriod(event))
      .sort((a, b) => a.startDate.localeCompare(b.startDate)),
  };
}

export function lessonsByDay(lessons: LeaveLesson[]): { date: string; lessons: LeaveLesson[] }[] {
  const days: { date: string; lessons: LeaveLesson[] }[] = [];
  for (const lesson of [...lessons].sort(byTime)) {
    const day = days.at(-1);
    if (day?.date === lesson.date) day.lessons.push(lesson);
    else days.push({ date: lesson.date, lessons: [lesson] });
  }
  return days;
}

export function lessonKey(lesson: LeaveLesson): string {
  const slots = lesson.timeSlots.map((slot) => slot.id).sort();
  return `${lesson.date}|${lesson.offeringId}|${slots.join(',')}`;
}

export type LessonDecisions = Record<string, LessonDecision>;

export function missingDecisions(lessons: LeaveLesson[], decisions: LessonDecisions): number {
  return lessons.filter((lesson) => !decisions[lessonKey(lesson)]).length;
}

export function fillLater(lessons: LeaveLesson[], decisions: LessonDecisions): LessonDecisions {
  const filled = { ...decisions };
  for (const lesson of lessons) filled[lessonKey(lesson)] ??= { kind: 'later' };
  return filled;
}

export function swapDateAllowed(date: string, from: string, to: string): boolean {
  return date < from || date > to;
}
