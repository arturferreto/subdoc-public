import NetInfo from '@react-native-community/netinfo';
import { useSyncExternalStore } from 'react';

let online = true;
const listeners = new Set<() => void>();
let unsubscribeNetInfo: (() => void) | null = null;

function ensureListening(): void {
  unsubscribeNetInfo ??= NetInfo.addEventListener((state) => {
    const next = state.isConnected !== false && state.isInternetReachable !== false;
    if (next !== online) {
      online = next;
      listeners.forEach((listener) => listener());
    }
  });
}

function subscribe(listener: () => void): () => void {
  ensureListening();
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function useIsOnline(): boolean {
  return useSyncExternalStore(subscribe, () => online);
}
