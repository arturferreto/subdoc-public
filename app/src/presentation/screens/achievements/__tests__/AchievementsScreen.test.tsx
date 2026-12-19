import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, within } from '@testing-library/react-native';

import type { UserRepository } from '@/data/repositories/user-repository';
import type { Achievements } from '@/domain/models/achievement';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import { emptyAcademicRepositories, makeAchievements } from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { AchievementsScreen } from '../AchievementsScreen';

const mockPush = jest.fn();
let mockParams: { code?: string } = {};
jest.mock('expo-router', () => ({
  useRouter: () => ({ push: mockPush }),
  useFocusEffect: jest.fn(),
  useLocalSearchParams: () => mockParams,
}));
let mockOnline = true;
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => mockOnline }));

const texts = t.achievements;

async function show(read: () => Promise<Achievements> = async () => makeAchievements()) {
  const repositories = { users: {} as UserRepository, ...emptyAcademicRepositories() };
  repositories.achievements.read.mockImplementation(read);
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false, retryDelay: 0, gcTime: Infinity } },
  });
  const state: SessionState = {
    status: 'signedIn',
    me: makeMe({ id: 'u-ana' }),
    offline: false,
    notificationPrompt: false,
  };
  const service = {
    getState: () => state,
    subscribe: () => () => undefined,
  } as unknown as SessionService;
  await render(
    <QueryClientProvider client={queryClient}>
      <SessionProvider service={service}>
        <RepositoriesProvider repositories={repositories}>
          <AchievementsScreen />
        </RepositoriesProvider>
      </SessionProvider>
    </QueryClientProvider>,
  );
  return repositories.achievements;
}

const card = (label: string) => screen.getByRole('button', { name: label });

beforeEach(() => {
  jest.clearAllMocks();
  mockOnline = true;
  mockParams = {};
});

