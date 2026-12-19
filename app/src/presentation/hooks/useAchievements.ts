import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFocusEffect } from 'expo-router';
import { useCallback } from 'react';

import { useRepositories } from '@/presentation/session/RepositoriesContext';

export const ACHIEVEMENTS_KEY = ['achievements'] as const;

export function useAchievements() {
  const { achievements } = useRepositories();
  const queryClient = useQueryClient();
  const query = useQuery({
    queryKey: ACHIEVEMENTS_KEY,
    queryFn: () => achievements.read(),
    retry: 1,
  });

  useFocusEffect(
    useCallback(() => {
      if (queryClient.getQueryData(ACHIEVEMENTS_KEY) !== undefined) {
        void queryClient.invalidateQueries({ queryKey: ACHIEVEMENTS_KEY, exact: true });
      }
    }, [queryClient]),
  );

  return query;
}
