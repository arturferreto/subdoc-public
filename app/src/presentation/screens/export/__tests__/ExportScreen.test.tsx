import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react-native';

import type { ExportQuery } from '@/data/repositories/export-repository';
import type { UserRepository } from '@/data/repositories/user-repository';
import type { AcademicTerm } from '@/domain/models/academic';
import { ToastProvider } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import { shareTextFile } from '@/services/share-file';
import {
  emptyAcademicRepositories,
  fakeCatalogRepository,
  makeClass,
  makeCourse,
  makeTeacher,
} from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { ExportScreen, type ExportParams } from '../ExportScreen';

let mockParams: ExportParams = {};
jest.mock('expo-router', () => ({
  useLocalSearchParams: () => mockParams,
  useRouter: () => ({ replace: jest.fn() }),
}));
jest.mock('@/firebase', () => ({}));
let mockOnline = true;
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => mockOnline }));
jest.mock('@/services/share-file', () => ({ shareTextFile: jest.fn(async () => undefined) }));
jest.mock('@/domain/time/month-grid', () => ({
  ...jest.requireActual('@/domain/time/month-grid'),
  todayIn: () => '2026-10-13',
}));

const texts = t.export;

const defaults: ExportQuery = {
  dateFrom: '2026-09-13',
  dateTo: '2026-10-13',
  teacherId: null,
  courseId: null,
  classId: null,
  subjectId: null,
  type: null,
  statuses: null,
  includeCancelled: true,
};

async function show({
  total = 128,
  role = 'ADMIN',
  terms = [],
}: { total?: number | Error; role?: 'ADMIN' | 'TEACHER'; terms?: AcademicTerm[] } = {}) {
  const state: SessionState = {
    status: 'signedIn',
    me: makeMe({ id: 'u-ana', role, name: 'Ana Teste' }),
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
      { ...makeTeacher({ id: 'u-bia', name: 'Bia Teste' }), version: 1 },
    ]).repository,
    courses: fakeCatalogRepository([makeCourse()]).repository,
    academicTerms: fakeCatalogRepository(terms).repository,
    classes: fakeCatalogRepository([makeClass()]).repository,
  };
  const { exports } = repositories;
  exports.count.mockImplementation(async () => {
    if (total instanceof Error) throw total;
    return total;
  });
  exports.csv.mockResolvedValue({ fileName: 'substituicoes.csv', content: '\uFEFFa;b\n' });
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: Infinity } },
  });
  await render(
    <QueryClientProvider client={queryClient}>
      <SessionProvider service={service}>
        <RepositoriesProvider repositories={repositories}>
          <ToastProvider>
            <ExportScreen />
          </ToastProvider>
        </RepositoriesProvider>
      </SessionProvider>
    </QueryClientProvider>,
  );
  return exports;
}

beforeEach(() => {
  jest.clearAllMocks();
  mockOnline = true;
  mockParams = {};
});

