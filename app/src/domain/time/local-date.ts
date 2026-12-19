import { TZDate } from '@date-fns/tz';

export type LocalDate = `${number}-${number}-${number}`;

export const CAMPUS_TIME_ZONE = 'America/Sao_Paulo';

export function campusInstant(date: string, time: string): Date {
  const [year = 0, month = 1, day = 1] = date.split('-').map(Number);
  const [hours = 0, minutes = 0] = time.split(':').map(Number);
  return new Date(new TZDate(year, month - 1, day, hours, minutes, CAMPUS_TIME_ZONE).getTime());
}
