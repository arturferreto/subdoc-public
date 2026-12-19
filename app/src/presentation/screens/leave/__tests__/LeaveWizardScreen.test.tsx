import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { router, Stack } from 'expo-router';
import { renderRouter } from 'expo-router/testing-library';
import { Text } from 'react-native';

import type { UserRepository } from '@/data/repositories/user-repository';
import { NetworkError } from '@/domain/errors';
import type { CalendarEvent, DirectoryTeacher } from '@/domain/models/academic';
import type { LeaveLesson, LeaveLessonResult, LeavePeriod } from '@/domain/models/leave';
import type { Candidate } from '@/domain/models/substitution';
import { ToastProvider } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import {
  emptyAcademicRepositories,
  fakeCatalogRepository,
  fakeLeaveRepository,
  fakeSubstitutionRepository,
  makeTeacher,
} from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { LeaveWizardScreen } from '../LeaveWizardScreen';

jest.mock('@/firebase', () => ({}));
jest.mock('@/domain/time/month-grid', () => ({
  ...jest.requireActual('@/domain/time/month-grid'),
  todayIn: () => '2026-10-30',
}));
let mockOnline = true;
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => mockOnline }));
let mockKeys = 0;
jest.mock('@/data/api/concurrency', () => ({
  ...jest.requireActual('@/data/api/concurrency'),
  newIdempotencyKey: () => `key-${++mockKeys}`,
}));

const texts = t.leave;

const slot = (id: string, startTime: string, endTime: string, order: number) => ({
  id,
  name: `${order}º`,
  shift: 'MORNING' as const,
  startTime,
  endTime,
  order,
});
const p1 = slot('p1', '07:30', '08:20', 1);
const p2 = slot('p2', '08:20', '09:10', 2);
const p3 = slot('p3', '09:10', '10:00', 3);
const p4 = slot('p4', '10:20', '11:10', 4);
const p5 = slot('p5', '11:10', '12:00', 5);
const p6 = slot('p6', '13:30', '14:20', 6);
const p7 = slot('p7', '14:20', '15:10', 7);

const lesson = (
  date: string,
  subjectName: string,
  className: string,
  timeSlots: LeaveLesson['timeSlots'],
  openSubstitutionId: string | null = null,
): LeaveLesson => ({
  date,
  offeringId: `o-${subjectName}-${className}`,
  subjectName,
  classId: `k-${className}`,
  className,
  courseId: 'c-1',
  courseName: 'Curso Teste',
  timeSlots,
  openSubstitutionId,
});

const LESSONS: LeaveLesson[] = [
  lesson('2026-11-03', 'Matemática II', '2º Ano Teste', [p2, p3]),
  lesson('2026-11-03', 'Matemática I', '1º Ano Teste', [p6]),
  lesson('2026-11-04', 'Matemática III', '3º Ano Teste', [p4, p5]),
  lesson('2026-11-05', 'Matemática II', '2º Ano Teste', [p2], 'sub-open'),
  lesson('2026-11-05', 'Matemática I', '1º Ano Teste', [p6, p7]),
  lesson('2026-11-06', 'Matemática II', '2º Ano Teste', [p1]),
  lesson('2026-11-07', 'Matemática I', '1º Ano Teste', [p2, p3]),
];

const EVENTS: CalendarEvent[] = [
  {
    id: 'e-finados',
    version: 1,
    isActive: true,
    type: 'HOLIDAY',
    startDate: '2026-11-02',
    endDate: '2026-11-02',
    description: 'Finados',
    followsWeekday: null,
  },
  {
    id: 'e-sabado',
    version: 1,
    isActive: true,
    type: 'SCHOOL_SATURDAY',
    startDate: '2026-11-07',
    endDate: '2026-11-07',
    description: 'Sábado letivo',
    followsWeekday: 'MONDAY',
  },
];

const BRUNO: Candidate = {
  id: 'u-bruno',
  name: 'Bruno Teste',
  email: 'bruno@school.example',
  photoUrl: null,
  available: true,
  conflict: null,
};

const done = (id: string): LeaveLessonResult => ({
  outcome: 'DONE',
  substitutionId: id,
  dropped: null,
  droppedTeacherName: null,
  problem: null,
});

