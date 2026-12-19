import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AccessibilityInfo } from 'react-native';
import { act, fireEvent, render, screen, within } from '@testing-library/react-native';

import { ApiError, NetworkError } from '@/data/api/errors';
import type { UserRepository } from '@/data/repositories/user-repository';
import type { ImportJob, ImportType, PickedFile } from '@/domain/models/import';
import { ToastProvider } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import { copyText } from '@/services/clipboard';
import { clearPickedFiles, discardPickedFile } from '@/services/pick-file';
import type { SessionService, SessionState } from '@/services/session';
import { shareTextFile } from '@/services/share-file';
import { emptyAcademicRepositories, fakeCatalogRepository, makeCourse } from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { ImportScreen } from '../ImportScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({
  useRouter: () => ({ push: mockPush, replace: jest.fn() }),
  useLocalSearchParams: () => ({}),
}));
jest.mock('expo-router/react-navigation', () => ({ usePreventRemove: jest.fn() }));
jest.mock('@/firebase', () => ({}));
let mockKeys = 0;
jest.mock('expo-crypto', () => ({ randomUUID: () => `key-${++mockKeys}` }));
let mockOnline = true;
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => mockOnline }));
let mockPicked: PickedFile | null = null;
jest.mock('@/services/pick-file', () => ({
  pickCsvFile: jest.fn(async () => mockPicked),
  discardPickedFile: jest.fn(),
  clearPickedFiles: jest.fn(),
}));
jest.mock('@/services/clipboard', () => ({ copyText: jest.fn(async () => undefined) }));
jest.mock('@/services/share-file', () => ({ shareTextFile: jest.fn(async () => undefined) }));

const texts = t.imports;

const file: PickedFile = {
  uri: 'file:///picked/turmas.csv',
  name: 'turmas.csv',
  size: 1200,
  mimeType: 'text/csv',
};

const job = (overrides: Partial<ImportJob> = {}): ImportJob => ({
  id: 'job-1',
  type: 'CLASSES',
  status: 'VALIDATED',
  fileName: 'turmas.csv',
  totalRows: 15,
  validRows: 15,
  errorRows: 0,
  newRows: 12,
  updateRows: 2,
  persistedRows: 0,
  preview: [
    {
      line: 1,
      data: { course_acronym: 'TI', name: '1º Ano', year: '2027' },
      action: 'CREATE',
      errors: [],
    },
  ],
  updatedAt: new Date(),
  ...overrides,
});

const errorRow = {
  line: 8,
  data: { course_acronym: 'TII', name: '2º Ano', year: '2027' },
  action: null,
  errors: [
    { column: 'course_acronym', code: 'REFERENCE_NOT_FOUND', message: 'Curso TII não existe.' },
  ],
};

async function show(role: 'ADMIN' | 'TEACHER' = 'ADMIN') {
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
    ...emptyAcademicRepositories(),
    users: {
      watchAll: (listener: { onData: (users: unknown[], fromCache: boolean) => void }) => {
        listener.onData([{ id: 'u-ana' }], false);
        return () => undefined;
      },
    } as unknown as UserRepository,
    courses: fakeCatalogRepository([makeCourse()]).repository,
  };
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: Infinity } },
  });
  await render(
    <QueryClientProvider client={queryClient}>
      <SessionProvider service={service}>
        <RepositoriesProvider repositories={repositories}>
          <ToastProvider>
            <ImportScreen />
          </ToastProvider>
        </RepositoriesProvider>
      </SessionProvider>
    </QueryClientProvider>,
  );
  return repositories.imports;
}

async function sendClasses() {
  await fireEvent.press(screen.getByTestId('import-type-CLASSES'));
  await fireEvent.press(screen.getByTestId('import-pick'));
  await fireEvent.press(screen.getByTestId('import-continue'));
}

beforeEach(() => {
  jest.clearAllMocks();
  mockOnline = true;
  mockPicked = file;
});

jest.setTimeout(60_000);

