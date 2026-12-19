import { useQueryClient } from '@tanstack/react-query';
import { useCallback } from 'react';

import type { AchievementCode, Achievements } from '@/domain/models/achievement';
import { ACHIEVEMENTS_KEY } from '@/presentation/hooks/useAchievements';
import { useRepositories } from '@/presentation/session/RepositoriesContext';

const shownByUser = new Map<string, Set<string>>();
const NONE: ReadonlySet<string> = new Set();

export function shownThisRun(userId: string): ReadonlySet<string> {
  return shownByUser.get(userId) ?? NONE;
}

export function useCelebrate(userId: string) {
  const { achievements } = useRepositories();
  const queryClient = useQueryClient();
  return useCallback(
    (codes: AchievementCode[]) => {
      if (codes.length === 0) return;
      const shown = shownByUser.get(userId) ?? new Set<string>();
      codes.forEach((code) => shown.add(code));
      shownByUser.set(userId, shown);
      queryClient.setQueryData<Achievements>(
        ACHIEVEMENTS_KEY,
        (view) =>
          view && {
            ...view,
            achievements: view.achievements.map((item) =>
              codes.includes(item.code) ? { ...item, celebrated: true } : item,
            ),
          },
      );
      void achievements.celebrate(codes).catch(() => undefined);
    },
    [achievements, queryClient, userId],
  );
}
