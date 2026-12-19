import { useEffect, useState } from 'react';

import type { Substitution } from '@/domain/models/substitution';
import { awaitingMyResponse, needingMyReview } from '@/domain/policies/week-agenda';
import { useRepositories } from '@/presentation/session/RepositoriesContext';

export function useActionStrips(meId: string): {
  awaiting: Substitution[];
  toReview: Substitution[];
} {
  const { substitutions } = useRepositories();
  const [awaiting, setAwaiting] = useState<Substitution[]>([]);
  const [toReview, setToReview] = useState<Substitution[]>([]);

  useEffect(() => {
    if (!meId) return undefined;
    const stopAwaiting = substitutions.watchAwaiting(meId, {
      onData: (items) => setAwaiting(awaitingMyResponse(items, meId)),
      onError: () => setAwaiting([]),
    });
    const stopReview = substitutions.watchToReview(meId, {
      onData: (items) => setToReview(needingMyReview(items, meId)),
      onError: () => setToReview([]),
    });
    return () => {
      stopAwaiting();
      stopReview();
    };
  }, [substitutions, meId]);

  return { awaiting, toReview };
}
