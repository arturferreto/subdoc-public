import { useEffect, useState } from 'react';
import { AppState } from 'react-native';

import {
  dismissNotificationsOff,
  notificationsAllowed,
  notificationsOffDismissed,
} from '@/services/push';

export function useNotificationsAllowed(): boolean | null {
  const [allowed, setAllowed] = useState<boolean | null>(null);
  useEffect(() => {
    const check = () =>
      void Promise.resolve()
        .then(notificationsAllowed)
        .then(setAllowed, () => setAllowed(null));
    check();
    const subscription = AppState.addEventListener('change', (status) => {
      if (status === 'active') check();
    });
    return () => subscription.remove();
  }, []);
  return allowed;
}

export function useNotificationsOffStrip(): { shown: boolean; dismiss: () => void } {
  const allowed = useNotificationsAllowed();
  const [dismissed, setDismissed] = useState<boolean | null>(null);
  useEffect(() => {
    void notificationsOffDismissed().then(setDismissed, () => setDismissed(false));
  }, []);
  return {
    shown: allowed === false && dismissed === false,
    dismiss: () => {
      setDismissed(true);
      void dismissNotificationsOff();
    },
  };
}
