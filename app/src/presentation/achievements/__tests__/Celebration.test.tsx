import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, fireEvent, render, screen } from '@testing-library/react-native';
import * as Haptics from 'expo-haptics';
import type { ReactNode } from 'react';
import { AppState, type AppStateStatus } from 'react-native';

import type { UserRepository } from '@/data/repositories/user-repository';
import type { Achievement, Achievements } from '@/domain/models/achievement';
import { Dialog } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { notePushOpened, type PushMessage } from '@/services/push';
import { emptyAcademicRepositories, makeAchievements } from '@/test-utils/catalog';

import { Celebration } from '../Celebration';

const mockPush = jest.fn();
let mockSegments = ['(tabs)'];
jest.mock('expo-router', () => ({
  useRouter: () => ({ push: mockPush }),
  useSegments: () => mockSegments,
  useFocusEffect: jest.fn(),
}));
jest.mock('expo-haptics', () => ({
  notificationAsync: jest.fn(async () => undefined),
  NotificationFeedbackType: { Success: 'success' },
}));
jest.mock('@/firebase', () => ({}));
let mockOpening: PushMessage | null = null;
jest.mock('@/services/push', () => ({
  ...jest.requireActual('@/services/push'),
  openingPush: async () => mockOpening,
}));

const texts = t.achievements;
const copy = texts.celebration;

let appState: ((state: AppStateStatus) => void) | null = null;
let user = 0;

function withNew(codes: Achievement['code'][], extra: Partial<Achievement> = {}): Achievements {
  const view = makeAchievements();
  return {
    ...view,
    achievements: view.achievements.map((item) =>
      codes.includes(item.code)
        ? {
            ...item,
            unlockedAt: item.unlockedAt ?? new Date('2026-10-19T18:00:00Z'),
            celebrated: false,
            ...extra,
          }
        : item,
    ),
  };
}

async function show(answer: Achievements, around: (child: ReactNode) => ReactNode = (c) => c) {
  user += 1;
  const meId = `u-${user}`;
  const repositories = { users: {} as UserRepository, ...emptyAcademicRepositories() };
  let current = answer;
  repositories.achievements.read.mockImplementation(async () => current);
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: Infinity } },
  });
  const ui = (child: ReactNode) => (
    <QueryClientProvider client={queryClient}>
      <RepositoriesProvider repositories={repositories}>{child}</RepositoriesProvider>
    </QueryClientProvider>
  );
  const view = await render(ui(around(<Celebration meId={meId} />)));
  return {
    meId,
    achievements: repositories.achievements,
    answer: (next: Achievements) => {
      current = next;
    },
    rerender: (wrap: (child: ReactNode) => ReactNode = (c) => c) =>
      view.rerender(ui(wrap(<Celebration meId={meId} />))),
    refetch: () => act(() => queryClient.invalidateQueries()),
  };
}

const reopen = () =>
  act(() => {
    appState?.('background');
    appState?.('active');
  });

beforeEach(() => {
  jest.clearAllMocks();
  mockSegments = ['(tabs)'];
  mockOpening = null;
  jest.spyOn(AppState, 'addEventListener').mockImplementation((_type, handler) => {
    appState = handler as (state: AppStateStatus) => void;
    return { remove: () => undefined } as ReturnType<typeof AppState.addEventListener>;
  });
});

