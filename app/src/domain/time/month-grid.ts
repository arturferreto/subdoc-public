import { TZDate } from '@date-fns/tz';
import { format } from 'date-fns';

import { CAMPUS_TIME_ZONE, type LocalDate } from './local-date';

export interface YearMonth {
  year: number;
  month: number;
}

export interface GridDay {
  date: LocalDate;
  inMonth: boolean;
}

function iso(date: Date): LocalDate {
  return `${date.getUTCFullYear()}-${String(date.getUTCMonth() + 1).padStart(2, '0')}-${String(
    date.getUTCDate(),
  ).padStart(2, '0')}` as LocalDate;
}

export function monthOf(date: string): YearMonth {
  return { year: Number(date.slice(0, 4)), month: Number(date.slice(5, 7)) };
}

export function addMonths({ year, month }: YearMonth, amount: number): YearMonth {
  const index = year * 12 + (month - 1) + amount;
  return { year: Math.floor(index / 12), month: (index % 12) + 1 };
}

export function monthGrid({ year, month }: YearMonth): GridDay[][] {
  const first = new Date(Date.UTC(year, month - 1, 1));
  const offset = (first.getUTCDay() + 6) % 7;
  const daysInMonth = new Date(Date.UTC(year, month, 0)).getUTCDate();
  const total = Math.ceil((offset + daysInMonth) / 7) * 7;
  const weeks: GridDay[][] = [];
  for (let index = 0; index < total; index += 1) {
    const date = new Date(Date.UTC(year, month - 1, 1 - offset + index));
    if (index % 7 === 0) weeks.push([]);
    weeks.at(-1)!.push({ date: iso(date), inMonth: date.getUTCMonth() === month - 1 });
  }
  return weeks;
}

export function todayIn(now: Date = new Date(), timeZone: string = CAMPUS_TIME_ZONE): LocalDate {
  return format(new TZDate(now.getTime(), timeZone), 'yyyy-MM-dd') as LocalDate;
}