describe('ImportScreen (ADM-10, C-24)', () => {
  it('lists the types in their order, with what exists and what waits', async () => {
    await show();
    const row = (type: ImportType) => within(screen.getByTestId(`import-type-${type}`));

    expect(row('USERS').getByText(texts.registered('USERS', 1))).toBeOnTheScreen();
    expect(row('COURSES').getByText(texts.registered('COURSES', 1))).toBeOnTheScreen();
    expect(row('SUBJECTS').getByText(texts.ready)).toBeOnTheScreen();
    expect(row('SUBJECT_OFFERINGS').getByText(texts.needsFirst('CLASSES'))).toBeOnTheScreen();
    expect(
      row('TEACHING_SCHEDULES').getByText(texts.needsFirst('SUBJECT_OFFERINGS')),
    ).toBeOnTheScreen();
    expect(row('ACADEMIC_CALENDAR').getByText(texts.calendarHint)).toBeOnTheScreen();
  });

  it('shows the columns of the template with their real names', async () => {
    await show();
    await fireEvent.press(screen.getByTestId('import-type-CLASSES'));

    expect(screen.getByText('• course_acronym · sigla do curso · ex.: TI')).toBeOnTheScreen();
    expect(screen.getByText(texts.columnsHint)).toBeOnTheScreen();
    expect(screen.getByTestId('import-continue')).toBeDisabled();
  });

  it('sends the file, previews it and writes it after the confirmation', async () => {
    const imports = await show();
    imports.start.mockResolvedValue(job());
    imports.confirm.mockResolvedValue(job({ status: 'COMPLETED', persistedRows: 14 }));

    await sendClasses();
    expect(imports.start).toHaveBeenCalledWith('CLASSES', file);
    expect(await screen.findByText(texts.newRows(12))).toBeOnTheScreen();
    expect(screen.getByText(texts.unchangedRows(1))).toBeOnTheScreen();
    expect(screen.getByText('TI · 1º Ano · 2027')).toBeOnTheScreen();

    await fireEvent.press(screen.getByTestId('import-next'));
    expect(screen.getByText(texts.confirmTitle('CLASSES', 14))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.importButton));

    expect(imports.confirm).toHaveBeenCalledWith('job-1', expect.any(String));
    expect(await screen.findByText(texts.doneTitle('CLASSES', 14))).toBeOnTheScreen();
    expect(screen.getByTestId('import-next-type')).toHaveTextContent(
      texts.importNext('SUBJECT_OFFERINGS'),
    );
  });

  it('shows the lines written while the confirmation runs', async () => {
    jest.useFakeTimers();
    try {
      const imports = await show();
      imports.start.mockResolvedValue(job());
      imports.confirm.mockReturnValue(new Promise(() => undefined));
      imports.get.mockResolvedValue(job({ status: 'CONFIRMED', persistedRows: 6 }));

      await sendClasses();
      await fireEvent.press(await screen.findByTestId('import-next'));
      await fireEvent.press(screen.getByText(texts.importButton));
      expect(screen.getByText(texts.progress(0, 14))).toBeOnTheScreen();

      await act(async () => {
        jest.advanceTimersByTime(2_000);
      });
      expect(screen.getByText(texts.progress(6, 14))).toBeOnTheScreen();
      expect(imports.get).toHaveBeenCalledWith('job-1');
    } finally {
      jest.useRealTimers();
    }
  });

  it('reads the progress one request at a time on a slow network', async () => {
    jest.useFakeTimers();
    try {
      const imports = await show();
      imports.start.mockResolvedValue(job());
      imports.confirm.mockReturnValue(new Promise(() => undefined));
      imports.get.mockReturnValue(new Promise(() => undefined));

      await sendClasses();
      await fireEvent.press(await screen.findByTestId('import-next'));
      await fireEvent.press(screen.getByText(texts.importButton));
      await act(async () => {
        jest.advanceTimersByTime(7_000);
      });

      expect(imports.get).toHaveBeenCalledTimes(1);
    } finally {
      jest.useRealTimers();
    }
  });

  it('refuses a file over 10 MB before sending it', async () => {
    mockPicked = { ...file, size: 11 * 1024 * 1024 };
    await show();
    await fireEvent.press(screen.getByTestId('import-type-CLASSES'));
    await fireEvent.press(screen.getByTestId('import-pick'));

    expect(screen.getByText(texts.tooBig)).toBeOnTheScreen();
    expect(screen.getByTestId('import-continue')).toBeDisabled();
  });

  it('shows the message of an invalid file as it comes', async () => {
    const imports = await show();
    imports.start.mockRejectedValue(
      new ApiError(400, 'VALIDATION_ERROR', null, [
        { field: 'file', code: 'TOO_MANY_ROWS', message: 'O arquivo tem mais de 5.000 linhas.' },
      ]),
    );

    await sendClasses();

    expect(await screen.findByText('O arquivo tem mais de 5.000 linhas.')).toBeOnTheScreen();
    expect(screen.getByTestId('import-continue')).toBeDisabled();
  });

  it('waits the time a 429 asks for, the file still chosen', async () => {
    jest.useFakeTimers();
    try {
      const imports = await show();
      imports.start.mockRejectedValue(new ApiError(429, 'RATE_LIMITED', null, [], [], 30));

      const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibility');

      await sendClasses();
      expect(await screen.findByText(texts.rateLimited(30))).toBeOnTheScreen();
      expect(screen.getByText(file.name)).toBeOnTheScreen();
      expect(screen.getByTestId('import-continue')).toBeDisabled();

      await act(async () => {
        jest.advanceTimersByTime(10_000);
      });
      expect(screen.getByText(texts.rateLimited(20))).toBeOnTheScreen();
      await act(async () => {
        jest.advanceTimersByTime(21_000);
      });
      expect(screen.queryByText(/Muitos envios seguidos/)).toBeNull();
      expect(screen.getByTestId('import-continue')).toBeEnabled();
      expect(announce).toHaveBeenCalledTimes(1);
      expect(announce).toHaveBeenCalledWith(texts.rateLimited(30));
      expect(discardPickedFile).not.toHaveBeenCalled();
    } finally {
      jest.useRealTimers();
    }
  });

  it('goes back to the preview when the confirmation gets a 429, waiting in instants', async () => {
    const imports = await show();
    imports.start.mockResolvedValue(job());
    imports.confirm.mockRejectedValue(new ApiError(429, 'RATE_LIMITED'));

    await sendClasses();
    await fireEvent.press(await screen.findByTestId('import-next'));
    await fireEvent.press(screen.getByText(texts.importButton));

    expect(await screen.findByText(texts.rateLimitedSoon)).toBeOnTheScreen();
    expect(screen.getByText(texts.newRows(12))).toBeOnTheScreen();
    expect(screen.getByTestId('import-next')).toBeDisabled();
    expect(imports.get).not.toHaveBeenCalled();
  });

  it('keeps the file while offline and waits for the connection', async () => {
    mockOnline = false;
    await show();
    await fireEvent.press(screen.getByTestId('import-type-CLASSES'));
    await fireEvent.press(screen.getByTestId('import-pick'));

    expect(screen.getByText(texts.offline)).toBeOnTheScreen();
    expect(screen.getByText(texts.waitingConnection)).toBeOnTheScreen();
    expect(screen.getByTestId('import-continue')).toBeDisabled();
  });

  it('lists the lines with errors and copies the report', async () => {
    const imports = await show();
    imports.start.mockResolvedValue(job({ validRows: 13, errorRows: 2 }));
    imports.rows.mockResolvedValue({ items: [errorRow], nextCursor: null });

    await sendClasses();
    await fireEvent.press(await screen.findByTestId('import-next'));

    expect(await screen.findByText('Linha 8 · course_acronym')).toBeOnTheScreen();
    expect(screen.getByText(texts.errorsTitle(2))).toBeOnTheScreen();
    expect(imports.rows).toHaveBeenCalledWith('job-1', true, null);
    expect(screen.queryByText(texts.importButton)).toBeNull();

    await fireEvent.press(screen.getByTestId('import-copy-report'));
    expect(await screen.findByText(texts.reportCopied)).toBeOnTheScreen();
    expect(copyText).toHaveBeenCalledWith('Linha 8 · course_acronym: Curso TII não existe.');

    await fireEvent.press(screen.getByTestId('import-send-fixed'));
    expect(screen.getByTestId('import-pick')).toBeOnTheScreen();
  });

  it('offers only another file when every line has an error', async () => {
    const imports = await show();
    imports.start.mockResolvedValue(
      job({ validRows: 0, errorRows: 15, newRows: 0, updateRows: 0 }),
    );
    imports.rows.mockResolvedValue({ items: [errorRow], nextCursor: null });

    await sendClasses();
    await fireEvent.press(await screen.findByTestId('import-next'));

    expect(await screen.findByText(texts.sendAnother)).toBeOnTheScreen();
    expect(screen.queryByText(texts.importButton)).toBeNull();
  });

  it('goes back to the errors when the data changed since the check', async () => {
    const imports = await show();
    imports.start.mockResolvedValue(job());
    imports.confirm.mockRejectedValue(new ApiError(409, 'IMPORT_HAS_ERRORS'));
    imports.get.mockResolvedValue(job({ validRows: 14, errorRows: 1 }));
    imports.rows.mockResolvedValue({ items: [errorRow], nextCursor: null });

    await sendClasses();
    await fireEvent.press(await screen.findByTestId('import-next'));
    await fireEvent.press(screen.getByText(texts.importButton));

    expect(await screen.findByText(texts.changedSince)).toBeOnTheScreen();
    expect(await screen.findByText('Linha 8 · course_acronym')).toBeOnTheScreen();
  });

  it('continues a write that stopped midway, with a new attempt', async () => {
    const imports = await show();
    imports.start.mockResolvedValue(job());
    imports.confirm
      .mockRejectedValueOnce(new NetworkError())
      .mockResolvedValueOnce(job({ status: 'COMPLETED', persistedRows: 14 }));
    imports.get.mockResolvedValue(job({ status: 'FAILED', persistedRows: 9 }));

    await sendClasses();
    await fireEvent.press(await screen.findByTestId('import-next'));
    await fireEvent.press(screen.getByText(texts.importButton));

    expect(await screen.findByText(texts.partialTitle)).toBeOnTheScreen();
    expect(screen.getByText(texts.partialText('CLASSES', 9, 14))).toBeOnTheScreen();

    await fireEvent.press(screen.getByTestId('import-retry'));
    expect(await screen.findByText(texts.doneTitle('CLASSES', 14))).toBeOnTheScreen();
    const [first, second] = imports.confirm.mock.calls.map((call) => call[1]);
    expect(second).not.toBe(first);
  });

  it('says it does not know when the job cannot be read after a failure', async () => {
    const imports = await show();
    imports.start.mockResolvedValue(job());
    imports.confirm.mockRejectedValue(new NetworkError());
    imports.get.mockRejectedValue(new NetworkError());

    await sendClasses();
    await fireEvent.press(await screen.findByTestId('import-next'));
    await fireEvent.press(screen.getByText(texts.importButton));

    expect(await screen.findByText(texts.failedUnknown)).toBeOnTheScreen();
  });

  it('follows a write the server still runs, and waits 5 minutes to confirm again', async () => {
    const imports = await show();
    imports.start.mockResolvedValue(job());
    imports.confirm.mockRejectedValue(new NetworkError());
    imports.get.mockResolvedValue(job({ status: 'CONFIRMED', persistedRows: 6 }));

    await sendClasses();
    await fireEvent.press(await screen.findByTestId('import-next'));
    await fireEvent.press(screen.getByText(texts.importButton));

    expect(await screen.findByText(texts.busyText)).toBeOnTheScreen();
    expect(screen.getByText(texts.progress(6, 14))).toBeOnTheScreen();
    expect(screen.getByTestId('import-retry')).toBeDisabled();
  });

  it('confirms again a write that stopped on the server for more than 5 minutes', async () => {
    const imports = await show();
    imports.start.mockResolvedValue(job());
    imports.confirm
      .mockRejectedValueOnce(new NetworkError())
      .mockResolvedValueOnce(job({ status: 'COMPLETED', persistedRows: 14 }));
    imports.get.mockResolvedValue(
      job({ status: 'CONFIRMED', persistedRows: 6, updatedAt: new Date(Date.now() - 6 * 60_000) }),
    );

    await sendClasses();
    await fireEvent.press(await screen.findByTestId('import-next'));
    await fireEvent.press(screen.getByText(texts.importButton));

    expect(await screen.findByText(texts.busyText)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('import-retry'));
    expect(await screen.findByText(texts.doneTitle('CLASSES', 14))).toBeOnTheScreen();
    expect(imports.confirm).toHaveBeenCalledTimes(2);
  });

  it('removes the picked copy once it is sent, and any left when the screen closes', async () => {
    const imports = await show();
    imports.start.mockResolvedValue(job());

    await sendClasses();
    await screen.findByTestId('import-next');
    expect(discardPickedFile).toHaveBeenCalledWith(file);

    await screen.unmount();
    expect(clearPickedFiles).toHaveBeenCalled();
  });

  it('shares the template, and tells when it cannot', async () => {
    const imports = await show();
    imports.template.mockResolvedValueOnce({ fileName: 'modelo_turmas.csv', content: 'a;b' });
    await fireEvent.press(screen.getByTestId('import-type-CLASSES'));

    await fireEvent.press(screen.getByTestId('import-template'));
    expect(shareTextFile).toHaveBeenCalledWith(
      'modelo_turmas.csv',
      'a;b',
      'text/csv',
      t.export.share,
    );

    imports.template.mockRejectedValueOnce(new NetworkError());
    await fireEvent.press(screen.getByTestId('import-template'));
    expect(await screen.findByText(texts.templateError)).toBeOnTheScreen();
  });

  it('shows "Sem permissão" to a teacher', async () => {
    await show('TEACHER');

    expect(screen.getByText(t.states.noPermissionTitle)).toBeOnTheScreen();
  });
});
