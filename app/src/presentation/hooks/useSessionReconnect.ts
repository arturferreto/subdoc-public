import { useEffect, useRef } from 'react';

import type { SessionService, SessionState } from '@/services/session';

export function useSessionReconnect(
  session: SessionService,
  state: SessionState,
  online: boolean,
): void {
  const wasOnline = useRef(online);

  useEffect(() => {
    const cameBack = online && !wasOnline.current;
    wasOnline.current = online;
    if (!cameBack) {
      return;
    }
    if (state.status === 'signedIn' && state.offline) {
      void session.refresh();
    } else if (state.status === 'offline') {
      void session.retryCheck();
    }
  }, [online, session, state]);
}
