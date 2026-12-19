import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { router, Stack } from 'expo-router';
import { renderRouter } from 'expo-router/testing-library';
import { Text } from 'react-native';

import type { UserRepository } from '@/data/repositories/user-repository';
import { ApiError, NetworkError } from '@/domain/errors';
import type { DirectoryTeacher } from '@/domain/models/academic';
import type { ScheduleOccurrence } from '@/domain/models/substitution';
import { ToastProvider } from '@/presentation/components';
import { messageForCode, t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import {
  emptyAcademicRepositories,
  fakeCatalogRepository,
  fakeSubstitutionRepository,
  makeTeacher,
} from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { NewSubstitutionScreen } from '../NewSubstitutionScreen';

jest.mock('@/firebase', () => ({}));
jest.mock('@/domain/time/month-grid', () => ({
  ...jest.requireActual('@/domain/time/month-grid'),
  todayIn: () => '2026-10-13',
}));
let mockOnline = true;
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => mockOnline }));
let mockKeys = 0;
jest.mock('@/data/api/concurrency', () => ({
  ...jest.requireActual('@/data/api/concurrency'),
  newIdempotencyKey: () => `key-${++mockKeys}`,
}));

const texts = t.newSubstitution;

const lesson: ScheduleOccurrence = {
  date: '2026-10-14',
  offeringId: 'k-2a__s-mat',
  subjectName: 'Matemática II',
  classId: 'k-2a',
  className: '2º Ano Alfa',
  courseId: 'c-alfa',
  courseName: 'Curso Técnico Alfa',
  timeSlots: [
    { id: 's2', name: '2º', shift: 'MORNING', startTime: '08:20', endTime: '09:10', order: 2 },
    { id: 's3', name: '3º', shift: 'MORNING', startTime: '09:10', endTime: '10:00', order: 3 },
  ],
};

