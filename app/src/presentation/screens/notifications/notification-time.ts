import { TZDate } from '@date-fns/tz';
import { format, isSameDay, subDays } from 'date-fns';

import { CAMPUS_TIME_ZONE } from '@/domain/time/local-date';
import { t } from '@/presentation/i18n';

export function formatNotificationTime(instant: Date, now: Date = new Date()): string {
  const minutes = Math.floor((now.getTime() - instant.getTime()) / 60_000);
  const zoned = new TZDate(instant.getTime(), CAMPUS_TIME_ZONE);
  const today = new TZDate(now.getTime(), CAMPUS_TIME_ZONE);
  if (minutes < 1) return t.push.now;
  if (minutes < 60) return t.notifications.minutesAgo(minutes);
  if (isSameDay(zoned, today)) return t.notifications.hoursAgo(Math.floor(minutes / 60));
  if (isSameDay(zoned, subDays(today, 1))) return t.notifications.yesterday;
  return format(zoned, zoned.getFullYear() === today.getFullYear() ? 'dd/MM' : 'dd/MM/yyyy');
}
