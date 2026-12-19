import type { CalendarEventType } from '@/domain/models/academic';

export type TimeError = 'required' | 'invalid' | 'not-before-end';
export type DateError =
  'required' | 'out-of-year' | 'end-before-start' | 'end-out-of-range' | 'not-saturday';

export function parseTime(text: string): string | null {
  const match = /^(\d{1,2}):?(\d{2})$/.exec(text.trim());
  if (!match) return null;
  const hours = Number(match[1]);
  const minutes = Number(match[2]);
  if (hours > 23 || minutes > 59) return null;
  return `${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')}`;
}

export function validateTimeRange(
  start: string,
  end: string,
): { start?: TimeError; end?: TimeError } {
  const errors: { start?: TimeError; end?: TimeError } = {};
  const from = parseTime(start);
  const to = parseTime(end);
  if (!start.trim()) errors.start = 'required';
  else if (!from) errors.start = 'invalid';
  if (!end.trim()) errors.end = 'required';
  else if (!to) errors.end = 'invalid';
  if (from && to && from >= to) errors.start = 'not-before-end';
  return errors;
}

export function validateOrder(text: string): 'required' | 'invalid' | null {
  const trimmed = text.trim();
  if (!trimmed) return 'required';
  return /^\d+$/.test(trimmed) && Number(trimmed) >= 1 ? null : 'invalid';
}

export function isSaturday(date: string): boolean {
  const [year, month, day] = date.split('-').map(Number);
  return new Date(Date.UTC(year!, month! - 1, day!)).getUTCDay() === 6;
}

function yearOf(date: string): number {
  return Number(date.slice(0, 4));
}

export function validateTermDates(
  start: string | null,
  end: string | null,
  year: number,
): { start?: DateError; end?: DateError } {
  const errors: { start?: DateError; end?: DateError } = {};
  if (!start) errors.start = 'required';
  else if (yearOf(start) !== year) errors.start = 'out-of-year';
  if (!end) errors.end = 'required';
  else if (yearOf(end) > year + 1) errors.end = 'out-of-year';
  else if (start && !errors.start && end < start) errors.end = 'end-before-start';
  return errors;
}

export function validateTermsOrder(firstEnd: string, secondStart: string): boolean {
  return firstEnd < secondStart;
}

export function validateEventDates(
  type: CalendarEventType,
  start: string | null,
  end: string | null,
  year: number,
): { start?: DateError; end?: DateError } {
  const errors: { start?: DateError; end?: DateError } = {};
  if (!start) errors.start = 'required';
  else if (yearOf(start) !== year) errors.start = 'out-of-year';
  else if (type === 'SCHOOL_SATURDAY' && !isSaturday(start)) errors.start = 'not-saturday';
  if (type === 'RECESS') {
    if (!end) errors.end = 'required';
    else if (start && end < start) errors.end = 'end-before-start';
    else if (start && yearOf(end) > yearOf(start) + 1) errors.end = 'end-out-of-range';
  }
  return errors;
}
