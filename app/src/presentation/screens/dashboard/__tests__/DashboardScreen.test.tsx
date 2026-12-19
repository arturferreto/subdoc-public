import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react-native';
import type { ReactNode } from 'react';

import { ApiError } from '@/data/api/errors';
import type { DashboardQuery } from '@/data/repositories/dashboard-repository';
import type { UserRepository } from '@/data/repositories/user-repository';
import type { AcademicTerm } from '@/domain/models/academic';
import type { Dashboard } from '@/domain/models/dashboard';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import {
  emptyAcademicRepositories,
  fakeCatalogRepository,
  makeDashboard,
  makeTeacher,
} from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { DashboardScreen } from '../DashboardScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({
  useRouter: () => ({ push: mockPush, replace: jest.fn() }),
  Stack: {
    Screen: ({ options }: { options?: { headerRight?: () => ReactNode } }) =>
      options?.headerRight?.() ?? null,
  },
}));
jest.mock('@/firebase', () => ({}));
let mockOnline = true;
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => mockOnline }));
jest.mock('@/domain/time/month-grid', () => ({
  ...jest.requireActual('@/domain/time/month-grid'),
  todayIn: () => '2026-10-13',
}));

const texts = t.dashboard;

const term = (id: string, semester: 1 | 2, startDate: string, endDate: string): AcademicTerm => ({
  id,
  version: 1,
  isActive: true,
  year: 2026,
  semester,
  startDate,
  endDate,
});
const TERMS = [
  term('2026-1', 1, '2026-02-23', '2026-07-10'),
  term('2026-2', 2, '2026-08-03', '2026-12-18'),
];

async function show({
  terms = TERMS,
  role = 'ADMIN',
  answer = () => makeDashboard(),
}: {
  terms?: AcademicTerm[];
  role?: 'ADMIN' | 'TEACHER';
  answer?: (query: DashboardQuery) => Dashboard | Error;
} = {}) {
  const state: SessionState = {
    status: 'signedIn',
    me: makeMe({ id: 'u-ana', role, name: 'Ana Teste' }),
    offline: false,
    notificationPrompt: false,
  };
  const service = {
    getState: () => state,
    subscribe: () => () => undefined,
  } as unknown as SessionService;
  const repositories = {
    users: {} as UserRepository,
    ...emptyAcademicRepositories(),
    academicTerms: fakeCatalogRepository(terms).repository,
    teacherDirectory: fakeCatalogRepository([
      { ...makeTeacher({ id: 'u-bia', name: 'Bia Teste' }), version: 1 },
    ]).repository,
  };
  const { dashboard } = repositories;
  dashboard.read.mockImplementation(async (query: DashboardQuery) => {
    const result = answer(query);
    if (result instanceof Error) throw result;
    return result;
  });
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: Infinity } },
  });
  await render(
    <QueryClientProvider client={queryClient}>
      <SessionProvider service={service}>
        <RepositoriesProvider repositories={repositories}>
          <DashboardScreen />
        </RepositoriesProvider>
      </SessionProvider>
    </QueryClientProvider>,
  );
  return dashboard.read;
}

const mainReads = (read: jest.Mock) => read.mock.calls.map(([query]) => query as DashboardQuery);

beforeEach(() => {
  jest.clearAllMocks();
  mockOnline = true;
});

