import { act, renderHook } from '@testing-library/react-native';
import type { ReactNode } from 'react';

import type { UserRepository } from '@/data/repositories/user-repository';
import type { WeekListener } from '@/data/repositories/substitution-repository';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { emptyAcademicRepositories, makeSubstitution } from '@/test-utils/catalog';

import { useWeekSubstitutions } from '../useWeekSubstitutions';

describe('useWeekSubstitutions', () => {
  it('shows another week as loading until its own data, never the last week (D4)', async () => {
    const repositories = { users: {} as UserRepository, ...emptyAcademicRepositories() };
    const listeners = new Map<string, WeekListener>();
    repositories.substitutions.watchWeek.mockImplementation((monday, listener) => {
      listeners.set(monday, listener);
      return () => undefined;
    });
    const wrapper = ({ children }: { children: ReactNode }) => (
      <RepositoriesProvider repositories={repositories}>{children}</RepositoriesProvider>
    );
    const { result, rerender } = await renderHook(
      ({ monday }: { monday: string }) => useWeekSubstitutions(monday),
      { initialProps: { monday: '2026-10-12' }, wrapper },
    );
    const thisWeek = makeSubstitution({ id: 'this-week' });
    await act(async () => listeners.get('2026-10-12')!.onData([thisWeek], false));
    expect(result.current.state).toEqual({ status: 'ready', items: [thisWeek], fromCache: false });

    await rerender({ monday: '2026-10-19' });
    expect(result.current.state).toEqual({ status: 'loading' });

    const nextWeek = makeSubstitution({ id: 'next-week', date: '2026-10-21' });
    await act(async () => listeners.get('2026-10-19')!.onData([nextWeek], false));
    expect(result.current.state).toEqual({ status: 'ready', items: [nextWeek], fromCache: false });
  });
});
