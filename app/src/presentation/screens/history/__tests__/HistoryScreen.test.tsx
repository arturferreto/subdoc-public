import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react-native';
import type { ReactElement } from 'react';

import type { UserRepository } from '@/data/repositories/user-repository';
import type { HistoryPage, SubstitutionSummary } from '@/domain/models/substitution';
import { NO_FILTERS } from '@/domain/policies/substitution-filters';
import { t } from '@/presentation/i18n';
import { ToastProvider } from '@/presentation/components';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import {
  emptyAcademicRepositories,
  fakeCatalogRepository,
  makeTeacher,
} from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { HistoryScreen } from '../HistoryScreen';

const mockPush = jest.fn();
const mockSetParams = jest.fn();
const mockRouter = { push: mockPush, setParams: mockSetParams };
let mockParams: { preset?: string } = {};
jest.mock('expo-router', () => ({
  useRouter: () => mockRouter,
  useLocalSearchParams: () => mockParams,
}));
jest.mock('@/firebase', () => ({}));
jest.mock('@/domain/time/month-grid', () => ({
  ...jest.requireActual('@/domain/time/month-grid'),
  todayIn: () => '2026-10-13',
}));
let mockOnline = true;
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => mockOnline }));

const texts = t.history;
const last30 = { ...NO_FILTERS, dateFrom: '2026-09-13', dateTo: '2026-10-13' };

const row = (id: string, overrides: Partial<SubstitutionSummary> = {}): SubstitutionSummary => ({
  id,
  requesterId: 'u-ana',
  requesterName: 'Ana Teste',
  substituteId: 'u-bia',
  substituteName: 'Bia Teste',
  date: '2026-10-08',
  timeSlots: [
    { id: 's2', name: '2º', shift: 'MORNING', startTime: '08:20', endTime: '09:10', order: 2 },
  ],
  status: 'COMPLETED',
  type: 'ACTIVITY_APPLICATION',
  reviewRequired: false,
  leave: null,
  ...overrides,
});
const page = (items: SubstitutionSummary[], nextCursor: string | null = null): HistoryPage => ({
  items,
  nextCursor,
});

let lastTree: () => ReactElement;

async function show(
  pages: (HistoryPage | Error | 'never')[],
  role: 'TEACHER' | 'ADMIN' = 'TEACHER',
  queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: Infinity } },
  }),
) {
  const state: SessionState = {
    status: 'signedIn',
    me: makeMe({ id: 'u-bia', role, name: 'Bia Teste' }),
    offline: false,
    notificationPrompt: false,
  };
  const service = {
    getState: () => state,
    subscribe: () => () => undefined,
    handleApiError: () => false,
  } as unknown as SessionService;
  const repositories = {
    users: {} as UserRepository,
    ...emptyAcademicRepositories(),
    teacherDirectory: fakeCatalogRepository([
      {
        ...makeTeacher({ id: 'u-cris', name: 'Cris Teste', email: 'cris@school.example' }),
        version: 1,
      },
    ]).repository,
  };
  let call = 0;
  repositories.substitutions.search.mockImplementation(async () => {
    const next = pages[Math.min(call, pages.length - 1)]!;
    call += 1;
    if (next === 'never') return new Promise<HistoryPage>(() => undefined);
    if (next instanceof Error) throw next;
    return next;
  });
  lastTree = () => (
    <QueryClientProvider client={queryClient}>
      <SessionProvider service={service}>
        <RepositoriesProvider repositories={repositories}>
          <ToastProvider>
            <HistoryScreen />
          </ToastProvider>
        </RepositoriesProvider>
      </SessionProvider>
    </QueryClientProvider>
  );
  await render(lastTree());
  return repositories.substitutions.search;
}

beforeEach(() => {
  mockOnline = true;
  mockParams = {};
  mockPush.mockClear();
  mockSetParams.mockClear();
});