describe('DashboardScreen (ADM-01)', () => {
  it('opens on the current semester with the indicators', async () => {
    const read = await show();

    expect(await screen.findByText('2º semestre de 2026')).toBeOnTheScreen();
    expect(mainReads(read)[0]).toMatchObject({ period: 'SEMESTER', dateFrom: null });
    expect(screen.getByText('03/08 – 18/12 · em andamento')).toBeOnTheScreen();
    expect(screen.getByText('48')).toBeOnTheScreen();
    expect(screen.getByText('+12% vs. 1º semestre')).toBeOnTheScreen();
    expect(screen.getByText('312')).toBeOnTheScreen();
    expect(screen.getByText(texts.totalEverNote)).toBeOnTheScreen();
    expect(await screen.findByText('9')).toBeOnTheScreen();
    expect(screen.getByText('−3 vs. 1º semestre')).toBeOnTheScreen();
    expect(read).toHaveBeenCalledTimes(1);
    expect(screen.getByLabelText('out: 18 substituições')).toBeOnTheScreen();
    expect(
      screen.getByText(
        'Registros cancelados não são contabilizados. Novembro e dezembro ainda estão por vir.',
      ),
    ).toBeOnTheScreen();
  });

  it('opens on the month when no semester is registered', async () => {
    const read = await show({ terms: [] });

    await screen.findByText('48');
    expect(mainReads(read)[0]).toMatchObject({ period: 'MONTH', dateFrom: null });
  });

  it('lists who requested, the most first', async () => {
    await show();

    await fireEvent.press(await screen.findByTestId('card-requesters'));

    expect(screen.getByText(texts.requestersTitle(2))).toBeOnTheScreen();
    expect(screen.getByText('Ana Teste')).toBeOnTheScreen();
    expect(screen.getByText(texts.requesterCount(6))).toBeOnTheScreen();
  });

  it('moves term by term, with no semester after the last registered one', async () => {
    const read = await show();
    await screen.findByText('2º semestre de 2026');

    expect(screen.getByTestId('period-next')).toBeDisabled();
    await fireEvent.press(screen.getByTestId('period-previous'));

    expect(mainReads(read).at(-1)).toMatchObject({ period: 'SEMESTER', dateFrom: '2026-02-23' });
  });

  it('reads another period from today, and a custom range from its sheet', async () => {
    const read = await show();
    await screen.findByText('2º semestre de 2026');

    await fireEvent.press(screen.getByText(texts.periods.MONTH));
    expect(mainReads(read).at(-1)).toMatchObject({ period: 'MONTH', dateFrom: null });

    await fireEvent.press(screen.getByText(texts.periods.CUSTOM));
    expect(screen.getByText(texts.customHelp)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('custom-apply'));
    expect(mainReads(read).at(-1)).toMatchObject({
      period: 'CUSTOM',
      dateFrom: '2026-09-13',
      dateTo: '2026-10-13',
    });
  });

  it('filters by modality with a removable chip, the swaps then being the total', async () => {
    const read = await show();
    await screen.findByText('48');

    await fireEvent.press(screen.getByTestId('dashboard-type'));
    await fireEvent.press(screen.getByText('Troca de aulas'));

    expect(read).toHaveBeenLastCalledWith(expect.objectContaining({ type: 'CLASS_SWAP' }));
    expect(
      screen.getByRole('button', { name: t.week.removeFilter('Troca de aulas') }),
    ).toBeOnTheScreen();
    await fireEvent.press(
      screen.getByRole('button', { name: t.week.removeFilter('Troca de aulas') }),
    );
    expect(screen.getByTestId('dashboard-type')).toBeOnTheScreen();
  });

  it('shows the teacher card and the activities when a teacher is chosen', async () => {
    await show({
      answer: (query) =>
        query.teacherId
          ? makeDashboard({
              currentCount: 15,
              teacher: {
                teacherId: 'u-bia',
                teacherName: 'Bia Teste',
                requestedCount: 6,
                performedCount: 4,
              },
            })
          : makeDashboard(),
    });
    await screen.findByText('48');

    await fireEvent.press(screen.getByTestId('dashboard-teacher'));
    await fireEvent.press(await screen.findByText('Bia Teste'));

    expect(await screen.findByText(texts.performed)).toBeOnTheScreen();
    expect(screen.getByText(texts.requested)).toBeOnTheScreen();
    expect(await screen.findByText(texts.shareOfPeriod(40))).toBeOnTheScreen();
    expect(screen.getByText(texts.swapsNote)).toBeOnTheScreen();
  });

  it('says when the period has none', async () => {
    await show({ answer: () => makeDashboard({ currentCount: 0 }) });

    expect(await screen.findByText(texts.emptyTitle)).toBeOnTheScreen();
    expect(screen.getByText(texts.emptyText)).toBeOnTheScreen();
  });

  it('shows the error with a retry', async () => {
    let fail = true;
    const read = await show({
      answer: () => (fail ? new Error('network') : makeDashboard()),
    });

    expect(await screen.findByText(texts.errorTitle)).toBeOnTheScreen();
    fail = false;
    await fireEvent.press(screen.getByRole('button', { name: texts.retry }));

    expect(await screen.findByText('48')).toBeOnTheScreen();
    expect(mainReads(read).length).toBeGreaterThan(1);
  });

  it('sends to Semestres when no term is registered', async () => {
    await show({ answer: () => new ApiError(422, 'ACADEMIC_TERM_NOT_CONFIGURED') });

    expect(await screen.findByText(texts.noTermTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: texts.noTermAction }));

    expect(mockPush).toHaveBeenCalledWith('/management/terms');
  });

  it('needs a connection', async () => {
    mockOnline = false;
    await show({ answer: () => new Error('offline') });

    expect(await screen.findByText(texts.offlineText)).toBeOnTheScreen();
  });

  it('opens the export with the period and the filters', async () => {
    await show();
    await screen.findByText('48');

    await fireEvent.press(screen.getByRole('button', { name: texts.export }));

    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/management/export',
      params: { from: '2026-08-03', to: '2026-12-18' },
    });
  });

  it('shows "Sem permissão" to a teacher', async () => {
    const read = await show({ role: 'TEACHER' });

    expect(screen.getByText(t.states.noPermissionTitle)).toBeOnTheScreen();
    expect(read).not.toHaveBeenCalled();
  });
});
