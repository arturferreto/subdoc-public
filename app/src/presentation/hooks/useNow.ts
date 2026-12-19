import { useEffect, useState } from 'react';
import { AppState } from 'react-native';

import { msUntilNextDay } from '@/domain/time/week';

export function useNow(deadline: Date | null = null): Date {
  const [now, setNow] = useState(() => new Date());
  const deadlineMs = deadline?.getTime() ?? null;

  useEffect(() => {
    const refresh = () => setNow(new Date());
    const subscription = AppState.addEventListener('change', (state) => {
      if (state === 'active') refresh();
    });
    const untilMidnight = msUntilNextDay(now) + 1000;
    const untilDeadline =
      deadlineMs !== null && deadlineMs > now.getTime()
        ? deadlineMs - now.getTime() + 1000
        : untilMidnight;
    const timer = setTimeout(refresh, Math.min(untilMidnight, untilDeadline));
    return () => {
      subscription.remove();
      clearTimeout(timer);
    };
  }, [now, deadlineMs]);

  return now;
}
