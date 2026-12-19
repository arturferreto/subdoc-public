import { useCallback, useEffect, useState } from 'react';

import type { Substitution } from '@/domain/models/substitution';
import { useRepositories } from '@/presentation/session/RepositoriesContext';

export type WeekState =
  | { status: 'loading' }
  | { status: 'error'; code: string }
  | { status: 'ready'; items: Substitution[]; fromCache: boolean };

const LOADING: WeekState = { status: 'loading' };

export function useWeekSubstitutions(monday: string): { state: WeekState; retry: () => void } {
  const { substitutions } = useRepositories();
  const [result, setResult] = useState({ monday, state: LOADING });
  const [attempt, setAttempt] = useState(0);

  useEffect(
    () =>
      substitutions.watchWeek(monday, {
        onData: (items, fromCache) =>
          setResult({ monday, state: { status: 'ready', items, fromCache } }),
        onError: (code) => setResult({ monday, state: { status: 'error', code } }),
      }),
    [substitutions, monday, attempt],
  );

  const retry = useCallback(() => {
    setResult((current) => ({ ...current, state: LOADING }));
    setAttempt((value) => value + 1);
  }, []);
  return { state: result.monday === monday ? result.state : LOADING, retry };
}
