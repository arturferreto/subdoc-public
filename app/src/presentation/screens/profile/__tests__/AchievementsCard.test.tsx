import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react-native';

import type { UserRepository } from '@/data/repositories/user-repository';
import type { Achievements } from '@/domain/models/achievement';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { emptyAcademicRepositories, makeAchievements } from '@/test-utils/catalog';

import { AchievementsCard } from '../AchievementsCard';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({
  useRouter: () => ({ push: mockPush }),
  useFocusEffect: jest.fn(),
}));

const texts = t.achievements;

async function show(read: () => Promise<Achievements> = async () => makeAchievements()) {
  const repositories = { users: {} as UserRepository, ...emptyAcademicRepositories() };
  repositories.achievements.read.mockImplementation(read);
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false, retryDelay: 0, gcTime: Infinity } },
  });
  await render(
    <QueryClientProvider client={queryClient}>
      <RepositoriesProvider repositories={repositories}>
        <AchievementsCard />
      </RepositoriesProvider>
    </QueryClientProvider>,
  );
  return repositories.achievements.read;
}

const lockedAll = (view: Achievements) =>
  view.achievements.map((item) => ({ ...item, unlockedAt: null, unlockedBy: null }));

beforeEach(() => jest.clearAllMocks());

describe('AchievementsCard (PER-01, V-03)', () => {
  it('shows the level, the way to the next one, the ladder and the 3 latest', async () => {
    await show();

    expect(await screen.findByText('Nível Bronze')).toBeOnTheScreen();
    expect(screen.getByText('7 aulas assumidas')).toBeOnTheScreen();
    expect(screen.getByText('Faltam 3 aulas para Prata')).toBeOnTheScreen();
    expect(screen.getByText('7 de 10')).toBeOnTheScreen();
    for (const step of ['5 aulas', '10 aulas', '25 aulas', '50 aulas']) {
      expect(screen.getByText(step)).toBeOnTheScreen();
    }
    expect(screen.getByText('4 de 14')).toBeOnTheScreen();
    expect(
      screen.getAllByLabelText(/desbloqueada em/).map((item) => item.props.accessibilityLabel),
    ).toEqual([
      'Salva-vidas, desbloqueada em 14/10/2026',
      'Bronze, desbloqueada em 09/10/2026',
      'Resposta rápida, desbloqueada em 07/10/2026',
    ]);
    expect(screen.getByText('14/10')).toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('button', { name: texts.seeAll }));
    expect(mockPush).toHaveBeenCalledWith('/achievements');
  });

  it('has no level and no achievement yet', async () => {
    await show(async () => {
      const view = makeAchievements({ totalPeriods: 0, level: null });
      return { ...view, achievements: lockedAll(view) };
    });

    expect(await screen.findByText('Sem nível ainda')).toBeOnTheScreen();
    expect(screen.getByText('0 aulas assumidas')).toBeOnTheScreen();
    expect(screen.getByText('Faltam 5 aulas para Bronze')).toBeOnTheScreen();
    expect(screen.getByText('0 de 5')).toBeOnTheScreen();
    expect(screen.getByText('0 de 14')).toBeOnTheScreen();
    expect(screen.getByText(texts.none)).toBeOnTheScreen();
  });

  it('says the top level was reached at Diamond', async () => {
    await show(async () => makeAchievements({ totalPeriods: 52, level: 'DIAMOND' }));

    expect(await screen.findByText('Nível Diamante')).toBeOnTheScreen();
    expect(screen.getByText('52 aulas assumidas')).toBeOnTheScreen();
    expect(screen.getByText(texts.topLevel)).toBeOnTheScreen();
    expect(screen.queryByText(/ de 50$/)).toBeNull();
  });

  it('keeps the highest level when an edit lowers the total (M-06)', async () => {
    await show(async () => makeAchievements({ totalPeriods: 9, level: 'SILVER' }));

    expect(await screen.findByText('Nível Prata')).toBeOnTheScreen();
    expect(screen.getByText('Faltam 16 aulas para Ouro')).toBeOnTheScreen();
    expect(screen.getByText('9 de 25')).toBeOnTheScreen();
  });

  it('uses the singular for one period', async () => {
    await show(async () => makeAchievements({ totalPeriods: 1, level: null }));
    expect(await screen.findByText('1 aula assumida')).toBeOnTheScreen();

    await show(async () => makeAchievements({ totalPeriods: 9, level: 'BRONZE' }));
    expect(await screen.findByText('Falta 1 aula para Prata')).toBeOnTheScreen();
  });

  it('shows a skeleton while it loads', async () => {
    await show(() => new Promise<Achievements>(() => undefined));

    expect(screen.getByLabelText(texts.loading)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: texts.seeAll })).toBeNull();
  });

  it('fails on its own and tries again', async () => {
    let fail = true;
    const read = await show(async () => {
      if (fail) throw new Error('404');
      return makeAchievements();
    });

    expect(await screen.findByText(texts.cardError)).toBeOnTheScreen();
    fail = false;
    await fireEvent.press(screen.getByRole('button', { name: texts.retry }));

    expect(await screen.findByText('Nível Bronze')).toBeOnTheScreen();
    expect(read).toHaveBeenCalledTimes(3);
  });
});
