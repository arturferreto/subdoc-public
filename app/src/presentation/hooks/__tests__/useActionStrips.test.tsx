import { act, renderHook } from '@testing-library/react-native';
import type { ReactNode } from 'react';

import type { UserRepository } from '@/data/repositories/user-repository';
import type { WeekListener } from '@/data/repositories/substitution-repository';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { emptyAcademicRepositories, makeSubstitution } from '@/test-utils/catalog';

import { useActionStrips } from '../useActionStrips';

describe('useActionStrips (M6-6)', () => {
  it('lists the waiting and the flagged ones of every week, oldest first, and drops a failed one', async () => {
    const repositories = { users: {} as UserRepository, ...emptyAcademicRepositories() };
    let awaiting: WeekListener | undefined;
    let toReview: WeekListener | undefined;
    repositories.substitutions.watchAwaiting.mockImplementation((_id, listener) => {
      awaiting = listener;
      return () => undefined;
    });
    repositories.substitutions.watchToReview.mockImplementation((_id, listener) => {
      toReview = listener;
      return () => undefined;
    });
    const wrapper = ({ children }: { children: ReactNode }) => (
      <RepositoriesProvider repositories={repositories}>{children}</RepositoriesProvider>
    );
    const { result } = await renderHook(() => useActionStrips('u-bia'), { wrapper });
    expect(repositories.substitutions.watchAwaiting).toHaveBeenCalledWith(
      'u-bia',
      expect.anything(),
    );

    const waiting = (id: string, date: string) =>
      makeSubstitution({ id, date, status: 'WAITING_CONFIRMATION', substituteId: 'u-bia' });
    await act(async () =>
      awaiting!.onData([waiting('next', '2026-10-21'), waiting('past', '2026-10-07')], false),
    );
    await act(async () =>
      toReview!.onData(
        [makeSubstitution({ id: 'flagged', requesterId: 'u-bia', reviewRequired: true })],
        false,
      ),
    );
    expect(result.current.awaiting.map((item) => item.id)).toEqual(['past', 'next']);
    expect(result.current.toReview.map((item) => item.id)).toEqual(['flagged']);

    await act(async () => toReview!.onError('firestore/unavailable'));
    expect(result.current.toReview).toEqual([]);
    expect(result.current.awaiting).toHaveLength(2);
  });
});
