import { useCallback, useEffect, useState } from 'react';

import type { LiveListListener } from '@/data/repositories/live-list';

export type LiveListState<T> =
  | { status: 'loading' }
  | { status: 'error'; code: string }
  | { status: 'ready'; items: T[]; fromCache: boolean };

export interface LiveListSource<T> {
  watchAll(listener: LiveListListener<T>): () => void;
}

export function useLiveList<T>(
  source: LiveListSource<T>,
  enabled: boolean,
): { state: LiveListState<T>; retry: () => void } {
  const [state, setState] = useState<LiveListState<T>>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (!enabled) {
      return undefined;
    }
    return source.watchAll({
      onData: (items, fromCache) => setState({ status: 'ready', items, fromCache }),
      onError: (code) => setState({ status: 'error', code }),
    });
  }, [source, enabled, attempt]);

  const retry = useCallback(() => {
    setState({ status: 'loading' });
    setAttempt((value) => value + 1);
  }, []);
  return { state, retry };
}
