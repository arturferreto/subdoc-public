import { TZDate } from '@date-fns/tz';
import { format, isSameDay } from 'date-fns';
import { ptBR } from 'date-fns/locale/pt-BR';

import { CAMPUS_TIME_ZONE } from '@/domain/time/local-date';

export function formatLastAccess(instant: Date, now: Date = new Date()): string {
  const zoned = new TZDate(instant.getTime(), CAMPUS_TIME_ZONE);
  const today = new TZDate(now.getTime(), CAMPUS_TIME_ZONE);
  const time = format(zoned, 'HH:mm');
  return isSameDay(zoned, today)
    ? `hoje, ${format(zoned, 'dd/MM')}, às ${time}`
    : `${format(zoned, 'dd/MM/yyyy')}, às ${time}`;
}

export function formatDateTime(instant: Date): string {
  return format(new TZDate(instant.getTime(), CAMPUS_TIME_ZONE), "dd/MM/yyyy 'às' HH:mm");
}

export function formatInstantDate(instant: Date): string {
  return format(new TZDate(instant.getTime(), CAMPUS_TIME_ZONE), 'dd/MM/yyyy');
}

export function formatInstantDay(instant: Date): string {
  return format(new TZDate(instant.getTime(), CAMPUS_TIME_ZONE), 'dd/MM');
}

function dayOf(date: string): Date {
  return new Date(`${date}T12:00:00Z`);
}

const SHORT_WEEKDAYS = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'] as const;

export function formatDateField(date: string): string {
  return `${SHORT_WEEKDAYS[dayOf(date).getUTCDay()]}, ${format(dayOf(date), 'dd/MM/yyyy')}`;
}

export function formatShortDay(date: string): string {
  return `${SHORT_WEEKDAYS[dayOf(date).getUTCDay()]!.toLowerCase()}, ${formatDayMonth(date)}`;
}

export function formatWeekdayDay(date: string): string {
  return `${SHORT_WEEKDAYS[dayOf(date).getUTCDay()]!.toLowerCase()} ${formatDayMonth(date)}`;
}

export function formatLongDate(date: string): string {
  return format(dayOf(date), 'EEEE, dd/MM/yyyy', { locale: ptBR });
}

export function formatOnDay(date: string): string {
  const day = dayOf(date);
  const weekday = format(day, 'EEEE', { locale: ptBR }).replace('-feira', '');
  const weekend = day.getUTCDay() === 0 || day.getUTCDay() === 6;
  return `${weekend ? 'no' : 'na'} ${weekday}, ${formatDayMonth(date)}`;
}

export function formatNumericDate(date: string): string {
  return format(dayOf(date), 'dd/MM/yyyy');
}

export function formatDayMonth(date: string): string {
  return format(dayOf(date), 'dd/MM');
}

export function formatMonthTitle(year: number, month: number): string {
  return format(new Date(Date.UTC(year, month - 1, 15, 12)), "MMMM 'de' yyyy", { locale: ptBR });
}

export function formatDaySpoken(date: string): string {
  return format(dayOf(date), "EEEE, d 'de' MMMM 'de' yyyy", { locale: ptBR });
}

export function formatCardDay(date: string): string {
  return `${SHORT_WEEKDAYS[dayOf(date).getUTCDay()]}, ${formatDayMonth(date)}`;
}

const SHORT_MONTHS = [
  'jan.',
  'fev.',
  'mar.',
  'abr.',
  'mai.',
  'jun.',
  'jul.',
  'ago.',
  'set.',
  'out.',
  'nov.',
  'dez.',
] as const;

export function formatSpanSpoken(start: string, end: string): string {
  const from = dayOf(start);
  const to = dayOf(end);
  const toText = format(to, "d 'de' MMMM", { locale: ptBR });
  if (start === end) return toText;
  const fromText =
    from.getUTCMonth() === to.getUTCMonth()
      ? String(from.getUTCDate())
      : format(from, "d 'de' MMMM", { locale: ptBR });
  return `de ${fromText} a ${toText}`;
}

export function formatWeekRange(start: string, end: string): string {
  const from = dayOf(start);
  const to = dayOf(end);
  const toText = `${to.getUTCDate()} ${SHORT_MONTHS[to.getUTCMonth()]}`;
  const fromText =
    from.getUTCMonth() === to.getUTCMonth()
      ? String(from.getUTCDate())
      : `${from.getUTCDate()} ${SHORT_MONTHS[from.getUTCMonth()]}`;
  return `${fromText} – ${toText} ${to.getUTCFullYear()}`;
}
