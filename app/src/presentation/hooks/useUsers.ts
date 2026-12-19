import { useCallback, useEffect, useState } from 'react';

import type { UserRepository } from '@/data/repositories/user-repository';
import type { ManagedUser } from '@/domain/models/user';

export type UsersState =
  | { status: 'loading' }
  | { status: 'error'; code: string }
  | { status: 'ready'; users: ManagedUser[]; fromCache: boolean };

export function useUsers(
  repository: UserRepository,
  enabled: boolean,
): { state: UsersState; retry: () => void } {
  const [state, setState] = useState<UsersState>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (!enabled) {
      return undefined;
    }
    return repository.watchAll({
      onData: (users, fromCache) => setState({ status: 'ready', users, fromCache }),
      onError: (code) => setState({ status: 'error', code }),
    });
  }, [repository, enabled, attempt]);

  const retry = useCallback(() => {
    setState({ status: 'loading' });
    setAttempt((value) => value + 1);
  }, []);
  return { state, retry };
}
