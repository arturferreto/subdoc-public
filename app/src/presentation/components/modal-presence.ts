import { useEffect, useSyncExternalStore } from 'react';

let open = 0;
const listeners = new Set<() => void>();
const emit = () => listeners.forEach((listener) => listener());

export function useModalPresence(visible: boolean): void {
  useEffect(() => {
    if (!visible) return undefined;
    open += 1;
    emit();
    return () => {
      open -= 1;
      emit();
    };
  }, [visible]);
}

export function useAnyModalOpen(): boolean {
  return useSyncExternalStore(
    (listener) => {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },
    () => open > 0,
  );
}