function setup(role: 'TEACHER' | 'ADMIN', occurrences: ScheduleOccurrence[] = [lesson]) {
  const state: SessionState = {
    status: 'signedIn',
    me: makeMe({ id: 'u-me', name: 'Ana Teste', role }),
    offline: false,
    notificationPrompt: false,
  };
  const service = {
    getState: () => state,
    subscribe: () => () => undefined,
    handleApiError: jest.fn(() => false),
  } as unknown as SessionService;
  const substitutions = fakeSubstitutionRepository(occurrences);
  const directory = fakeCatalogRepository<DirectoryTeacher & { version: number }>([
    { ...makeTeacher({ id: 'u-bia', name: 'Bia Teste', email: 'bia@school.example' }), version: 1 },
    { ...makeTeacher({ id: 'u-noa', name: 'Noa Teste', hasSchedule: false }), version: 1 },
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
              substitutions,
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
    'substitutions/new': NewSubstitutionScreen,
    'substitutions/[id]/index': () => <Text>detail</Text>,
  };
  return { routes, substitutions };
}

async function start(role: 'TEACHER' | 'ADMIN' = 'TEACHER', occurrences?: ScheduleOccurrence[]) {
  const context = setup(role, occurrences);
  await renderRouter(context.routes, { initialUrl: '/substitutions/new' });
  return context;
}

async function fillLesson() {
  await screen.findByText(texts.daysSelf('Matemática II', '2º Ano Alfa', 'quarta'));
  await fireEvent.press(screen.getByTestId('chip-2026-10-14'));
  await fireEvent.press(screen.getByTestId('slot-s2'));
  await fireEvent.press(screen.getByTestId('slot-s3'));
  await waitFor(() => expect(screen.getByTestId('continue')).toBeEnabled());
}

async function toReview() {
  await fillLesson();
  await fireEvent.press(screen.getByTestId('continue'));
  await fireEvent.press(screen.getByTestId('mode-activity'));
  await fireEvent.press(screen.getByText(texts.declarationAccept));
  await fireEvent.press(screen.getByTestId('continue'));
  await fireEvent.press(screen.getByTestId('substitute-later'));
}

beforeEach(() => {
  mockOnline = true;
});

jest.setTimeout(60_000);

describe('SUB-03 as TEACHER', () => {
  it('no longer offers the leave in the first step: the button asks first (V-06, 1A)', async () => {
    await start();
    await screen.findByText(texts.daysSelf('Matemática II', '2º Ano Alfa', 'quarta'));

    expect(screen.queryByText(/afastamento/i)).toBeNull();
  });

  it('reads the next 4 weeks of the own timetable and fills the only course, class and subject', async () => {
    const { substitutions } = await start();

    await screen.findByText(texts.daysSelf('Matemática II', '2º Ano Alfa', 'quarta'));
    expect(substitutions.occurrences).toHaveBeenCalledWith('u-me', '2026-10-13', '2026-11-09');
    expect(screen.getByText(texts.requesterSelf('Ana Teste'))).toBeOnTheScreen();
    expect(screen.getByText('Curso Técnico Alfa')).toBeOnTheScreen();
    expect(screen.getByText('Matemática II')).toBeOnTheScreen();
    expect(screen.getByTestId('continue')).toBeDisabled();
  });

  it('registers with the declaration, without substitute, and opens the detail with a toast', async () => {
    const { substitutions } = await start();
    await toReview();

    expect(screen.getByText(texts.declaredSelf)).toBeOnTheScreen();
    expect(screen.getByText('quarta-feira, 14/10/2026 · 08:20–10:00')).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByTestId('justification'), 'Formação fora do campus.');
    expect(screen.getByText(texts.counter(24))).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('submit'));

    expect(substitutions.create).toHaveBeenCalledWith(
      {
        requesterId: null,
        offeringId: 'k-2a__s-mat',
        date: '2026-10-14',
        timeSlotIds: ['s2', 's3'],
        justification: 'Formação fora do campus.',
        substituteId: null,
      },
      expect.any(String),
    );
    expect(await screen.findByText('detail')).toBeOnTheScreen();
    expect(
      screen.getByText('Substituição registrada. Aviso enviado à Direção de Ensino.'),
    ).toBeOnTheScreen();
  });

  it('leaves through the navigation itself, never the router queue (release crash on Android)', async () => {
    const replace = jest.spyOn(router, 'replace');
    const back = jest.spyOn(router, 'back');
    await start();
    await toReview();
    await fireEvent.changeText(screen.getByTestId('justification'), 'Formação.');
    await fireEvent.press(screen.getByTestId('submit'));

    expect(await screen.findByText('detail')).toBeOnTheScreen();
    expect(replace).not.toHaveBeenCalled();
    expect(back).not.toHaveBeenCalled();
    replace.mockRestore();
    back.mockRestore();
  });

  it('asks for the justification before sending (§20)', async () => {
    const { substitutions } = await start();
    await toReview();

    await fireEvent.press(screen.getByTestId('submit'));

    expect(screen.getByText(texts.justificationRequired)).toBeOnTheScreen();
    expect(substitutions.create).not.toHaveBeenCalled();
  });

  it('says on the date field when the subject has no lesson that day', async () => {
    await start();
    await screen.findByText(texts.daysSelf('Matemática II', '2º Ano Alfa', 'quarta'));

    await fireEvent.press(screen.getByTestId('chip-2026-10-13'));

    expect(
      screen.getByText(texts.noLessonSelf('Matemática II', '2º Ano Alfa', 'às terças', 'quarta')),
    ).toBeOnTheScreen();
    expect(screen.getByTestId('continue')).toBeDisabled();
  });

  it('checks the only time slot of the day by itself', async () => {
    await start('TEACHER', [{ ...lesson, timeSlots: [lesson.timeSlots[0]!] }]);
    await screen.findByText(texts.daysSelf('Matemática II', '2º Ano Alfa', 'quarta'));

    await fireEvent.press(screen.getByTestId('chip-2026-10-14'));

    expect(screen.getByTestId('slot-s2')).toBeChecked();
    await waitFor(() => expect(screen.getByTestId('continue')).toBeEnabled());
  });

  it('shows the empty state to a teacher without lessons in the timetable', async () => {
    await start('TEACHER', []);

    expect(await screen.findByText(texts.noScheduleSelfTitle)).toBeOnTheScreen();
  });

  it('keeps the modality unchosen when the declaration is refused (§27)', async () => {
    await start();
    await fillLesson();
    await fireEvent.press(screen.getByTestId('continue'));

    await fireEvent.press(screen.getByTestId('mode-activity'));
    await fireEvent.press(screen.getAllByText(texts.back).at(-1)!);

    expect(screen.queryByText(texts.declarationAccepted)).toBeNull();
    expect(screen.getByTestId('continue')).toBeDisabled();
  });

  it('turns a 409 into the sheet and goes back to the lesson (§40)', async () => {
    const { substitutions } = await start();
    substitutions.create.mockRejectedValueOnce(
      new ApiError(
        409,
        'SCHEDULE_CONFLICT',
        null,
        [],
        [
          {
            code: 'CLASS_SCHEDULE_CONFLICT',
            date: '2026-10-14',
            start_time: '08:20',
            end_time: '09:10',
            class_name: '2º Ano Alfa',
          },
        ],
      ),
    );
    await toReview();
    await fireEvent.changeText(screen.getByTestId('justification'), 'Formação.');
    await fireEvent.press(screen.getByTestId('submit'));

    const when = texts.when('qua, 14/10', '08:20', '09:10');
    expect(await screen.findByText(texts.classBusy('2º Ano Alfa', when))).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('problem-action'));

    expect(screen.getByText(texts.lessonTitleSelf)).toBeOnTheScreen();
    expect(screen.getByTestId('slot-s2')).toBeChecked();
  });

  it('opens the existing record of a duplicate from the sheet', async () => {
    const { substitutions } = await start();
    substitutions.create.mockRejectedValueOnce(
      new ApiError(
        409,
        'SCHEDULE_CONFLICT',
        null,
        [],
        [
          {
            code: 'DUPLICATE_SUBSTITUTION',
            date: '2026-10-14',
            start_time: '08:20',
            end_time: '09:10',
            teacher_name: 'Ana Teste',
            class_name: '2º Ano Alfa',
            conflicting_substitution_id: 'sub-old',
          },
        ],
      ),
    );
    await toReview();
    await fireEvent.changeText(screen.getByTestId('justification'), 'Formação.');
    await fireEvent.press(screen.getByTestId('submit'));

    await fireEvent.press(await screen.findByTestId('problem-open'));

    expect(await screen.findByText('detail')).toBeOnTheScreen();
  });

  it('retries a failed connection with the same idempotency key', async () => {
    const { substitutions } = await start();
    substitutions.create.mockRejectedValueOnce(new NetworkError());
    await toReview();
    await fireEvent.changeText(screen.getByTestId('justification'), 'Formação.');
    await fireEvent.press(screen.getByTestId('submit'));

    await fireEvent.press(await screen.findByTestId('problem-action'));

    await screen.findByText('detail');
    const keys = substitutions.create.mock.calls.map((call) => (call as unknown[])[1]);
    expect(keys).toHaveLength(2);
    expect(keys[0]).toBe(keys[1]);
  });

  it('does not send without a connection (§83)', async () => {
    mockOnline = false;
    await start();
    await toReview();

    expect(screen.getByText(t.offline.banner)).toBeOnTheScreen();
    expect(screen.getByTestId('submit')).toBeDisabled();
  });

  it('asks before discarding the draft', async () => {
    const { routes } = setup('TEACHER');
    await renderRouter(routes, { initialUrl: '/' });
    await act(async () => router.push('/substitutions/new'));
    await fillLesson();
    const back = jest.spyOn(router, 'back');

    await fireEvent.press(screen.getByTestId('new-substitution-close'));
    expect(screen.getByText(texts.discardTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.discardConfirm));

    expect(await screen.findByText('home')).toBeOnTheScreen();
    expect(back).not.toHaveBeenCalled();
    back.mockRestore();
  });
});