describe('Celebration (V-03)', () => {
  it('celebrates one achievement once, records it and gives the success haptic (4a)', async () => {
    const { achievements, refetch } = await show(withNew(['LIFESAVER']));

    expect(await screen.findByTestId('celebration-single')).toBeOnTheScreen();
    expect(screen.getByText(copy.overline.single)).toBeOnTheScreen();
    expect(screen.getByText('Salva-vidas')).toBeOnTheScreen();
    expect(screen.getByText(texts.past.LIFESAVER!)).toBeOnTheScreen();
    expect(achievements.celebrate).toHaveBeenCalledWith(['LIFESAVER']);
    expect(Haptics.notificationAsync).toHaveBeenCalledWith('success');

    await fireEvent.press(screen.getByRole('button', { name: copy.close }));
    expect(screen.queryByTestId('celebration-single')).toBeNull();

    await refetch();
    await reopen();
    expect(screen.queryByTestId('celebration-single')).toBeNull();
  });

  it('opens the Conquistas screen from the sheet', async () => {
    await show(withNew(['LIFESAVER']));

    await fireEvent.press(await screen.findByTestId('celebration-see-all'));

    expect(mockPush).toHaveBeenCalledWith('/achievements');
    expect(screen.queryByTestId('celebration-single')).toBeNull();
  });

  it('puts several in one sheet (4b)', async () => {
    await show(withNew(['QUICK_RESPONSE', 'LIFESAVER', 'LAST_MINUTE']));
    expect(await screen.findByText(copy.several(3))).toBeOnTheScreen();
    expect(screen.getByText(texts.past.LAST_MINUTE!)).toBeOnTheScreen();
  });

  it('says the new level and what the next one needs (4c)', async () => {
    await show({ ...withNew(['LEVEL_SILVER']), totalPeriods: 10, level: 'SILVER' });
    expect(await screen.findByText(copy.levelTitle('Prata'))).toBeOnTheScreen();
    expect(screen.getByText('10 aulas assumidas. Faltam 15 para Ouro.')).toBeOnTheScreen();
  });

  it('shows what the history unlocked at the release in one sheet (4d)', async () => {
    await show(withNew(['FIRST_SUBSTITUTION', 'LEVEL_BRONZE'], { fromHistory: true }));

    expect(await screen.findByText(copy.historyTitle)).toBeOnTheScreen();
    expect(screen.getByText(copy.historyCount(2))).toBeOnTheScreen();
    expect(screen.getByText('Nível Bronze')).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: copy.notNow })).toBeOnTheScreen();
  });

  it('waits for the main tabs', async () => {
    mockSegments = ['achievements'];
    const { rerender } = await show(withNew(['LIFESAVER']));
    await act(async () => undefined);
    expect(screen.queryByTestId('celebration-single')).toBeNull();

    mockSegments = ['(tabs)'];
    await rerender();
    expect(await screen.findByTestId('celebration-single')).toBeOnTheScreen();
  });

  it('never opens over another modal', async () => {
    const dialog = (visible: boolean) =>
      function WithDialog(child: ReactNode) {
        return (
          <>
            <Dialog
              visible={visible}
              title="Cancelar substituição?"
              confirmLabel="Cancelar"
              cancelLabel="Voltar"
              onConfirm={() => undefined}
              onCancel={() => undefined}
            />
            {child}
          </>
        );
      };
    const { rerender } = await show(withNew(['LIFESAVER']), dialog(true));
    await act(async () => undefined);
    expect(screen.queryByTestId('celebration-single')).toBeNull();

    await rerender(dialog(false));
    expect(await screen.findByTestId('celebration-single')).toBeOnTheScreen();
  });

  it('leaves the opening to a push that started the app, and shows at the next one', async () => {
    mockOpening = {
      data: {
        notification_id: 'n-1',
        substitution_id: 'sub-1',
        type: 'SUBSTITUTE_REQUESTED',
        recipient_id: `u-${user + 1}`,
      },
      title: 'Indicação para substituir',
      body: 'Qui, 22/10',
    };
    await show(withNew(['LIFESAVER']));
    await act(async () => undefined);
    expect(screen.queryByTestId('celebration-single')).toBeNull();

    await reopen();
    expect(await screen.findByTestId('celebration-single')).toBeOnTheScreen();
  });

  it('leaves the opening to a push tapped in it', async () => {
    mockSegments = ['substitutions'];
    const { rerender } = await show(withNew(['LIFESAVER']));
    notePushOpened();
    mockSegments = ['(tabs)'];
    await rerender();
    await act(async () => undefined);

    expect(screen.queryByTestId('celebration-single')).toBeNull();
  });

  it('shows at most one sheet per opening', async () => {
    const { answer, refetch } = await show(withNew(['LIFESAVER']));
    await fireEvent.press(await screen.findByRole('button', { name: copy.close }));

    answer(withNew(['LIFESAVER', 'QUICK_RESPONSE']));
    await refetch();
    expect(screen.queryByTestId('celebration-single')).toBeNull();

    await reopen();
    expect(await screen.findByText(texts.past.QUICK_RESPONSE!)).toBeOnTheScreen();
  });

  it('shows nothing without anything new', async () => {
    await show(makeAchievements());
    await act(async () => undefined);

    expect(screen.queryByText(copy.overline.single)).toBeNull();
  });
});
