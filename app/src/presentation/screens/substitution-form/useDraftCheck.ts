import { useQuery } from '@tanstack/react-query';
import { useEffect } from 'react';

import type { DraftCheck } from '@/domain/models/substitution';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useSessionService } from '@/presentation/session/SessionContext';

export function useDraftCheck(check: DraftCheck | null) {
  const { substitutions } = useRepositories();
  const session = useSessionService();
  const query = useQuery({
    queryKey: ['validate', check],
    queryFn: () => substitutions.validate(check!),
    enabled: check !== null,
    retry: false,
  });
  const failure = query.error;
  useEffect(() => {
    if (failure) session.handleApiError(failure);
  }, [failure, session]);
  return query;
}
