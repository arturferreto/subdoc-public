import { useEffect, useState } from 'react';

import type { Substitution } from '@/domain/models/substitution';
import { useRepositories } from '@/presentation/session/RepositoriesContext';

export type LeaveLessonsState =
  | { status: 'loading' }
  | { status: 'error'; code: string }
  | { status: 'ready'; lessons: Substitution[] };

const byTime = (a: Substitution, b: Substitution) =>
  a.date.localeCompare(b.date) ||
  (a.timeSlots[0]?.startTime ?? '').localeCompare(b.timeSlots[0]?.startTime ?? '');

export function useLeaveLessons(leaveId: string | null) {
  const { substitutions } = useRepositories();
  const [state, setState] = useState<LeaveLessonsState>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    if (!leaveId) return;
    return substitutions.watchLeave(leaveId, {
      onData: (lessons) => setState({ status: 'ready', lessons: [...lessons].sort(byTime) }),
      onError: (code) => setState({ status: 'error', code }),
    });
  }, [substitutions, leaveId, attempt]);
  return {
    state,
    retry: () => {
      setState({ status: 'loading' });
      setAttempt((value) => value + 1);
    },
  };
}
