import { useEffect } from 'react';
import { AppState, type AppStateStatus } from 'react-native';

import type { SessionService } from '@/services/session';

export const SESSION_CHECK_INTERVAL_MS = 15 * 60 * 1000;

export function useForegroundSessionChecks(session: SessionService, enabled: boolean): void {
  useEffect(() => {
    if (!enabled) {
      return;
    }
    let timer: ReturnType<typeof setInterval> | null = null;
    const startTimer = () => {
      timer ??= setInterval(() => void session.refresh(), SESSION_CHECK_INTERVAL_MS);
    };
    const stopTimer = () => {
      if (timer) {
        clearInterval(timer);
        timer = null;
      }
    };

    let previous: AppStateStatus = AppState.currentState;
    if (previous === 'active') {
      startTimer();
    }
    const subscription = AppState.addEventListener('change', (next) => {
      if (next === 'active' && previous !== 'active') {
        void session.refresh();
        startTimer();
      } else if (next !== 'active') {
        stopTimer();
      }
      previous = next;
    });

    return () => {
      subscription.remove();
      stopTimer();
    };
  }, [session, enabled]);
}