describe('SUB-03 as ADMIN on behalf of a teacher (P36)', () => {
  async function pickBia() {
    await fireEvent.press(await screen.findByTestId('requester'));
    expect(screen.queryByTestId('option-u-noa')).toBeNull();
    await fireEvent.press(screen.getByTestId('option-u-bia'));
    await screen.findByText(texts.daysOther('Matemática II', 'Bia Teste', '2º Ano Alfa', 'quarta'));
  }

  it('offers only active teachers with a timetable and registers on behalf of the chosen one', async () => {
    const { substitutions } = await start('ADMIN');
    await pickBia();
    expect(substitutions.occurrences).toHaveBeenCalledWith('u-bia', '2026-10-13', '2026-11-09');

    await fireEvent.press(screen.getByTestId('date'));
    await fireEvent.press(screen.getByTestId('day-2026-10-14'));
    await fireEvent.press(screen.getByTestId('calendar-confirm'));
    await fireEvent.press(screen.getByTestId('slot-s2'));
    await waitFor(() => expect(screen.getByTestId('continue')).toBeEnabled());
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.press(screen.getByTestId('mode-activity'));
    expect(screen.getByText(texts.declarationOnBehalf('Bia Teste'))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.declarationAccept));
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.press(screen.getByTestId('substitute-later'));

    expect(screen.getByText(texts.justificationLabelOther('Bia Teste'))).toBeOnTheScreen();
    expect(screen.getByText(texts.registeredBy('Bia Teste', 'Ana Teste'))).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByTestId('justification'), 'Formação.');
    await fireEvent.press(screen.getByTestId('submit'));

    await waitFor(() =>
      expect(substitutions.create).toHaveBeenCalledWith(
        expect.objectContaining({ requesterId: 'u-bia', timeSlotIds: ['s2'] }),
        expect.any(String),
      ),
    );
  });

  it('blocks the days before today in the date sheet and keeps today (M-01)', async () => {
    await start('ADMIN');
    await pickBia();

    await fireEvent.press(screen.getByTestId('date'));

    expect(screen.getByTestId('day-2026-10-12')).toBeDisabled();
    expect(screen.getByTestId('day-2026-10-13')).toBeEnabled();
  });
});

