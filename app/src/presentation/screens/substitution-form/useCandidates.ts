import { useQuery } from '@tanstack/react-query';
import { useEffect } from 'react';

import type { DraftCheck } from '@/domain/models/substitution';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useSessionService } from '@/presentation/session/SessionContext';

export function useCandidates(
  check: DraftCheck | null,
  mode: 'SUBSTITUTE' | 'SWAP' = 'SUBSTITUTE',
) {
  const { substitutions } = useRepositories();
  const session = useSessionService();
  const query = useQuery({
    queryKey: ['candidates', mode, check],
    queryFn: () => substitutions.candidates(check!, mode),
    enabled: check !== null,
  });
  const failure = query.error;
  useEffect(() => {
    if (failure) session.handleApiError(failure);
  }, [failure, session]);
  return query;
}