describe('AchievementsScreen (V-03)', () => {
  it('shows the summary and the 14 in their 4 groups, with what a screen reader says', async () => {
    await show();

    expect(await screen.findByText('4 de 14 conquistas')).toBeOnTheScreen();
    expect(screen.getByText('Nível Bronze · 7 aulas assumidas')).toBeOnTheScreen();
    for (const [group, count] of [
      ['Primeiras vezes', '1 de 2'],
      ['Marcos', '1 de 4'],
      ['Colaboração', '2 de 7'],
      ['Organização', '0 de 1'],
    ]) {
      expect(screen.getByText(group!)).toBeOnTheScreen();
      expect(screen.getByText(count!)).toBeOnTheScreen();
    }
    expect(card('Salva-vidas, desbloqueada em 14/10/2026')).toBeOnTheScreen();
    expect(card('Rede de apoio, bloqueada, 3 de 5 colegas')).toBeOnTheScreen();
    expect(card('Prata, bloqueada, 7 de 10 aulas')).toBeOnTheScreen();
    expect(card('Em cima da hora, bloqueada')).toBeOnTheScreen();
    expect(screen.getAllByRole('button', { name: /bloqueada|desbloqueada/ })).toHaveLength(14);
    expect(screen.getByText(texts.footnote)).toBeOnTheScreen();
  });

  it('opens an unlocked one with the lesson that unlocked it, never the colleague', async () => {
    await show();

    await fireEvent.press(await screen.findByTestId('achievement-LIFESAVER'));

    expect(screen.getByText('Desbloqueada em 14/10/2026')).toBeOnTheScreen();
    expect(screen.getByText(texts.rules.LIFESAVER)).toBeOnTheScreen();
    expect(
      screen.getByText('Qua, 14/10 · 13:30–15:10 · Sociologia · 3º Ano Teste'),
    ).toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('link', { name: texts.seeSubstitution }));
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]',
      params: { id: 'sub-14' },
    });
    expect(screen.queryByText(texts.rules.LIFESAVER)).toBeNull();
  });

  it('opens an unlocked one without its lesson when the API has none', async () => {
    await show();

    await fireEvent.press(await screen.findByTestId('achievement-QUICK_RESPONSE'));

    expect(screen.getByText('Desbloqueada em 07/10/2026')).toBeOnTheScreen();
    expect(screen.queryByText(texts.unlockedIn)).toBeNull();
    expect(screen.queryByRole('link', { name: texts.seeSubstitution })).toBeNull();
  });

  it('opens a locked one with what is missing', async () => {
    await show();

    await fireEvent.press(await screen.findByTestId('achievement-SUPPORT_NETWORK'));

    expect(screen.getAllByText(texts.locked)).toHaveLength(5);
    expect(screen.getAllByText('3 de 5 colegas').length).toBeGreaterThan(1);
    expect(screen.getByText('Faltam 2')).toBeOnTheScreen();
    expect(screen.getByText(texts.rules.SUPPORT_NETWORK)).toBeOnTheScreen();
    expect(screen.queryByText(texts.unlockedIn)).toBeNull();
  });

  it('lists the shifts done and missing', async () => {
    await show();

    await fireEvent.press(await screen.findByTestId('achievement-ALL_SHIFTS'));

    expect(screen.getByText('Falta 1')).toBeOnTheScreen();
    expect(screen.getAllByText(texts.shiftDone)).toHaveLength(2);
    expect(
      within(screen.getByText('Noite').parent!.parent!).getByText(texts.shiftMissing),
    ).toBeOnTheScreen();
  });

  it('shows only the achievements the API sends (cut 2)', async () => {
    await show(async () => {
      const view = makeAchievements();
      const events = ['LIFESAVER', 'LAST_MINUTE', 'QUICK_RESPONSE'];
      return {
        ...view,
        achievements: view.achievements.filter((item) => !events.includes(item.code)),
      };
    });

    expect(await screen.findByText('2 de 11 conquistas')).toBeOnTheScreen();
    expect(screen.getByText('0 de 4')).toBeOnTheScreen();
    expect(screen.queryByTestId('achievement-LIFESAVER')).toBeNull();
  });

  it('fails with a way to try again', async () => {
    let fail = true;
    await show(async () => {
      if (fail) throw new Error('500');
      return makeAchievements();
    });

    expect(await screen.findByText(texts.errorTitle)).toBeOnTheScreen();
    fail = false;
    await fireEvent.press(screen.getByRole('button', { name: texts.retry }));

    expect(await screen.findByText('4 de 14 conquistas')).toBeOnTheScreen();
  });

  it('says it needs the internet when offline without data', async () => {
    mockOnline = false;
    await show(async () => {
      throw new Error('offline');
    });

    expect(await screen.findByText(t.offline.title)).toBeOnTheScreen();
    expect(screen.getByText(texts.offlineText)).toBeOnTheScreen();
  });

  it('opens the detail a push names (C-32)', async () => {
    mockParams = { code: 'LIFESAVER' };
    await show();

    expect(await screen.findByText('Desbloqueada em 14/10/2026')).toBeOnTheScreen();
    expect(screen.getByText(texts.rules.LIFESAVER)).toBeOnTheScreen();
  });

  it('records the new ones it shows, so the celebration sheet leaves them out (C-31)', async () => {
    const achievements = await show(async () => {
      const view = makeAchievements();
      return {
        ...view,
        achievements: view.achievements.map((item) =>
          item.code === 'LIFESAVER' || item.code === 'PLANNER'
            ? { ...item, celebrated: false }
            : item,
        ),
      };
    });

    expect(await screen.findByText('4 de 14 conquistas')).toBeOnTheScreen();
    expect(achievements.celebrate).toHaveBeenCalledTimes(1);
    expect(achievements.celebrate).toHaveBeenCalledWith(['LIFESAVER']);
  });

  it('shows a skeleton while it loads', async () => {
    await show(() => new Promise<Achievements>(() => undefined));

    expect(screen.getByLabelText(texts.loading)).toBeOnTheScreen();
  });
});
