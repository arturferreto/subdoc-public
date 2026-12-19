import { useEffect, useState } from 'react';

import type { Substitution } from '@/domain/models/substitution';
import { useRepositories } from '@/presentation/session/RepositoriesContext';

export type SubstitutionState =
  | { status: 'loading' }
  | { status: 'error'; code: string }
  | { status: 'ready'; substitution: Substitution | null };

export function useSubstitution(id: string) {
  const { substitutions } = useRepositories();
  const [state, setState] = useState<SubstitutionState>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);
  useEffect(
    () =>
      substitutions.watch(id, {
        onData: (substitution) => setState({ status: 'ready', substitution }),
        onError: (code) => setState({ status: 'error', code }),
      }),
    [substitutions, id, attempt],
  );
  return {
    state,
    retry: () => {
      setState({ status: 'loading' });
      setAttempt((value) => value + 1);
    },
  };
}
