import type { CalendarEvent } from '@/domain/models/academic';
import type { Substitution, TimeSlotSnapshot } from '@/domain/models/substitution';
import type { Week } from '@/domain/time/week';

export interface TimeRange {
  start: string;
  end: string;
}

export function mergeSlotRanges(slots: readonly TimeSlotSnapshot[]): TimeRange[] {
  const ranges: TimeRange[] = [];
  for (const slot of [...slots].sort((a, b) => a.startTime.localeCompare(b.startTime))) {
    const last = ranges[ranges.length - 1];
    if (last && last.end === slot.startTime) {
      last.end = slot.endTime;
    } else {
      ranges.push({ start: slot.startTime, end: slot.endTime });
    }
  }
  return ranges;
}

function startOf(substitution: Substitution): string {
  return substitution.timeSlots[0]?.startTime ?? '';
}

export interface WeekEntry {
  substitution: Substitution;
  swapDay: boolean;
}

export interface DayGroup {
  date: string;
  isToday: boolean;
  items: WeekEntry[];
}

function entryStart({ substitution, swapDay }: WeekEntry): string {
  return swapDay ? (substitution.classSwap?.timeSlots[0]?.startTime ?? '') : startOf(substitution);
}

export function groupByDay(items: readonly Substitution[], today: string, week: Week): DayGroup[] {
  const days = new Map<string, WeekEntry[]>();
  const add = (date: string, entry: WeekEntry) => {
    if (date >= week.start && date <= week.end) days.set(date, [...(days.get(date) ?? []), entry]);
  };
  for (const item of items) {
    if (item.status === 'CANCELLED') continue;
    add(item.date, { substitution: item, swapDay: false });
    if (item.classSwap) add(item.classSwap.date, { substitution: item, swapDay: true });
  }
  return [...days.keys()].sort().map((date) => ({
    date,
    isToday: date === today,
    items: days.get(date)!.sort((a, b) => entryStart(a).localeCompare(entryStart(b))),
  }));
}

const byStart = (a: Substitution, b: Substitution) =>
  a.date.localeCompare(b.date) || startOf(a).localeCompare(startOf(b));

export function awaitingMyResponse(items: readonly Substitution[], meId: string): Substitution[] {
  return items
    .filter((item) => item.status === 'WAITING_CONFIRMATION' && item.substituteId === meId)
    .sort(byStart);
}

export function needingMyReview(items: readonly Substitution[], meId: string): Substitution[] {
  return items
    .filter(
      (item) =>
        item.reviewRequired &&
        item.requesterId === meId &&
        item.status !== 'COMPLETED' &&
        item.status !== 'CANCELLED',
    )
    .sort(byStart);
}

export function weekEvents(events: readonly CalendarEvent[], week: Week): CalendarEvent[] {
  return events
    .filter((event) => event.isActive && event.startDate <= week.end && event.endDate >= week.start)
    .sort((a, b) => a.startDate.localeCompare(b.startDate));
}
