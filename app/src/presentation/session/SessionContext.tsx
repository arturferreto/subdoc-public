import { createContext, useContext, useSyncExternalStore, type ReactNode } from 'react';

import type { SessionService, SessionState } from '@/services/session';

const SessionContext = createContext<SessionService | null>(null);

export function SessionProvider({
  service,
  children,
}: {
  service: SessionService;
  children: ReactNode;
}) {
  return <SessionContext.Provider value={service}>{children}</SessionContext.Provider>;
}

export function useSessionService(): SessionService {
  const service = useContext(SessionContext);
  if (!service) {
    throw new Error('useSessionService must be used inside SessionProvider');
  }
  return service;
}

export function useSessionState(): SessionState {
  const service = useSessionService();
  return useSyncExternalStore(service.subscribe, service.getState);
}

export function useMe() {
  const state = useSessionState();
  return state.status === 'signedIn' ? state.me : null;
}
