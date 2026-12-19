import { useInfiniteQuery } from '@tanstack/react-query';
import { useEffect } from 'react';

import type { HistoryPage } from '@/domain/models/substitution';
import type { SubstitutionFilters } from '@/domain/policies/substitution-filters';
import { useRepositories } from '@/presentation/session/RepositoriesContext';

export const historyKey = (filters: SubstitutionFilters) => ['history', filters] as const;

const AUTO_PAGES = 3;

export function useHistory(filters: SubstitutionFilters) {
  const { substitutions } = useRepositories();
  const query = useInfiniteQuery({
    queryKey: historyKey(filters),
    queryFn: ({ pageParam }) => substitutions.search(filters, pageParam),
    initialPageParam: null as string | null,
    getNextPageParam: (last: HistoryPage) => last.nextCursor,
    staleTime: Infinity,
  });
  const pages = query.data?.pages ?? [];
  let emptyRun = 0;
  while (emptyRun < pages.length && pages[pages.length - 1 - emptyRun]!.items.length === 0) {
    emptyRun += 1;
  }
  const autoNext =
    query.hasNextPage &&
    emptyRun > 0 &&
    emptyRun < AUTO_PAGES &&
    !query.isFetchingNextPage &&
    !query.isFetchNextPageError;
  const { fetchNextPage } = query;
  useEffect(() => {
    if (autoNext) void fetchNextPage();
  }, [autoNext, fetchNextPage]);

  return {
    query,
    items: pages.flatMap((page) => page.items),
    stalled: query.hasNextPage && emptyRun >= AUTO_PAGES,
  };
}