const conflictOf = (code: string, extra: Record<string, unknown> = {}) => ({
  code,
  side: 'MAIN',
  date: '2026-10-14',
  start_time: '08:20',
  end_time: '09:10',
  time_slot_id: 's2',
  ...extra,
});

function candidate(id: string, name: string, available: boolean, conflict: object | null = null) {
  return {
    id,
    name,
    email: `${id.slice(2)}@school.example`,
    photoUrl: null,
    available,
    conflict: conflict as Record<string, unknown> | null,
  };
}

const people = () => [
  candidate('u-bia', 'Bia Teste', true),
  candidate(
    'u-cris',
    'Cris Teste',
    false,
    conflictOf('SUBSTITUTE_REGULAR_CLASS_CONFLICT', {
      subject_name: 'Física',
      class_name: '1º Ano',
    }),
  ),
  candidate('u-dani', 'Dani Teste', false, conflictOf('SUBSTITUTE_SCHEDULE_CONFLICT')),
];

async function toSubstituteStep(candidates: ReturnType<typeof people>) {
  const context = await start();
  context.substitutions.candidates.mockResolvedValue(candidates);
  await fillLesson();
  await fireEvent.press(screen.getByTestId('continue'));
  await fireEvent.press(screen.getByTestId('mode-activity'));
  await fireEvent.press(screen.getByText(texts.declarationAccept));
  await fireEvent.press(screen.getByTestId('continue'));
  return context;
}

