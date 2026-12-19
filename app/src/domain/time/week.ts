import { TZDate } from '@date-fns/tz';
import { addDays, format, startOfWeek } from 'date-fns';

import { CAMPUS_TIME_ZONE, type LocalDate } from './local-date';

export interface Week {
  start: LocalDate;
  end: LocalDate;
}

const MONDAY = 1;

function toLocalDate(date: Date): LocalDate {
  return format(date, 'yyyy-MM-dd') as LocalDate;
}

export function weekOf(instant: Date, timeZone: string = CAMPUS_TIME_ZONE): Week {
  const zoned = new TZDate(instant.getTime(), timeZone);
  const monday = startOfWeek(zoned, { weekStartsOn: MONDAY });
  return { start: toLocalDate(monday), end: toLocalDate(addDays(monday, 6)) };
}

export function addWeeks(week: Week, amount: number): Week {
  const monday = new TZDate(`${week.start}T12:00:00Z`, 'UTC');
  const target = addDays(monday, amount * 7);
  return { start: toLocalDate(target), end: toLocalDate(addDays(target, 6)) };
}

export function msUntilNextDay(instant: Date, timeZone: string = CAMPUS_TIME_ZONE): number {
  const zoned = new TZDate(instant.getTime(), timeZone);
  const elapsed =
    ((zoned.getHours() * 60 + zoned.getMinutes()) * 60 + zoned.getSeconds()) * 1000 +
    zoned.getMilliseconds();
  return 24 * 60 * 60 * 1000 - elapsed;
}