describe('ExportScreen (ADM-11)', () => {
  it('counts the last 30 days with both modalities and the cancelled ones', async () => {
    const exports = await show();

    expect(await screen.findByText(texts.count(128), {}, { timeout: 10_000 })).toBeOnTheScreen();
    expect(exports.count).toHaveBeenCalledWith(defaults);
    expect(
      screen.getByText(texts.file('substituicoes_2026-09-13_2026-10-13.csv')),
    ).toBeOnTheScreen();
    expect(screen.getByText(texts.privacy)).toBeOnTheScreen();
    expect(screen.getByTestId('export-generate')).toBeEnabled();
  });

  it('opens on the semester up to today when there is one', async () => {
    const exports = await show({
      terms: [
        {
          id: '2026-2',
          version: 1,
          isActive: true,
          year: 2026,
          semester: 2,
          startDate: '2026-08-03',
          endDate: '2026-12-18',
        },
      ],
    });

    await screen.findByText(texts.count(128));
    expect(exports.count).toHaveBeenCalledWith({
      ...defaults,
      dateFrom: '2026-08-03',
      dateTo: '2026-10-13',
    });
  });

  it('filters by status, Cancelada leaving with the cancelled ones', async () => {
    const exports = await show();
    await screen.findByText(texts.count(128));

    await fireEvent.press(screen.getByTestId('chip-COMPLETED'));
    expect(exports.count).toHaveBeenLastCalledWith({
      ...defaults,
      statuses: ['PENDING_SUBSTITUTE', 'WAITING_CONFIRMATION', 'CONFIRMED', 'CANCELLED'],
    });

    await fireEvent.press(screen.getByTestId('chip-COMPLETED'));
    await fireEvent(screen.getByTestId('export-cancelled'), 'valueChange', false);
    expect(screen.queryByTestId('chip-CANCELLED')).toBeNull();
    expect(exports.count).toHaveBeenLastCalledWith({ ...defaults, includeCancelled: false });
  });

  it('says there is nothing to export and blocks "Gerar CSV"', async () => {
    await show({ total: 0 });

    expect(await screen.findByText(texts.noneText)).toBeOnTheScreen();
    expect(screen.getByText(texts.none)).toBeOnTheScreen();
    expect(screen.getByTestId('export-generate')).toBeDisabled();
  });

  it('counts again with one modality, and never turns both off', async () => {
    const exports = await show();
    await screen.findByText(texts.count(128));

    await fireEvent.press(screen.getByTestId('chip-ACTIVITY_APPLICATION'));
    expect(exports.count).toHaveBeenLastCalledWith({ ...defaults, type: 'CLASS_SWAP' });

    await fireEvent.press(screen.getByTestId('chip-CLASS_SWAP'));
    expect(exports.count).toHaveBeenLastCalledWith({ ...defaults, type: 'CLASS_SWAP' });

    await fireEvent.press(screen.getByTestId('chip-ACTIVITY_APPLICATION'));
    expect(exports.count).toHaveBeenLastCalledWith(defaults);
  });

  it('leaves the cancelled ones out when asked', async () => {
    const exports = await show();
    await screen.findByText(texts.count(128));

    await fireEvent(screen.getByTestId('export-cancelled'), 'valueChange', false);

    expect(exports.count).toHaveBeenLastCalledWith({ ...defaults, includeCancelled: false });
    expect(await screen.findByText(texts.count(128))).toBeOnTheScreen();
  });

  it('generates the file, shares it and tells how many', async () => {
    const exports = await show();
    await screen.findByText(texts.count(128));

    await fireEvent.press(screen.getByTestId('export-generate'));

    expect(exports.csv).toHaveBeenCalledWith(defaults);
    expect(shareTextFile).toHaveBeenCalledWith(
      'substituicoes.csv',
      '\uFEFFa;b\n',
      'text/csv',
      texts.share,
    );
    expect(await screen.findByText('Arquivo gerado: 128 registros.')).toBeOnTheScreen();
  });

  it('keeps the filters when the file fails, with a retry', async () => {
    const exports = await show();
    await screen.findByText(texts.count(128));
    exports.csv.mockRejectedValueOnce(new Error('network'));

    await fireEvent.press(screen.getByTestId('export-generate'));
    expect(await screen.findByText(texts.error)).toBeOnTheScreen();
    expect(shareTextFile).not.toHaveBeenCalled();

    await fireEvent.press(screen.getByRole('button', { name: texts.retry }));
    expect(exports.csv).toHaveBeenCalledTimes(2);
    expect(shareTextFile).toHaveBeenCalledTimes(1);
    expect(await screen.findByText('Arquivo gerado: 128 registros.')).toBeOnTheScreen();
  });

  it('needs a connection for the count and the file', async () => {
    mockOnline = false;
    const exports = await show();

    expect(screen.getByText(texts.offline)).toBeOnTheScreen();
    expect(exports.count).not.toHaveBeenCalled();
    expect(screen.queryByText(texts.counting)).toBeNull();
    expect(screen.getByTestId('export-generate')).toBeDisabled();
  });

  it('opens with the filters handed over by another screen', async () => {
    mockParams = {
      from: '2026-08-03',
      to: '2026-09-30',
      teacher: 'u-bia',
      course: 'c-alfa',
      class: 'k-2a',
      type: 'ACTIVITY_APPLICATION',
      status: 'COMPLETED,CANCELLED',
    };
    const exports = await show();

    await screen.findByText(texts.count(128));
    expect(exports.count).toHaveBeenCalledWith({
      ...defaults,
      dateFrom: '2026-08-03',
      dateTo: '2026-09-30',
      teacherId: 'u-bia',
      courseId: 'c-alfa',
      classId: 'k-2a',
      type: 'ACTIVITY_APPLICATION',
      statuses: ['COMPLETED', 'CANCELLED'],
    });
  });

  it('tells when the count fails and counts again', async () => {
    const exports = await show({ total: new Error('network') });

    expect(await screen.findByText(texts.countError)).toBeOnTheScreen();
    expect(screen.getByTestId('export-generate')).toBeDisabled();

    exports.count.mockResolvedValueOnce(12);
    await fireEvent.press(screen.getByRole('button', { name: texts.retry }));
    expect(await screen.findByText(texts.count(12))).toBeOnTheScreen();
  });

  it('shows "Sem permissão" to a teacher', async () => {
    const exports = await show({ role: 'TEACHER' });

    expect(screen.getByText(t.states.noPermissionTitle)).toBeOnTheScreen();
    expect(screen.queryByTestId('export-generate')).toBeNull();
    expect(exports.count).not.toHaveBeenCalled();
  });
});
