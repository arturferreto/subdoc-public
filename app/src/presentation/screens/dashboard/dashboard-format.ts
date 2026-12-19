import { format } from 'date-fns';
import { ptBR } from 'date-fns/locale/pt-BR';

import type { AcademicTerm } from '@/domain/models/academic';
import type { Dashboard, DashboardBucket, DashboardPeriod } from '@/domain/models/dashboard';
import { daysIn } from '@/domain/policies/dashboard-period';
import {
  formatDayMonth,
  formatMonthTitle,
  formatNumericDate,
} from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';

const texts = t.dashboard;
const MONTHS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez'];

const dayOf = (date: string) => new Date(`${date}T12:00:00Z`);
const monthName = (date: string) => format(dayOf(date), 'MMMM', { locale: ptBR });
const termOf = (terms: readonly AcademicTerm[], start: string, end: string) =>
  terms.find((term) => term.startDate === start && term.endDate === end);

type Shown = Pick<
  Dashboard,
  'periodStart' | 'periodEnd' | 'previousStart' | 'previousEnd' | 'inProgress' | 'termId'
>;

export function periodTitle(
  period: DashboardPeriod,
  shown: Shown,
  terms: readonly AcademicTerm[],
): string {
  const start = dayOf(shown.periodStart);
  switch (period) {
    case 'SEMESTER': {
      const term = terms.find((item) => item.id === shown.termId);
      return term ? texts.semesterTitle(term.semester, term.year) : texts.semester;
    }
    case 'MONTH':
      return formatMonthTitle(start.getUTCFullYear(), start.getUTCMonth() + 1);
    case 'YEAR':
      return String(start.getUTCFullYear());
    case 'WEEK':
      return texts.weekTitle(formatDayMonth(shown.periodStart));
    case 'CUSTOM':
      return `${formatDayMonth(shown.periodStart)} – ${formatNumericDate(shown.periodEnd)}`;
  }
}

export function periodSubtitle(period: DashboardPeriod, shown: Shown): string {
  const range =
    period === 'CUSTOM'
      ? texts.days(daysIn(shown.periodStart, shown.periodEnd))
      : `${formatDayMonth(shown.periodStart)} – ${formatDayMonth(shown.periodEnd)}`;
  return shown.inProgress ? `${range} · ${texts.inProgress}` : range;
}

export function previousLabel(
  period: DashboardPeriod,
  shown: Shown,
  terms: readonly AcademicTerm[],
): string {
  switch (period) {
    case 'SEMESTER': {
      const term = termOf(terms, shown.previousStart, shown.previousEnd);
      return term ? texts.semesterShort(term.semester) : texts.previousSemester;
    }
    case 'MONTH':
      return monthName(shown.previousStart);
    case 'YEAR':
      return shown.previousStart.slice(0, 4);
    case 'WEEK':
      return texts.previousWeek;
    case 'CUSTOM':
      return texts.previousRange;
  }
}

export function barLabel(bucket: DashboardBucket, start: string): string {
  return bucket === 'MONTH' ? MONTHS[dayOf(start).getUTCMonth()]! : formatDayMonth(start);
}

function listMonths(names: string[]): string {
  const joined =
    names.length > 1 ? `${names.slice(0, -1).join(', ')} e ${names.at(-1)}` : names[0]!;
  return joined.charAt(0).toUpperCase() + joined.slice(1);
}

export function footerNote(
  period: DashboardPeriod,
  shown: Shown & Pick<Dashboard, 'bucket' | 'series'>,
  today: string,
): string {
  const notes: string[] = [texts.cancelledNote];
  const start = dayOf(shown.periodStart).getUTCDay();
  const end = dayOf(shown.periodEnd).getUTCDay();
  if (period === 'MONTH' && (start !== 1 || end !== 0)) {
    notes.push(texts.partialWeeks(monthName(shown.periodStart)));
  }
  const future = shown.inProgress ? shown.series.filter((bar) => bar.start > today) : [];
  if (future.length > 0) {
    if (shown.bucket === 'MONTH') {
      notes.push(
        texts.futureMonths(
          listMonths(future.map((bar) => monthName(bar.start))),
          future.length > 1,
        ),
      );
    } else {
      notes.push(
        shown.bucket === 'WEEK'
          ? texts.futureWeeks(future.length)
          : texts.futureDays(future.length),
      );
    }
  }
  return notes.join(' ');
}