describe('SUB-03 pre-validation and the substitute step (M4 A1)', () => {
  it('blocks Continuar with the conflict panel and marks the chip, with the way to the record', async () => {
    const { substitutions } = await start();
    substitutions.validate.mockResolvedValue({
      conflicts: [
        conflictOf('CLASS_SCHEDULE_CONFLICT', {
          class_name: '2º Ano Alfa',
          conflicting_substitution_id: 'sub-9',
        }),
      ],
      fieldErrors: [],
    });
    await screen.findByText(texts.daysSelf('Matemática II', '2º Ano Alfa', 'quarta'));
    await fireEvent.press(screen.getByTestId('chip-2026-10-14'));
    await fireEvent.press(screen.getByTestId('slot-s2'));

    expect(await screen.findByTestId('conflict-panel')).toBeOnTheScreen();
    expect(
      screen.getByText(texts.classBusy('2º Ano Alfa', texts.when('qua, 14/10', '08:20', '09:10'))),
    ).toBeOnTheScreen();
    expect(screen.getByText(texts.conflictHint)).toBeOnTheScreen();
    expect(screen.getByTestId('slot-s2')).toHaveAccessibleName(/em conflito/);
    expect(screen.getByTestId('continue')).toBeDisabled();
    expect(substitutions.validate).toHaveBeenCalledWith({
      requesterId: null,
      offeringId: 'k-2a__s-mat',
      date: '2026-10-14',
      timeSlotIds: ['s2'],
    });
    await fireEvent.press(screen.getByTestId('conflict-open'));
    expect(await screen.findByText('detail')).toBeOnTheScreen();
  });

  it('lets the person go on when the pre-validation itself fails (saving checks again)', async () => {
    const { substitutions } = await start();
    substitutions.validate.mockRejectedValue(new NetworkError());
    await fillLesson();
    expect(screen.queryByTestId('conflict-panel')).toBeNull();
  });

  it('lists the candidates, disabling the busy ones with the reason, and registers the chosen one', async () => {
    const { substitutions } = await toSubstituteStep(people());

    expect(await screen.findByText('Bia Teste')).toBeOnTheScreen();
    expect(screen.getByText('bia@school.example')).toBeOnTheScreen();
    expect(
      screen.getByText(texts.candidateBusyRegular('Física', '1º Ano', '08:20')),
    ).toBeOnTheScreen();
    expect(screen.getByText(texts.candidateBusySubstitution('08:20'))).toBeOnTheScreen();
    expect(screen.getByTestId('candidate-u-cris')).toBeDisabled();
    expect(screen.getByTestId('continue')).toBeDisabled();
    expect(substitutions.candidates).toHaveBeenCalledWith(
      expect.objectContaining({ offeringId: 'k-2a__s-mat', date: '2026-10-14' }),
      'SUBSTITUTE',
    );

    await fireEvent.press(screen.getByTestId('candidate-u-bia'));
    expect(screen.getByTestId('candidate-u-bia')).toBeChecked();
    await fireEvent.press(screen.getByTestId('continue'));
    expect(screen.getByText('Bia Teste')).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByTestId('justification'), 'Formação.');
    await fireEvent.press(screen.getByTestId('submit'));
    expect(substitutions.create).toHaveBeenCalledWith(
      expect.objectContaining({ substituteId: 'u-bia' }),
      expect.any(String),
    );
    expect(
      await screen.findByText('Substituição registrada. Aviso enviado a Bia Teste.'),
    ).toBeOnTheScreen();
  });

  it('drops the chosen person and goes to the review with "Definir depois"', async () => {
    const { substitutions } = await toSubstituteStep(people());
    await fireEvent.press(await screen.findByTestId('candidate-u-bia'));
    await fireEvent.press(screen.getByTestId('substitute-later'));
    expect(screen.getByText(texts.later)).toBeOnTheScreen();
    expect(screen.queryByText('Bia Teste')).toBeNull();
    await fireEvent.changeText(screen.getByTestId('justification'), 'Formação.');
    await fireEvent.press(screen.getByTestId('submit'));
    expect(substitutions.create).toHaveBeenCalledWith(
      expect.objectContaining({ substituteId: null }),
      expect.any(String),
    );
  });

  it('filters the candidates by name, ignoring case and accents', async () => {
    await toSubstituteStep([...people(), candidate('u-eli', 'Élio Teste', true)]);
    const filter = await screen.findByPlaceholderText(t.catalog.filterLabel);

    await fireEvent.changeText(filter, 'elio');
    expect(screen.getByText('Élio Teste')).toBeOnTheScreen();
    expect(screen.queryByText('Bia Teste')).toBeNull();

    await fireEvent.changeText(filter, 'zz');
    expect(screen.getByText(t.catalog.noResultsTitle)).toBeOnTheScreen();
    expect(screen.getByTestId('substitute-later')).toBeOnTheScreen();
  });

  it('shows the empty state of the candidates', async () => {
    await toSubstituteStep([]);
    expect(await screen.findByText(texts.candidatesEmpty)).toBeOnTheScreen();
    expect(screen.queryByPlaceholderText(t.catalog.filterLabel)).toBeNull();
  });

  it('shows the error of the candidates with a retry', async () => {
    const context = await start();
    context.substitutions.candidates.mockRejectedValueOnce(new NetworkError());
    context.substitutions.candidates.mockResolvedValue(people());
    await fillLesson();
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.press(screen.getByTestId('mode-activity'));
    await fireEvent.press(screen.getByText(texts.declarationAccept));
    await fireEvent.press(screen.getByTestId('continue'));
    expect(await screen.findByText(texts.candidatesError)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.states.retry));
    expect(await screen.findByText('Bia Teste')).toBeOnTheScreen();
  });

  it('shows the offline state instead of loading forever while the candidates cannot arrive (§94)', async () => {
    const context = await start();
    context.substitutions.candidates.mockReturnValue(new Promise(() => undefined));
    await fillLesson();
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.press(screen.getByTestId('mode-activity'));
    await fireEvent.press(screen.getByText(texts.declarationAccept));
    mockOnline = false;
    await fireEvent.press(screen.getByTestId('continue'));
    expect(screen.getAllByText(t.offline.banner).length).toBeGreaterThan(0);
    expect(screen.queryByText(t.states.loading)).toBeNull();
  });

  it('sends a 409 about the substitute back to step 3', async () => {
    const { substitutions } = await toSubstituteStep(people());
    await fireEvent.press(await screen.findByTestId('candidate-u-bia'));
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.changeText(screen.getByTestId('justification'), 'Formação.');
    substitutions.create.mockRejectedValueOnce(
      new ApiError(
        409,
        'SCHEDULE_CONFLICT',
        null,
        [],
        [conflictOf('SUBSTITUTE_SCHEDULE_CONFLICT', { teacher_name: 'Bia Teste' })],
      ),
    );
    await fireEvent.press(screen.getByTestId('submit'));
    await fireEvent.press(await screen.findByText(texts.goToSubstitute));
    expect(screen.getByText(texts.substituteTitle)).toBeOnTheScreen();
  });
});

