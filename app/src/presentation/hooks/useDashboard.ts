import { keepPreviousData, useQuery } from '@tanstack/react-query';

import type { DashboardQuery } from '@/data/repositories/dashboard-repository';
import { useRepositories } from '@/presentation/session/RepositoriesContext';

export interface SwapCounts {
  current: number;
  previous: number;
}

export function useDashboard(query: DashboardQuery | null) {
  const { dashboard } = useRepositories();
  const main = useQuery({
    queryKey: ['dashboard', query],
    queryFn: () => dashboard.read(query!),
    enabled: query !== null,
    placeholderData: keepPreviousData,
  });
  const swaps: SwapCounts | null = main.data
    ? { current: main.data.classSwapCount, previous: main.data.previousClassSwapCount }
    : null;
  const retry = () => void main.refetch();
  return { main, swaps, retry };
}
