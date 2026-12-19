import type { AcademicTerm } from '@/domain/models/academic';
import type { Dashboard, DashboardPeriod } from '@/domain/models/dashboard';

import { addDays } from './history-range';

export function daysIn(start: string, end: string): number {
  return Math.round((Date.parse(end) - Date.parse(start)) / 86_400_000) + 1;
}

export function defaultPeriod(terms: readonly AcademicTerm[]): DashboardPeriod {
  return terms.some((term) => term.isActive) ? 'SEMESTER' : 'MONTH';
}

export interface PeriodDates {
  dateFrom: string | null;
  dateTo: string | null;
}

export function neighborPeriod(
  period: DashboardPeriod,
  shown: Pick<Dashboard, 'periodStart' | 'periodEnd' | 'previousStart' | 'previousEnd'>,
  direction: -1 | 1,
  terms: readonly AcademicTerm[],
): PeriodDates | null {
  if (period === 'SEMESTER') {
    const sorted = terms
      .filter((term) => term.isActive)
      .sort((a, b) => a.startDate.localeCompare(b.startDate));
    const term =
      direction < 0
        ? sorted.filter((item) => item.endDate < shown.periodStart).at(-1)
        : sorted.find((item) => item.startDate > shown.periodEnd);
    return term ? { dateFrom: term.startDate, dateTo: null } : null;
  }
  if (period === 'CUSTOM') {
    if (direction < 0) return { dateFrom: shown.previousStart, dateTo: shown.previousEnd };
    const start = addDays(shown.periodEnd, 1);
    return {
      dateFrom: start,
      dateTo: addDays(start, daysIn(shown.periodStart, shown.periodEnd) - 1),
    };
  }
  return {
    dateFrom: direction < 0 ? shown.previousStart : addDays(shown.periodEnd, 1),
    dateTo: null,
  };
}