function setup(role: 'TEACHER' | 'ADMIN', period: LeavePeriod) {
  const state: SessionState = {
    status: 'signedIn',
    me: makeMe({ id: 'u-carla', name: 'Carla Teste', role }),
    offline: false,
    notificationPrompt: false,
  };
  const service = {
    getState: () => state,
    subscribe: () => () => undefined,
    handleApiError: jest.fn(() => false),
  } as unknown as SessionService;
  const leaves = fakeLeaveRepository();
  leaves.period.mockResolvedValue(period);
  const substitutions = fakeSubstitutionRepository();
  substitutions.candidates.mockResolvedValue([BRUNO]);
  const directory = fakeCatalogRepository<DirectoryTeacher & { version: number }>([
    { ...makeTeacher({ id: 'u-ana', name: 'Ana Teste', email: 'ana@school.example' }), version: 1 },
  ]);
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const routes = {
    _layout: () => (
      <QueryClientProvider client={queryClient}>
        <SessionProvider service={service}>
          <RepositoriesProvider
            repositories={{
              users: {} as UserRepository,
              ...emptyAcademicRepositories(),
              teacherDirectory: directory.repository,
              calendarEvents: fakeCatalogRepository<CalendarEvent>(EVENTS).repository,
              substitutions,
              leaves,
            }}
          >
            <ToastProvider>
              <Stack />
            </ToastProvider>
          </RepositoriesProvider>
        </SessionProvider>
      </QueryClientProvider>
    ),
    index: () => <Text>home</Text>,
    'leaves/new': LeaveWizardScreen,
    'leaves/[id]': () => <Text>leave detail</Text>,
    'substitutions/[id]/index': () => <Text>detail</Text>,
  };
  return { routes, leaves, substitutions, queryClient };
}

async function start(
  role: 'TEACHER' | 'ADMIN' = 'TEACHER',
  period: LeavePeriod = { lessons: LESSONS, commitments: [] },
) {
  const context = setup(role, period);
  await renderRouter(context.routes, { initialUrl: '/leaves/new' });
  return context;
}

async function pick(field: string, date: string, next = false) {
  await fireEvent.press(await screen.findByTestId(field));
  if (next) await fireEvent.press(screen.getByTestId('calendar-next'));
  await fireEvent.press(screen.getByTestId(`day-${date}`));
  await fireEvent.press(screen.getByTestId('calendar-confirm'));
}

async function toPeriod() {
  await pick('leave-from', '2026-11-02', true);
  await pick('leave-to', '2026-11-07');
  await screen.findByTestId('leave-period-summary');
}

async function toReview() {
  await toPeriod();
  await fireEvent.press(screen.getByTestId('leave-continue'));
  await fireEvent.changeText(
    screen.getByTestId('leave-justification'),
    'Licença para capacitação.',
  );
  await fireEvent.press(screen.getByTestId('leave-continue'));
  await fireEvent.press(screen.getByText(t.newSubstitution.declarationAccept));
  await screen.findByText(texts.reviewTitle);
}

beforeEach(() => {
  mockOnline = true;
  mockKeys = 0;
});

jest.setTimeout(60_000);

