import { useQueryClient } from '@tanstack/react-query';
import * as Haptics from 'expo-haptics';
import { useRouter, useSegments } from 'expo-router';
import { useEffect, useState, useSyncExternalStore } from 'react';
import { AppState } from 'react-native';

import { celebrationOf, type Celebration as Celebrated } from '@/domain/policies/achievements';
import { useAnyModalOpen } from '@/presentation/components/modal-presence';
import { ACHIEVEMENTS_KEY, useAchievements } from '@/presentation/hooks/useAchievements';
import { openingPush, pushesOpened, readPush, subscribeToPushOpened } from '@/services/push';

import { CelebrationSheet } from './CelebrationSheet';
import { shownThisRun, useCelebrate } from './useCelebrate';

export function Celebration({ meId }: { meId: string }) {
  const router = useRouter();
  const onTabs = useSegments()[0] === '(tabs)';
  const modalOpen = useAnyModalOpen();
  const queryClient = useQueryClient();
  const query = useAchievements();
  const celebrate = useCelebrate(meId);
  const opened = useSyncExternalStore(subscribeToPushOpened, pushesOpened);
  const [opening, setOpening] = useState(() => ({ id: 0, pushes: pushesOpened() }));
  const [startedByPush, setStartedByPush] = useState<boolean | null>(null);
  const [shownIn, setShownIn] = useState(-1);
  const [showing, setShowing] = useState<Celebrated | null>(null);

  useEffect(() => {
    let active = true;
    void openingPush()
      .then(
        (message) => Boolean(message && readPush(message, meId)),
        () => false,
      )
      .then((byPush) => {
        if (active) setStartedByPush(byPush);
      });
    return () => {
      active = false;
    };
  }, [meId]);

  useEffect(() => {
    let last = AppState.currentState;
    const subscription = AppState.addEventListener('change', (next) => {
      if (next === 'background') setOpening((current) => ({ ...current, pushes: pushesOpened() }));
      if (next === 'active' && last === 'background') {
        setOpening((current) => ({ ...current, id: current.id + 1 }));
        void queryClient.invalidateQueries({ queryKey: ACHIEVEMENTS_KEY, exact: true });
      }
      last = next;
    });
    return () => subscription.remove();
  }, [queryClient]);

  const pending = query.data ? celebrationOf(query.data, shownThisRun(meId)) : null;
  if (
    showing === null &&
    pending !== null &&
    startedByPush !== null &&
    !(startedByPush && opening.id === 0) &&
    opened === opening.pushes &&
    onTabs &&
    !modalOpen &&
    shownIn !== opening.id
  ) {
    setShowing(pending);
    setShownIn(opening.id);
  }

  useEffect(() => {
    if (!showing) return;
    celebrate(showing.items.map((item) => item.code));
    void Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success).catch(() => undefined);
  }, [showing, celebrate]);

  const close = () => setShowing(null);
  return (
    <CelebrationSheet
      celebration={showing}
      view={query.data}
      onClose={close}
      onSeeAll={() => {
        close();
        router.push('/achievements');
      }}
    />
  );
}