describe('SUB-03 class swap (M5 A1b)', () => {
  const slot = (order: number, startTime: string, endTime: string) => ({
    id: `s${order}`,
    name: `${order}º`,
    shift: 'MORNING' as const,
    startTime,
    endTime,
    order,
  });
  const physics = { offeringId: 'k-2a__s-fis', subjectName: 'Física I' };
  const biaLessons: ScheduleOccurrence[] = [
    { ...lesson, ...physics, timeSlots: [slot(3, '09:10', '10:00')] },
    { ...lesson, ...physics, timeSlots: [slot(5, '10:20', '11:10')] },
    {
      ...lesson,
      ...physics,
      date: '2026-10-16',
      timeSlots: [slot(1, '07:30', '08:20'), slot(2, '08:20', '09:10'), slot(3, '09:10', '10:00')],
    },
  ];

  async function toSwapStep(
    teachers = [candidate('u-bia', 'Bia Teste', true)],
    lessons = biaLessons,
  ) {
    const context = await start();
    context.substitutions.candidates.mockResolvedValue(teachers);
    (context.substitutions.occurrences as jest.Mock).mockImplementation(async (id: string) =>
      id === 'u-bia' ? lessons : [lesson],
    );
    await fillLesson();
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.press(screen.getByTestId('mode-swap'));
    await fireEvent.press(screen.getByTestId('continue'));
    return context;
  }

  async function pickFriday() {
    await fireEvent.press(await screen.findByTestId('candidate-u-bia'));
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.press(await screen.findByText('Sex, 16/10 · 07:30–10:00'));
    await fireEvent.press(screen.getByTestId('slot-s1'));
    await fireEvent.press(screen.getByTestId('slot-s2'));
    await waitFor(() => expect(screen.getByTestId('continue')).toBeEnabled());
  }

  it('registers a swap: teacher, lesson within 4 weeks, periods, check and review', async () => {
    const context = await toSwapStep();

    expect(screen.getByText(texts.swapTeacherTitle)).toBeOnTheScreen();
    expect(screen.getByText(texts.swapTeacherHelp('2º Ano Alfa'))).toBeOnTheScreen();
    expect(screen.queryByTestId('substitute-later')).toBeNull();
    expect(context.substitutions.candidates).toHaveBeenCalledWith(
      expect.objectContaining({ offeringId: 'k-2a__s-mat', date: '2026-10-14' }),
      'SWAP',
    );
    expect(screen.getByTestId('continue')).toBeDisabled();
    await fireEvent.press(await screen.findByTestId('candidate-u-bia'));
    await fireEvent.press(screen.getByTestId('continue'));

    expect(
      await screen.findByText(texts.swapLessonRange('Bia', '2º Ano Alfa', '14/10', '10/11')),
    ).toBeOnTheScreen();
    expect(context.substitutions.occurrences).toHaveBeenCalledWith(
      'u-bia',
      '2026-10-14',
      '2026-11-10',
      'k-2a',
    );
    expect(screen.queryByText('Qua, 14/10 · 09:10–10:00')).toBeNull();
    expect(screen.getByText(texts.swapLessonMeta('Física I', '1 período', true))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText('Sex, 16/10 · 07:30–10:00'));
    expect(screen.getByText(texts.swapTooMany(2))).toBeOnTheScreen();
    expect(screen.getByTestId('continue')).toBeDisabled();
    await fireEvent.press(screen.getByTestId('slot-s1'));
    await fireEvent.press(screen.getByTestId('slot-s2'));
    await waitFor(() => expect(screen.getByTestId('continue')).toBeEnabled());
    const swap = {
      teacherId: 'u-bia',
      offeringId: 'k-2a__s-fis',
      date: '2026-10-16',
      timeSlotIds: ['s1', 's2'],
    };
    expect(context.substitutions.validate).toHaveBeenLastCalledWith(
      expect.objectContaining({ classSwap: swap }),
    );
    await fireEvent.press(screen.getByTestId('continue'));

    expect(screen.getByText(texts.swapSummaryTitle)).toBeOnTheScreen();
    expect(screen.getByText('Na sua aula · qua 14/10, 08:20–10:00 · 2 períodos')).toBeOnTheScreen();
    expect(screen.getByText('Bia Teste dá Física I para o 2º Ano Alfa')).toBeOnTheScreen();
    expect(
      screen.getByText('Na aula de Bia · sex 16/10, 07:30–09:10 · 2 períodos'),
    ).toBeOnTheScreen();
    expect(screen.getByText('Você dá Matemática II para o 2º Ano Alfa')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('continue'));

    expect(screen.getByText('Na sua aula · qua 14/10 · 2 períodos')).toBeOnTheScreen();
    expect(screen.getByText('Bia Teste dá Física I')).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByTestId('justification'), 'Formação fora do campus.');
    await fireEvent.press(screen.getByTestId('submit'));

    expect(context.substitutions.create).toHaveBeenCalledWith(
      {
        requesterId: null,
        offeringId: 'k-2a__s-mat',
        date: '2026-10-14',
        timeSlotIds: ['s2', 's3'],
        justification: 'Formação fora do campus.',
        classSwap: swap,
      },
      expect.any(String),
    );
    expect(await screen.findByText('detail')).toBeOnTheScreen();
    expect(screen.getByText(texts.created('Bia Teste'))).toBeOnTheScreen();
  });

  it('shows a conflict of the swap side and lets another lesson be chosen', async () => {
    const context = await toSwapStep();
    await fireEvent.press(await screen.findByTestId('candidate-u-bia'));
    await fireEvent.press(screen.getByTestId('continue'));
    context.substitutions.validate.mockResolvedValue({
      conflicts: [
        conflictOf('SUBSTITUTE_REGULAR_CLASS_CONFLICT', {
          side: 'SWAP',
          start_time: '10:20',
          end_time: '11:10',
          teacher_name: 'Ana Teste',
          subject_name: 'Química I',
          class_name: '1º Ano Beta',
        }),
      ],
      fieldErrors: [],
    });

    await fireEvent.press(await screen.findByText('Qua, 14/10 · 10:20–11:10'));

    expect(
      await screen.findByText(
        'Na aula da troca: você tem aula de Química I (1º Ano Beta) em qua, 14/10, das 10:20 às 11:10.',
      ),
    ).toBeOnTheScreen();
    expect(screen.getByTestId('continue')).toBeDisabled();
    await fireEvent.press(screen.getByText(texts.swapOtherLesson));
    expect(screen.queryByText(texts.swapSlotsTitle)).toBeNull();
  });

  it('says when nobody else teaches the class', async () => {
    await toSwapStep([]);

    expect(await screen.findByText(texts.swapNoTeachersTitle('2º Ano Alfa'))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.back));
    expect(screen.getByText(texts.modeTitle)).toBeOnTheScreen();
  });

  it('says when the swap teacher has no lessons in the 4 weeks', async () => {
    await toSwapStep(undefined, []);
    await fireEvent.press(await screen.findByTestId('candidate-u-bia'));
    await fireEvent.press(screen.getByTestId('continue'));

    expect(
      await screen.findByText(texts.swapNoLessonsTitle('Bia Teste', '2º Ano Alfa', '14/10')),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.swapOtherTeacher));
    expect(screen.getByText(texts.swapTeacherTitle)).toBeOnTheScreen();
  });

  it('sends a 422 of the swap rules back to the swap lesson', async () => {
    const context = await toSwapStep();
    context.substitutions.create.mockRejectedValueOnce(
      new ApiError(422, 'SWAP_RULE_VIOLATION', null, [
        { field: 'class_swap.swap_date', code: 'SWAP_DATE_TOO_FAR' },
      ]),
    );
    await pickFriday();
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.changeText(screen.getByTestId('justification'), 'Formação fora do campus.');
    await fireEvent.press(screen.getByTestId('submit'));

    expect(await screen.findByText(`• ${texts.swapTooFar}`)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.swapOtherLesson));
    expect(screen.getByText(texts.swapLessonTitle('Bia'))).toBeOnTheScreen();
  });

  it('says on the lesson view when the swap teacher cannot take the original lesson', async () => {
    const context = await toSwapStep();
    context.substitutions.validate.mockResolvedValue({
      conflicts: [],
      fieldErrors: [{ field: 'class_swap.swap_teacher_id', code: 'SUBSTITUTE_NOT_ELIGIBLE' }],
    });
    await fireEvent.press(await screen.findByTestId('candidate-u-bia'));
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.press(await screen.findByText('Qua, 14/10 · 10:20–11:10'));

    expect(await screen.findByText(messageForCode('SUBSTITUTE_NOT_ELIGIBLE'))).toBeOnTheScreen();
    expect(screen.getByTestId('continue')).toBeDisabled();
    await fireEvent.press(screen.getByText(texts.swapOtherTeacher));
    expect(screen.getByText(texts.swapTeacherTitle)).toBeOnTheScreen();
  });
});
