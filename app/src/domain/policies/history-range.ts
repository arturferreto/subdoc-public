import type { AcademicTerm } from '@/domain/models/academic';
import { weekOf } from '@/domain/time/week';

export interface DateRange {
  dateFrom: string;
  dateTo: string;
}

export type RangeShortcut = 'week' | 'month' | 'semester' | 'last30';

export function addDays(date: string, days: number): string {
  const day = new Date(`${date}T12:00:00Z`);
  day.setUTCDate(day.getUTCDate() + days);
  return day.toISOString().slice(0, 10);
}

export function last30Days(today: string): DateRange {
  return { dateFrom: addDays(today, -30), dateTo: today };
}

export function semesterToDate(today: string, terms: readonly AcademicTerm[]): DateRange {
  const began = terms
    .filter((term) => term.isActive && term.startDate <= today)
    .sort((a, b) => a.startDate.localeCompare(b.startDate))
    .at(-1);
  return began ? { dateFrom: began.startDate, dateTo: today } : last30Days(today);
}

export function shortcutRange(
  shortcut: RangeShortcut,
  today: string,
  terms: readonly AcademicTerm[],
): DateRange | null {
  switch (shortcut) {
    case 'week': {
      const week = weekOf(new Date(`${today}T12:00:00Z`));
      return { dateFrom: week.start, dateTo: week.end };
    }
    case 'month': {
      const [year, month] = today.split('-').map(Number) as [number, number];
      const last = new Date(Date.UTC(year, month, 0)).getUTCDate();
      const prefix = today.slice(0, 7);
      return { dateFrom: `${prefix}-01`, dateTo: `${prefix}-${String(last).padStart(2, '0')}` };
    }
    case 'semester': {
      const term = terms.find(
        (item) => item.isActive && item.startDate <= today && today <= item.endDate,
      );
      return term ? { dateFrom: term.startDate, dateTo: term.endDate } : null;
    }
    case 'last30':
      return last30Days(today);
  }
}