describe('HistoryScreen (HIS-01)', () => {
  it('opens on the last 30 days, newest first, with the cancelled ones (M6-4, §48)', async () => {
    const search = await show([
      page([row('done'), row('cancelled', { status: 'CANCELLED', date: '2026-10-05' })]),
    ]);

    expect(search).toHaveBeenCalledWith(last30, null);
    expect(await screen.findByTestId('substitution-done')).toBeOnTheScreen();
    expect(screen.getByTestId('substitution-cancelled')).toHaveAccessibleName(/Cancelada/);
    expect(screen.getByText('13/09 – 13/10')).toBeOnTheScreen();
    expect(screen.getByText(t.week.filters(0))).toBeOnTheScreen();

    await fireEvent.press(screen.getByTestId('substitution-done'));
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]',
      params: { id: 'done' },
    });
  });

  it('opens the export with the filters on screen, for an ADMIN only', async () => {
    await show([page([row('done')])], 'ADMIN');
    await screen.findByTestId('substitution-done');

    await fireEvent.press(screen.getByRole('button', { name: texts.export }));

    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/management/export',
      params: { from: '2026-09-13', to: '2026-10-13' },
    });
  });

  it('has no export for a teacher', async () => {
    await show([page([row('done')])], 'TEACHER');
    await screen.findByTestId('substitution-done');

    expect(screen.queryByRole('button', { name: texts.export })).toBeNull();
  });

  it('asks what to record before opening a form (V-06, 1A)', async () => {
    await show([page([row('done')])]);
    await screen.findByTestId('substitution-done');

    await fireEvent.press(screen.getByTestId('new-substitution'));
    expect(mockPush).not.toHaveBeenCalled();
    await fireEvent.press(screen.getByTestId('new-leave'));

    expect(mockPush).toHaveBeenCalledWith('/leaves/new');
    expect(screen.queryByText(t.leave.choice.title)).toBeNull();
  });

  it('loads the next page at the end, and offers to retry only that page', async () => {
    const search = await show([
      page([row('first')], 'c-2'),
      new Error('network'),
      page([row('second')]),
    ]);
    await screen.findByTestId('substitution-first');

    await fireEvent(screen.getByTestId('history-list'), 'endReached');
    expect(await screen.findByText(texts.moreError)).toBeOnTheScreen();
    expect(screen.getByTestId('substitution-first')).toBeOnTheScreen();
    expect(search).toHaveBeenLastCalledWith(last30, 'c-2');

    await fireEvent.press(screen.getByText(texts.retryMore));
    expect(await screen.findByTestId('substitution-second')).toBeOnTheScreen();
  });

  it('goes on by itself over an empty page that still has a cursor (C-17)', async () => {
    const search = await show([page([], 'c-2'), page([row('later')])]);
    expect(await screen.findByTestId('substitution-later')).toBeOnTheScreen();
    expect(search).toHaveBeenCalledTimes(2);
    expect(screen.queryByText(texts.emptyPeriodTitle)).toBeNull();
  });

  it('says when the period is empty and opens the filters to change it', async () => {
    await show([page([])]);
    expect(await screen.findByText(texts.emptyPeriodTitle)).toBeOnTheScreen();
    expect(screen.getByText(texts.emptyPeriodText('de 13/09 a 13/10'))).toBeOnTheScreen();

    await fireEvent.press(screen.getByText(texts.changePeriod));
    expect(screen.getByText(t.filters.range)).toBeOnTheScreen();
  });

  it('says when nothing matches the filters and clears them back to 30 days', async () => {
    const search = await show([page([])]);
    await fireEvent.press(screen.getByTestId('history-teacher'));
    await fireEvent.press(screen.getByText('Cris Teste'));
    expect(search).toHaveBeenLastCalledWith({ ...last30, teacherId: 'u-cris' }, null);
    expect(await screen.findByText(texts.filteredTitle)).toBeOnTheScreen();
    expect(screen.getByText(t.week.filters(1))).toBeOnTheScreen();

    await fireEvent.press(screen.getByText(texts.clearFilters));
    expect(await screen.findByText(texts.emptyPeriodTitle)).toBeOnTheScreen();
    expect(search).toHaveBeenCalledTimes(2);
  });

  it('drops the period with its chip, reading every date', async () => {
    const search = await show([page([row('done')])]);
    await screen.findByTestId('substitution-done');
    await fireEvent.press(screen.getByLabelText(t.week.removeFilter('13/09 – 13/10')));
    expect(search).toHaveBeenLastCalledWith(NO_FILTERS, null);
  });

  it('shows the skeleton, then the error with a retry', async () => {
    await show(['never']);
    expect(screen.getByLabelText(texts.loading)).toBeOnTheScreen();

    await show([new Error('network'), page([row('done')])]);
    expect(await screen.findByText(texts.errorTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.retry));
    expect(await screen.findByTestId('substitution-done')).toBeOnTheScreen();
  });

  it('keeps the list and tells when pull to refresh fails', async () => {
    await show([page([row('done')]), new Error('network')]);
    await screen.findByTestId('substitution-done');

    const list = screen.getByTestId('history-list');
    await fireEvent(list, 'refresh');
    expect(await screen.findByText(texts.refreshError)).toBeOnTheScreen();
    expect(screen.getByTestId('substitution-done')).toBeOnTheScreen();
  });

  it('does not read again when another screen mounts on the same data', async () => {
    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false, gcTime: Infinity } },
    });
    const search = await show([page([row('done')])], 'TEACHER', queryClient);
    await screen.findByTestId('substitution-done');

    const again = await show([page([row('other')])], 'TEACHER', queryClient);
    expect(await screen.findByTestId('substitution-done')).toBeOnTheScreen();
    expect(search).toHaveBeenCalledTimes(1);
    expect(again).not.toHaveBeenCalled();
  });

  it('opens on what a grid change flagged, from today on (M-12)', async () => {
    mockParams = { preset: 'review:1' };
    const search = await show([page([row('flagged', { reviewRequired: true })])], 'ADMIN');

    expect(search).toHaveBeenCalledWith(
      { ...NO_FILTERS, reviewOnly: true, dateFrom: '2026-10-13' },
      null,
    );
    expect(await screen.findByText('13/10 em diante')).toBeOnTheScreen();
    expect(screen.getAllByText(t.review.badge).length).toBeGreaterThan(0);
    expect(screen.getByText(t.week.filters(2))).toBeOnTheScreen();
  });

  it('opens on the hub lines: pending from today on, overdue from any date (C-22)', async () => {
    mockParams = { preset: 'pending:1' };
    const search = await show([page([row('done')])], 'ADMIN');
    expect(search).toHaveBeenCalledWith(
      { ...NO_FILTERS, statuses: ['PENDING_SUBSTITUTE'], dateFrom: '2026-10-13' },
      null,
    );

    mockParams = { preset: 'overdue:2' };
    const again = await show([page([row('done')])], 'ADMIN');
    expect(again).toHaveBeenCalledWith({ ...NO_FILTERS, overdueOnly: true }, null);
  });

  it('reads again on a new grid request, which may hold newer flags than the cache', async () => {
    mockParams = { preset: 'review:1' };
    const search = await show(
      [
        page([row('first', { reviewRequired: true })]),
        page([row('first', { reviewRequired: true }), row('later', { reviewRequired: true })]),
      ],
      'ADMIN',
    );
    await screen.findByTestId('substitution-first');
    expect(mockSetParams).toHaveBeenCalledWith({ preset: undefined });

    mockParams = { preset: 'review:2' };
    await screen.rerender(lastTree());
    expect(await screen.findByTestId('substitution-later')).toBeOnTheScreen();
    expect(search).toHaveBeenCalledTimes(2);
  });

  it('asks for a connection when there is none and nothing loaded', async () => {
    mockOnline = false;
    await show([new Error('network')]);
    expect(await screen.findByText(texts.offlineTitle)).toBeOnTheScreen();
  });

  it('marks an open one with a past date only for an ADMIN (R-05, M6-1)', async () => {
    const late = row('late', {
      status: 'PENDING_SUBSTITUTE',
      substituteId: null,
      substituteName: null,
    });
    await show([page([late])]);
    await screen.findByTestId('substitution-late');
    expect(screen.queryByText(t.week.overdue)).toBeNull();

    await show([page([late])], 'ADMIN');
    expect(await screen.findByText(t.week.overdue)).toBeOnTheScreen();
  });

  it('groups the lessons of a leave under one row, closed when whole (D8)', async () => {
    const leave = {
      id: 'lv-2',
      startDate: '2026-09-30',
      endDate: '2026-10-02',
      lessonCount: 2,
      statusCounts: {
        PENDING_SUBSTITUTE: 0,
        WAITING_CONFIRMATION: 0,
        CONFIRMED: 0,
        COMPLETED: 2,
        CANCELLED: 0,
      },
    };
    await show([
      page([
        row('single', { date: '2026-10-09' }),
        row('lv-c', { date: '2026-10-02', leave }),
        row('lv-d', { date: '2026-10-01', leave }),
      ]),
    ]);

    const group = await screen.findByTestId('history-leave-lv-2');
    expect(group).toBeCollapsed();
    expect(group).toHaveAccessibleName(
      'Afastamento de Ana Teste, de 30 de setembro a 2 de outubro, 2 aulas, 2 concluídas',
    );
    expect(
      screen.getByText(t.leave.historyTitle('Ana Teste', t.leave.dayRange('30/09', '02/10'))),
    ).toBeOnTheScreen();
    expect(screen.getByText(`Qui, 01/10 a sex, 02/10 · ${t.leave.lessons(2)}`)).toBeOnTheScreen();
    expect(screen.queryByTestId('substitution-lv-c')).toBeNull();
    expect(screen.getByTestId('substitution-single')).toBeOnTheScreen();

    await fireEvent.press(group);

    expect(group).toBeExpanded();
    await fireEvent.press(screen.getByTestId('substitution-lv-d'));
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]',
      params: { id: 'lv-d' },
    });
  });

  it("opens a leave cut by the person's filter, its counts the whole leave (D8, C-34)", async () => {
    mockParams = { preset: 'pending:1' };
    const leave = {
      id: 'lv-1',
      startDate: '2026-10-05',
      endDate: '2026-10-09',
      lessonCount: 3,
      statusCounts: {
        PENDING_SUBSTITUTE: 0,
        WAITING_CONFIRMATION: 0,
        CONFIRMED: 0,
        COMPLETED: 2,
        CANCELLED: 1,
      },
    };
    const whole = {
      ...leave,
      id: 'lv-9',
      lessonCount: 2,
      statusCounts: { ...leave.statusCounts, COMPLETED: 2, CANCELLED: 0 },
    };
    await show([
      page([
        row('lv-a', { date: '2026-10-08', leave }),
        row('lv-b', { date: '2026-10-06', leave }),
        row('other', { date: '2026-10-02' }),
        row('lv-w1', { date: '2026-10-01', leave: whole }),
        row('lv-w2', { date: '2026-09-30', leave: whole }),
      ]),
    ]);

    const group = await screen.findByTestId('history-leave-lv-1');
    expect(group).toBeExpanded();
    expect(screen.getByTestId('history-leave-lv-9')).toBeCollapsed();
    expect(screen.queryByText(t.week.filters(0))).toBeNull();
    expect(group).toHaveAccessibleName(
      `Afastamento de Ana Teste, de 5 a 9 de outubro, ${t.leave.historyFiltered(2, 3)}, 2 concluídas, 1 cancelada`,
    );
    expect(
      screen.getByText(`Ter, 06/10 a qui, 08/10 · ${t.leave.historyFiltered(2, 3)}`),
    ).toBeOnTheScreen();
    expect(screen.getByText('2 concluídas · 1 cancelada')).toBeOnTheScreen();
    expect(screen.getByTestId('substitution-lv-a')).toBeOnTheScreen();
    expect(screen.getByTestId('substitution-other')).toBeOnTheScreen();

    await fireEvent.press(group);

    expect(group).toBeCollapsed();
    expect(screen.queryByTestId('substitution-lv-a')).toBeNull();
  });

  it('keeps a partial leave closed in the default 30 days, until tapped', async () => {
    const leave = {
      id: 'lv-1',
      startDate: '2026-10-05',
      endDate: '2026-10-20',
      lessonCount: 9,
      statusCounts: {
        PENDING_SUBSTITUTE: 0,
        WAITING_CONFIRMATION: 0,
        CONFIRMED: 7,
        COMPLETED: 2,
        CANCELLED: 0,
      },
    };
    await show([
      page([
        row('lv-a', { date: '2026-10-08', leave }),
        row('lv-b', { date: '2026-10-06', leave }),
      ]),
    ]);

    const group = await screen.findByTestId('history-leave-lv-1');
    expect(group).toBeCollapsed();
    expect(screen.getByText(t.week.filters(0))).toBeOnTheScreen();
    expect(screen.queryByTestId('substitution-lv-a')).toBeNull();

    await fireEvent.press(group);

    expect(group).toBeExpanded();
    expect(screen.getByTestId('substitution-lv-a')).toBeOnTheScreen();
  });

  it('keeps two leaves in a row apart (D8, C-34)', async () => {
    const leaveOf = (id: string, lessonCount: number) => ({
      id,
      startDate: '2026-10-01',
      endDate: '2026-10-09',
      lessonCount,
      statusCounts: {
        PENDING_SUBSTITUTE: 0,
        WAITING_CONFIRMATION: 0,
        CONFIRMED: 0,
        COMPLETED: lessonCount,
        CANCELLED: 0,
      },
    });
    const first = leaveOf('lv-1', 2);
    const second = leaveOf('lv-2', 1);
    await show([
      page([
        row('lv-a', { date: '2026-10-08', leave: first }),
        row('lv-b', { date: '2026-10-07', leave: first }),
        row('lv-c', { date: '2026-10-06', leave: second, requesterName: 'Cris Teste' }),
      ]),
    ]);

    expect(await screen.findByTestId('history-leave-lv-1')).toBeOnTheScreen();
    expect(screen.getByTestId('history-leave-lv-2')).toBeOnTheScreen();
    expect(screen.getByText(`Qua, 07/10 a qui, 08/10 · ${t.leave.lessons(2)}`)).toBeOnTheScreen();
    expect(screen.getByText(`Ter, 06/10 · ${t.leave.lessons(1)}`)).toBeOnTheScreen();
  });
});