describe('the leave wizard (V-04)', () => {
  it('reads the lessons of the period and says what it takes and leaves out', async () => {
    const { leaves } = await start('TEACHER', {
      lessons: LESSONS,
      commitments: [
        {
          substitutionId: 'sub-9',
          status: 'CONFIRMED',
          side: 'MAIN',
          date: '2026-11-04',
          startTime: '13:30',
          endTime: '15:10',
          subjectName: 'Física I',
          className: '1º Ano Teste',
          teacherName: 'Eduarda Teste',
        },
      ],
    });

    await toPeriod();

    expect(leaves.period).toHaveBeenCalledWith('u-carla', '2026-11-02', '2026-11-07');
    expect(screen.getByText(texts.summarySelf(6, 5))).toBeOnTheScreen();
    expect(screen.getByText('Ter, 03/11 a sáb, 07/11 · 10 períodos')).toBeOnTheScreen();
    expect(screen.getByText('Seg, 02/11: feriado (Finados). Fica de fora.')).toBeOnTheScreen();
    expect(
      screen.getByText('Sáb, 07/11: sábado letivo com a grade de segunda. Entra.'),
    ).toBeOnTheScreen();
    expect(
      screen.getByText('Qui, 05/11, 08:20–09:10: já tem uma substituição aberta. Fica de fora.'),
    ).toBeOnTheScreen();
    expect(screen.getByText(texts.commitmentsSelf(1))).toBeOnTheScreen();
    expect(
      screen.getByText('Qua, 04/11 · 13:30–15:10 · Física I · 1º Ano Teste, de Eduarda Teste.'),
    ).toBeOnTheScreen();
    expect(screen.getByTestId('leave-continue')).toBeEnabled();
  });

  it('takes at most 30 days and reads nothing past it', async () => {
    const { leaves } = await start();

    await pick('leave-from', '2026-11-02', true);
    await fireEvent.press(screen.getByTestId('leave-to'));
    await fireEvent.press(screen.getByTestId('calendar-next'));
    await fireEvent.press(screen.getByTestId('day-2026-12-02'));
    await fireEvent.press(screen.getByTestId('calendar-confirm'));

    expect(await screen.findByText(texts.tooLong)).toBeOnTheScreen();
    expect(leaves.period).not.toHaveBeenCalled();
    expect(screen.getByTestId('leave-continue')).toBeDisabled();
  });

  it('says there is no lesson to take', async () => {
    await start('TEACHER', { lessons: [], commitments: [] });

    await pick('leave-from', '2026-11-02', true);
    await pick('leave-to', '2026-11-02');

    expect(await screen.findByText(texts.emptyTitleSelf)).toBeOnTheScreen();
    expect(screen.getByTestId('leave-continue')).toBeDisabled();
  });

  it('asks the justification and the declaration once for the whole leave (D2)', async () => {
    await start();
    await toPeriod();
    await fireEvent.press(screen.getByTestId('leave-continue'));

    await fireEvent.press(screen.getByTestId('leave-continue'));
    expect(screen.getByText(t.newSubstitution.justificationRequired)).toBeOnTheScreen();

    await fireEvent.changeText(screen.getByTestId('leave-justification'), 'Licença.');
    await fireEvent.press(screen.getByTestId('leave-continue'));
    expect(
      screen.getByText(new RegExp(texts.declarationScope(6).replace(/[()]/g, '.'))),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.newSubstitution.declarationAccept));

    expect(await screen.findByText(texts.reviewTitle)).toBeOnTheScreen();
  });

  it('needs a decision for each lesson; the shortcut fills only the missing ones (D3)', async () => {
    const { substitutions } = await start();
    await toReview();

    expect(screen.getByText(texts.missing(6))).toBeOnTheScreen();
    expect(screen.getByTestId('leave-continue')).toBeDisabled();
    expect(substitutions.candidates).not.toHaveBeenCalled();

    await fireEvent.press(
      screen.getAllByRole('button', { name: /^Escolher: Ter, 03\/11, 08:20–10:00/ })[0]!,
    );
    await fireEvent.press(await screen.findByTestId('candidate-u-bruno'));
    await fireEvent.press(screen.getByTestId('leave-editor-use'));

    expect(await screen.findByText('Bruno Teste')).toBeOnTheScreen();
    expect(substitutions.candidates).toHaveBeenCalledTimes(1);
    expect(screen.getByText(texts.laterRest(5))).toBeOnTheScreen();

    await fireEvent.press(screen.getByTestId('leave-later-all'));
    expect(screen.getByText(texts.allDecided(6))).toBeOnTheScreen();
    expect(screen.getByText('Bruno Teste')).toBeOnTheScreen();
    expect(screen.queryByTestId('leave-later-all')).toBeNull();
    expect(screen.getByTestId('leave-continue')).toBeEnabled();
    expect(screen.getByText(texts.outsideTag)).toBeOnTheScreen();
  });

  it('registers every lesson with one key and opens the leave', async () => {
    const { leaves, queryClient } = await start();
    const invalidate = jest.spyOn(queryClient, 'invalidateQueries');
    leaves.create.mockResolvedValue({
      leave: { id: 'lv-1', startDate: '2026-11-02', endDate: '2026-11-07' },
      results: [done('s1'), done('s2'), done('s3'), done('s4'), done('s5'), done('s6')],
    });
    await toReview();
    await fireEvent.press(
      screen.getAllByRole('button', { name: /^Escolher: Ter, 03\/11, 08:20–10:00/ })[0]!,
    );
    await fireEvent.press(await screen.findByTestId('candidate-u-bruno'));
    await fireEvent.press(screen.getByTestId('leave-editor-use'));
    await fireEvent.press(await screen.findByTestId('leave-later-all'));
    await fireEvent.press(screen.getByTestId('leave-continue'));

    expect(screen.getByText(texts.summaryTitle)).toBeOnTheScreen();
    expect(screen.getByText('Bruno Teste · 1 aula (ter, 03/11)')).toBeOnTheScreen();
    expect(screen.getByText(texts.registerCount(6))).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('leave-submit'));

    await waitFor(() => expect(leaves.create).toHaveBeenCalledTimes(1));
    const [input, key] = leaves.create.mock.calls[0]!;
    expect(key).toBe('key-1');
    expect(input.requesterId).toBeNull();
    expect(input.lessons).toHaveLength(6);
    expect(input.lessons[0]).toMatchObject({ substituteId: 'u-bruno', classSwap: null });
    expect(input.lessons[1]).toMatchObject({ substituteId: null, classSwap: null });
    expect(await screen.findByText('leave detail')).toBeOnTheScreen();
    expect(screen.getByText(texts.created(6, 1))).toBeOnTheScreen();
    expect(invalidate.mock.calls.map(([filters]) => filters?.queryKey)).toEqual([
      ['history'],
      ['dashboard'],
      ['dashboard-pending'],
    ]);
  });

  it('tries again with the same key after the network failed (C-33)', async () => {
    const { leaves } = await start();
    leaves.create.mockRejectedValueOnce(new NetworkError(new Error('timeout')));
    leaves.create.mockResolvedValueOnce({
      leave: { id: 'lv-1', startDate: '2026-11-02', endDate: '2026-11-07' },
      results: [done('s1'), done('s2'), done('s3'), done('s4'), done('s5'), done('s6')],
    });
    await toReview();
    await fireEvent.press(screen.getByTestId('leave-later-all'));
    await fireEvent.press(screen.getByTestId('leave-continue'));
    await fireEvent.press(screen.getByTestId('leave-submit'));

    expect(await screen.findByText(texts.networkHint)).toBeOnTheScreen();
    expect(screen.queryByText(t.newSubstitution.nothingSaved)).toBeNull();
    await fireEvent.press(screen.getByText(t.newSubstitution.tryAgain));

    expect(await screen.findByText('leave detail')).toBeOnTheScreen();
    expect(leaves.create.mock.calls.map((call) => call[1])).toEqual(['key-1', 'key-1']);
  });

  it('stays to review when no lesson was created, then sends another body with a new key', async () => {
    const { leaves } = await start();
    const failed: LeaveLessonResult = {
      outcome: 'FAILED',
      substitutionId: null,
      dropped: null,
      droppedTeacherName: null,
      problem: {
        code: 'SCHEDULE_CONFLICT',
        validation: {
          conflicts: [
            {
              code: 'DUPLICATE_SUBSTITUTION',
              side: 'MAIN',
              teacher_name: 'Rafael Teste',
              class_name: '2º Ano Teste',
              date: '2026-11-03',
              start_time: '08:20',
              end_time: '10:00',
              conflicting_substitution_id: 'sub-open',
            },
          ],
          fieldErrors: [],
        },
      },
    };
    leaves.create
      .mockResolvedValueOnce({ leave: null, results: Array(6).fill(failed) })
      .mockResolvedValueOnce({
        leave: { id: 'lv-1', startDate: '2026-11-02', endDate: '2026-11-07' },
        results: [done('s1'), done('s2'), done('s3'), done('s4'), done('s5'), done('s6')],
      });
    await toReview();
    await fireEvent.press(screen.getByTestId('leave-later-all'));
    await fireEvent.press(screen.getByTestId('leave-continue'));
    await fireEvent.press(screen.getByTestId('leave-submit'));

    expect(await screen.findByText(texts.resultTitle(0, 6))).toBeOnTheScreen();
    expect(screen.getByText(texts.failedTitle(6))).toBeOnTheScreen();
    expect(screen.getByText(texts.seeClassSubstitution)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.reviewAgain));

    expect(await screen.findByText(texts.reviewTitle)).toBeOnTheScreen();
    await fireEvent.press(
      screen.getAllByRole('button', { name: /^Alterar: Ter, 03\/11, 08:20–10:00/ })[0]!,
    );
    await fireEvent.press(await screen.findByTestId('candidate-u-bruno'));
    await fireEvent.press(screen.getByTestId('leave-editor-use'));
    await fireEvent.press(await screen.findByTestId('leave-continue'));
    await fireEvent.press(screen.getByTestId('leave-submit'));

    expect(await screen.findByText('leave detail')).toBeOnTheScreen();
    expect(leaves.create.mock.calls.map((call) => call[1])).toEqual(['key-1', 'key-2']);
  });

  it('offers swap lessons only outside the leave (D5), and the back walks the swap', async () => {
    const context = setup('TEACHER', { lessons: LESSONS, commitments: [] });
    context.substitutions.occurrences.mockResolvedValue([
      lesson('2026-11-05', 'Física I', '2º Ano Teste', [p4, p5]),
      lesson('2026-11-10', 'Física I', '2º Ano Teste', [p4, p5]),
    ]);
    await renderRouter(context.routes, { initialUrl: '/' });
    await act(async () => router.push('/leaves/new'));
    await toReview();

    await fireEvent.press(
      screen.getAllByRole('button', { name: /^Escolher: Ter, 03\/11, 08:20–10:00/ })[0]!,
    );
    await fireEvent.press(await screen.findByTestId('leave-mode-swap'));
    await fireEvent.press(await screen.findByTestId('candidate-u-bruno'));
    await fireEvent.press(screen.getByTestId('leave-editor-use'));

    expect(await screen.findByText(texts.swapOutsideSelf('02/11', '07/11'))).toBeOnTheScreen();
    expect(
      await screen.findByTestId('swap-lesson-2026-11-10-o-Física I-2º Ano Teste-p4'),
    ).toBeOnTheScreen();
    expect(screen.queryByTestId('swap-lesson-2026-11-05-o-Física I-2º Ano Teste-p4')).toBeNull();

    await act(async () => router.back());
    expect(await screen.findByTestId('candidate-u-bruno')).toBeOnTheScreen();
    expect(screen.queryByText(texts.swapOutsideSelf('02/11', '07/11'))).toBeNull();

    await act(async () => router.back());
    expect(await screen.findByText(texts.reviewTitle)).toBeOnTheScreen();
  });

  it('says why there is no swap lesson when all fall inside the leave (D5 and M-03)', async () => {
    const { substitutions } = await start();
    substitutions.occurrences.mockResolvedValue([
      lesson('2026-11-05', 'Física I', '2º Ano Teste', [p4, p5]),
    ]);
    await toReview();

    await fireEvent.press(
      screen.getAllByRole('button', { name: /^Escolher: Ter, 03\/11, 08:20–10:00/ })[0]!,
    );
    await fireEvent.press(await screen.findByTestId('leave-mode-swap'));
    await fireEvent.press(await screen.findByTestId('candidate-u-bruno'));
    await fireEvent.press(screen.getByTestId('leave-editor-use'));

    expect(
      await screen.findByText(texts.swapInsideTitle('Bruno Teste', '2º Ano Teste', '30/11')),
    ).toBeOnTheScreen();
    expect(screen.getByText(texts.swapInsideText)).toBeOnTheScreen();
  });

  it('lets an ADMIN register on behalf of a teacher with lessons (M-08)', async () => {
    const { leaves } = await start('ADMIN');

    await fireEvent.press(await screen.findByTestId('leave-teacher'));
    await fireEvent.press(screen.getByTestId('option-u-ana'));
    await toPeriod();

    expect(leaves.period).toHaveBeenCalledWith('u-ana', '2026-11-02', '2026-11-07');
    expect(screen.getByText(texts.summaryOther('Ana Teste', 6, 5))).toBeOnTheScreen();

    await fireEvent.press(screen.getByTestId('leave-continue'));
    await fireEvent.changeText(screen.getByTestId('leave-justification'), 'Licença.');
    await fireEvent.press(screen.getByTestId('leave-continue'));
    await fireEvent.press(screen.getByText(t.newSubstitution.declarationAccept));
    await fireEvent.press(await screen.findByTestId('leave-later-all'));
    await fireEvent.press(screen.getByTestId('leave-continue'));
    await fireEvent.press(screen.getByTestId('leave-submit'));

    await waitFor(() => expect(leaves.create).toHaveBeenCalledTimes(1));
    expect(leaves.create.mock.calls[0]![0].requesterId).toBe('u-ana');
  });
});
