import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { Stack } from 'expo-router';
import { renderRouter } from 'expo-router/testing-library';
import { Dimensions, Text } from 'react-native';

import type { UserRepository } from '@/data/repositories/user-repository';
import type { WeekListener } from '@/data/repositories/substitution-repository';
import type { CalendarEvent } from '@/domain/models/academic';
import type { Substitution } from '@/domain/models/substitution';
import { ToastProvider } from '@/presentation/components';
import { formatShortDay } from '@/presentation/format/date-time';
import { statusLabel, t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import {
  emptyAcademicRepositories,
  fakeCatalogRepository,
  fakeLeaveRepository,
  fakeSubstitutionRepository,
  makeSubstitution,
} from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { keepOutcome, peekOutcome } from '../leave-result';
import { LeaveDetailScreen } from '../LeaveDetailScreen';

jest.mock('@/firebase', () => ({}));
let mockOnline = true;
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => mockOnline }));

const texts = t.leave;
const LEAVE = { id: 'lv-1', startDate: '2026-11-02', endDate: '2026-11-07' };

const lesson = (overrides: Partial<Substitution>) =>
  makeSubstitution({
    requesterId: 'u-carla',
    requesterName: 'Carla Teste',
    createdById: 'u-carla',
    createdByName: 'Carla Teste',
    activityDeclaredById: 'u-carla',
    participantIds: ['u-carla'],
    leave: LEAVE,
    ...overrides,
  });

const LESSONS = [
  lesson({
    id: 'sub-4',
    date: '2026-11-04',
    status: 'PENDING_SUBSTITUTE',
    subjectName: 'Matemática III',
  }),
  lesson({
    id: 'sub-3',
    date: '2026-11-03',
    status: 'CONFIRMED',
    substituteId: 'u-bruno',
    substituteName: 'Bruno Teste',
    participantIds: ['u-carla', 'u-bruno'],
  }),
  lesson({
    id: 'sub-5',
    date: '2026-11-03',
    status: 'WAITING_CONFIRMATION',
    type: 'CLASS_SWAP',
    activityDeclaredById: null,
    substituteId: 'u-ju',
    substituteName: 'Juliana Teste',
    participantIds: ['u-carla', 'u-ju'],
    timeSlots: [
      { id: 's6', name: '6º', shift: 'AFTERNOON', startTime: '13:30', endTime: '14:20', order: 6 },
    ],
  }),
];

function setup(
  meId: string,
  answer: (listener: WeekListener) => void,
  role: 'TEACHER' | 'ADMIN' = 'TEACHER',
) {
  const state: SessionState = {
    status: 'signedIn',
    me: makeMe({ id: meId, name: 'Eu Teste', role }),
    offline: false,
    notificationPrompt: false,
  };
  const service = {
    getState: () => state,
    subscribe: () => () => undefined,
    handleApiError: jest.fn(() => false),
  } as unknown as SessionService;
  const substitutions = fakeSubstitutionRepository();
  substitutions.watchLeave.mockImplementation((_id: string, listener: WeekListener) => {
    answer(listener);
    return () => undefined;
  });
  const leaves = fakeLeaveRepository();
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const routes = {
    _layout: () => (
      <QueryClientProvider client={queryClient}>
        <SessionProvider service={service}>
          <RepositoriesProvider
            repositories={{
              users: {} as UserRepository,
              ...emptyAcademicRepositories(),
              substitutions,
              leaves,
              calendarEvents: fakeCatalogRepository<CalendarEvent>([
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
              ]).repository,
            }}
          >
            <ToastProvider>
              <Stack />
            </ToastProvider>
          </RepositoriesProvider>
        </SessionProvider>
      </QueryClientProvider>
    ),
    'leaves/[id]': function LeaveRoute() {
      return <LeaveDetailScreen leaveId="lv-1" />;
    },
    'substitutions/[id]/index': () => <Text>detail</Text>,
  };
  return { routes, substitutions, leaves };
}

async function start(
  meId: string,
  lessons: Substitution[] = LESSONS,
  role: 'TEACHER' | 'ADMIN' = 'TEACHER',
) {
  const context = setup(meId, (listener) => listener.onData(lessons, false), role);
  await renderRouter(context.routes, { initialUrl: '/leaves/lv-1' });
  return context;
}

jest.setTimeout(60_000);

beforeEach(() => {
  mockOnline = true;
});

describe("the leave's detail (V-04)", () => {
  it('counts the lessons from the lessons themselves and lists them by day', async () => {
    const { substitutions } = await start('u-carla');

    expect(
      await screen.findByText(texts.detailTitle(texts.dayRange('02/11', '07/11'))),
    ).toBeOnTheScreen();
    expect(substitutions.watchLeave).toHaveBeenCalledWith('lv-1', expect.anything());
    expect(screen.getByText(texts.requesterLine('Carla Teste', true, 3, 2))).toBeOnTheScreen();
    expect(screen.getByText(texts.modesLine(2, 1))).toBeOnTheScreen();
    const status = within(screen.getByTestId('leave-status'));
    for (const name of ['CONFIRMED', 'WAITING_CONFIRMATION', 'PENDING_SUBSTITUTE'] as const) {
      expect(status.getByText(statusLabel[name])).toBeOnTheScreen();
    }
    expect(status.queryByText(statusLabel.COMPLETED)).toBeNull();
    expect(status.getAllByText(texts.lessons(1))).toHaveLength(3);
    const tuesday = t.week.dayHeader('terça', '03/11');
    const wednesday = t.week.dayHeader('quarta', '04/11');
    const either = [tuesday, wednesday]
      .map((text) => text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'))
      .join('|');
    expect(
      screen.getAllByText(new RegExp(`^(${either})$`)).map((node) => node.props.children),
    ).toEqual([tuesday, wednesday]);
    expect(await screen.findByText('Formação fora do campus.')).toBeOnTheScreen();
    expect(screen.getByText(texts.declarationCount(t.detail.declaredByYou, 2))).toBeOnTheScreen();
  });

  it("lets the owner's actions wait while offline (§94)", async () => {
    mockOnline = false;
    await start('u-carla');

    expect(await screen.findByTestId('leave-edit-justification')).toBeDisabled();
    expect(screen.getByTestId('leave-cancel')).toBeDisabled();
    expect(screen.getByText(texts.pendingBanner(1))).toBeOnTheScreen();
    expect(screen.queryByText(texts.defineSubstitute)).toBeNull();
  });

  it('sends a pending swap to its own detail, where its edit is', async () => {
    const { substitutions } = await start('u-carla', [
      { ...LESSONS[0]!, type: 'CLASS_SWAP' },
      ...LESSONS.slice(1),
    ]);

    await fireEvent.press(await screen.findByText(texts.defineSubstitute));

    expect(await screen.findByText('detail')).toBeOnTheScreen();
    expect(substitutions.candidates).not.toHaveBeenCalled();
  });

  it('lets an ADMIN cancel and tells the requester, but not edit the justification', async () => {
    await start('u-admin', LESSONS, 'ADMIN');

    await fireEvent.press(await screen.findByTestId('leave-cancel'));

    expect(screen.queryByTestId('leave-edit-justification')).toBeNull();
    expect(
      screen.getByText(
        'Bruno Teste, Juliana Teste, Carla Teste e a Direção de Ensino (pela aula sem substituto) receberão um aviso.',
      ),
    ).toBeOnTheScreen();
  });

  it('offers the cancel only to the requester or an ADMIN (C-36)', async () => {
    await start('u-other');

    expect(await screen.findByText(texts.lessonsHeader)).toBeOnTheScreen();
    expect(screen.queryByText(texts.pendingBanner(1))).toBeNull();
    expect(screen.queryByTestId('leave-cancel')).toBeNull();
    expect(screen.queryByTestId('leave-edit-justification')).toBeNull();
  });

  it('keeps a completed lesson out of the cancel, and no cancel once all are closed', async () => {
    await start('u-carla', [{ ...LESSONS[1]!, status: 'COMPLETED' }, LESSONS[0]!, LESSONS[2]!]);

    await fireEvent.press(await screen.findByTestId('leave-cancel'));

    expect(
      screen.getByText(
        `${texts.cancelOpen(2, texts.dayRange('ter, 03/11', 'qua, 04/11'))} ${texts.cancelDone(1, 'ter, 03/11')}`,
      ),
    ).toBeOnTheScreen();
  });

  it('shows no cancel when every lesson is closed', async () => {
    await start('u-carla', [
      { ...LESSONS[0]!, status: 'CANCELLED' },
      { ...LESSONS[1]!, status: 'COMPLETED' },
    ]);

    expect(await screen.findByText(texts.lessonsHeader)).toBeOnTheScreen();
    expect(screen.queryByTestId('leave-cancel')).toBeNull();
  });

  it('keeps the reason within 1000 characters, as on one lesson (T-01)', async () => {
    const { leaves } = await start('u-carla');

    await fireEvent.press(await screen.findByTestId('leave-cancel'));
    await fireEvent.changeText(screen.getByTestId('leave-cancel-reason'), 'a'.repeat(1001));
    await fireEvent.press(screen.getByTestId('leave-cancel-confirm'));

    expect(screen.getByText(t.detail.reasonTooLong)).toBeOnTheScreen();
    expect(leaves.cancel).not.toHaveBeenCalled();
  });

  it('closes the substitute sheet once that lesson is no longer pending', async () => {
    let live: WeekListener | undefined;
    const context = setup('u-carla', (listener) => {
      live = listener;
      listener.onData(LESSONS, false);
    });
    await renderRouter(context.routes, { initialUrl: '/leaves/lv-1' });
    await fireEvent.press(await screen.findByText(texts.defineSubstitute));
    await waitFor(() => expect(screen.getAllByText(t.detail.setSubstitute)).toHaveLength(2));

    const designated = { ...LESSONS[0]!, status: 'WAITING_CONFIRMATION' as const };
    await act(async () => live!.onData([designated, ...LESSONS.slice(1)], false));
    expect(screen.queryByText(t.detail.setSubstitute)).toBeNull();

    await act(async () => live!.onData(LESSONS, false));
    expect(screen.getAllByText(t.detail.setSubstitute)).toHaveLength(1);
  });

  it('defines the substitute of the lesson still without one, in place', async () => {
    const { substitutions } = await start('u-carla');

    expect(await screen.findByText(texts.pendingBanner(1))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.defineSubstitute));

    await waitFor(() => expect(substitutions.candidates).toHaveBeenCalled());
    expect(screen.queryByText('detail')).toBeNull();
  });

  it('cancels the open lessons with one reason, and tells which stayed (C-36)', async () => {
    const { leaves } = await start('u-carla');
    leaves.cancel.mockResolvedValue([
      {
        outcome: 'DONE',
        substitutionId: 'sub-4',
        dropped: null,
        droppedTeacherName: null,
        problem: null,
      },
      {
        outcome: 'DONE',
        substitutionId: 'sub-3',
        dropped: null,
        droppedTeacherName: null,
        problem: null,
      },
      {
        outcome: 'FAILED',
        substitutionId: 'sub-5',
        dropped: null,
        droppedTeacherName: null,
        problem: {
          code: 'DEPENDENT_SUBSTITUTION_EXISTS',
          validation: { conflicts: [], fieldErrors: [] },
        },
      },
    ]);

    await fireEvent.press(await screen.findByTestId('leave-cancel'));
    expect(
      screen.getByText(texts.cancelOpen(3, texts.dayRange('ter, 03/11', 'qua, 04/11'))),
    ).toBeOnTheScreen();
    expect(
      screen.getByText(
        'Bruno Teste, Juliana Teste e a Direção de Ensino (pela aula sem substituto) receberão um aviso.',
      ),
    ).toBeOnTheScreen();
    expect(screen.getByTestId('leave-cancel-confirm')).toBeDisabled();
    await fireEvent.changeText(screen.getByTestId('leave-cancel-reason'), 'Voltei antes.');
    await fireEvent.press(screen.getByTestId('leave-cancel-confirm'));

    await waitFor(() => expect(leaves.cancel).toHaveBeenCalledWith('lv-1', 'Voltei antes.'));
    expect(await screen.findByText(texts.cancelled(2))).toBeOnTheScreen();
    expect(screen.getByText(texts.cancelKeptTitle(1))).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('leave-cancel-open'));

    expect(await screen.findByText('detail')).toBeOnTheScreen();
  });

  it('changes the justification of the open lessons, with the declaration again (C-39)', async () => {
    const { leaves } = await start('u-carla');
    leaves.updateJustification.mockResolvedValue([
      {
        outcome: 'DONE',
        substitutionId: 'sub-3',
        dropped: null,
        droppedTeacherName: null,
        problem: null,
      },
      {
        outcome: 'DONE',
        substitutionId: 'sub-5',
        dropped: null,
        droppedTeacherName: null,
        problem: null,
      },
      {
        outcome: 'DONE',
        substitutionId: 'sub-4',
        dropped: null,
        droppedTeacherName: null,
        problem: null,
      },
    ]);

    await fireEvent.press(await screen.findByTestId('leave-edit-justification'));
    expect(screen.getByTestId('leave-justification-edit')).toHaveDisplayValue(
      'Formação fora do campus.',
    );
    await fireEvent.changeText(screen.getByTestId('leave-justification-edit'), 'Licença médica.');
    await fireEvent.press(screen.getByTestId('leave-justification-save'));
    await fireEvent.press(await screen.findByText(t.newSubstitution.declarationAccept));

    await waitFor(() =>
      expect(leaves.updateJustification).toHaveBeenCalledWith('lv-1', 'Licença médica.'),
    );
    expect(await screen.findByText(texts.justificationSaved(3))).toBeOnTheScreen();
  });

  it('reads the justification from an open lesson the substitute takes part in (M-02, C-39)', async () => {
    const { substitutions } = await start('u-bruno', [
      lesson({
        id: 'sub-1',
        status: 'COMPLETED',
        substituteId: 'u-bruno',
        participantIds: ['u-carla', 'u-bruno'],
      }),
      lesson({ id: 'sub-2', date: '2026-11-04', status: 'PENDING_SUBSTITUTE' }),
      lesson({
        id: 'sub-3',
        date: '2026-11-05',
        status: 'CONFIRMED',
        substituteId: 'u-bruno',
        participantIds: ['u-carla', 'u-bruno'],
      }),
    ]);

    expect(await screen.findByText('Formação fora do campus.')).toBeOnTheScreen();
    expect(substitutions.justification).toHaveBeenCalledWith('sub-3');
    expect(substitutions.justification).toHaveBeenCalledTimes(1);
    expect(screen.queryByText(texts.pendingBanner(1))).toBeNull();
    expect(screen.getByText(texts.askedTitle('Carla Teste', 2))).toBeOnTheScreen();
    expect(screen.getByText(t.detail.declaredBy('Carla Teste'))).toBeOnTheScreen();
    expect(screen.queryByText(texts.askedBanner('Carla Teste', 1))).toBeNull();
    expect(screen.queryByTestId('leave-accept-all')).toBeNull();
  });

  it('shows the substitute their lessons and accepts them at once (270:3284 to 270:3737)', async () => {
    const henrique = (overrides: Partial<Substitution>) =>
      lesson({
        substituteId: 'u-henrique',
        substituteName: 'Henrique Teste',
        participantIds: ['u-carla', 'u-henrique'],
        ...overrides,
      });
    const { leaves } = await start('u-henrique', [
      LESSONS[0]!,
      henrique({
        id: 'sub-6',
        version: 2,
        date: '2026-11-06',
        status: 'WAITING_CONFIRMATION',
        timeSlots: [
          {
            id: 's1',
            name: '1º',
            shift: 'MORNING',
            startTime: '07:30',
            endTime: '08:20',
            order: 1,
          },
        ],
      }),
      henrique({
        id: 'sub-9',
        version: 1,
        date: '2026-11-06',
        status: 'WAITING_CONFIRMATION',
        timeSlots: [
          {
            id: 's4',
            name: '4º',
            shift: 'MORNING',
            startTime: '10:20',
            endTime: '11:10',
            order: 4,
          },
        ],
      }),
      henrique({ id: 'sub-7', version: 4, date: '2026-11-07', status: 'WAITING_CONFIRMATION' }),
      henrique({
        id: 'sub-8',
        date: '2026-11-07',
        status: 'CONFIRMED',
        timeSlots: [
          {
            id: 's4',
            name: '4º',
            shift: 'MORNING',
            startTime: '10:20',
            endTime: '11:10',
            order: 4,
          },
        ],
      }),
    ]);
    leaves.accept.mockResolvedValue([
      {
        outcome: 'DONE',
        substitutionId: 'sub-6',
        dropped: null,
        droppedTeacherName: null,
        problem: null,
      },
      {
        outcome: 'FAILED',
        substitutionId: 'sub-9',
        dropped: null,
        droppedTeacherName: null,
        problem: { code: 'VERSION_MISMATCH', validation: { conflicts: [], fieldErrors: [] } },
      },
      {
        outcome: 'FAILED',
        substitutionId: 'sub-7',
        dropped: null,
        droppedTeacherName: null,
        problem: {
          code: 'SCHEDULE_CONFLICT',
          validation: {
            conflicts: [
              {
                code: 'SUBSTITUTE_SCHEDULE_CONFLICT',
                side: 'MAIN',
                date: '2026-11-07',
                start_time: '08:20',
                end_time: '09:10',
                conflicting_substitution_id: 'sub-other',
              },
            ],
            fieldErrors: [],
          },
        },
      },
    ]);

    expect(await screen.findByText(texts.askedTitle('Carla Teste', 4))).toBeOnTheScreen();
    expect(
      screen.getByText(
        texts.askedLine(texts.dayRange('02/11', '07/11'), 'sex, 06/11 e sáb, 07/11'),
      ),
    ).toBeOnTheScreen();
    expect(screen.getByText(texts.askedBanner('Carla Teste', 3))).toBeOnTheScreen();
    expect(screen.getByText(texts.othersLine(1))).toBeOnTheScreen();
    expect(screen.getByText(`· ${texts.saturdayDay('segunda')}`)).toBeOnTheScreen();
    expect(screen.queryByTestId('leave-accept-sub-8')).toBeNull();

    await fireEvent.press(screen.getByTestId('leave-accept-all'));
    expect(screen.getByText(texts.acceptAllTitle(3))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.acceptAllConfirm));

    await waitFor(() =>
      expect(leaves.accept).toHaveBeenCalledWith('lv-1', [
        { substitutionId: 'sub-6', version: 2 },
        { substitutionId: 'sub-9', version: 1 },
        { substitutionId: 'sub-7', version: 4 },
      ]),
    );
    expect(await screen.findByText(texts.acceptedAll(1, 'Carla Teste'))).toBeOnTheScreen();
    expect(
      within(screen.getByTestId('leave-mine-sub-9')).getByText(texts.acceptChanged),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('leave-accept-sub-9'));
    await fireEvent.press(screen.getByText(t.detail.back));
    expect(
      within(screen.getByTestId('leave-mine-sub-9')).queryByText(texts.acceptChanged),
    ).toBeNull();
    const failed = within(screen.getByTestId('leave-mine-sub-7'));
    expect(failed.getByText(texts.acceptFailedTitle)).toBeOnTheScreen();
    expect(
      failed.getByText(
        t.newSubstitution.requesterBusySelf(
          t.newSubstitution.when(formatShortDay('2026-11-07'), '08:20', '09:10'),
        ),
      ),
    ).toBeOnTheScreen();
    await fireEvent.press(failed.getByTestId('leave-mine-other'));

    expect(await screen.findByText('detail')).toBeOnTheScreen();
  });

  it('scrolls the confirmation of many lessons, its buttons in reach', async () => {
    const many = Array.from({ length: 16 }, (_, index) =>
      lesson({
        id: `sub-${index + 10}`,
        date: `2026-11-${String(index + 2).padStart(2, '0')}`,
        status: 'WAITING_CONFIRMATION',
        substituteId: 'u-henrique',
        participantIds: ['u-carla', 'u-henrique'],
      }),
    );
    await start('u-henrique', many);

    await fireEvent.press(await screen.findByTestId('leave-accept-all'));

    const list = screen.getByTestId('leave-accept-list');
    expect(list.type).toBe('RCTScrollView');
    expect(list).toHaveStyle({ maxHeight: Dimensions.get('window').height * 0.4 });
    expect(within(list).getAllByText(/Matemática II · 2º Ano Alfa/)).toHaveLength(16);
    expect(screen.getByText(texts.acceptAllConfirm)).toBeOnTheScreen();
  });

  it('drops the old reason when that lesson is declined on its own', async () => {
    const waiting = (id: string, date: string) =>
      lesson({
        id,
        date,
        status: 'WAITING_CONFIRMATION',
        substituteId: 'u-henrique',
        participantIds: ['u-carla', 'u-henrique'],
      });
    const { leaves } = await start('u-henrique', [
      waiting('sub-6', '2026-11-06'),
      waiting('sub-7', '2026-11-07'),
    ]);
    const changed = {
      outcome: 'FAILED' as const,
      dropped: null,
      droppedTeacherName: null,
      problem: { code: 'VERSION_MISMATCH', validation: { conflicts: [], fieldErrors: [] } },
    };
    leaves.accept.mockResolvedValue([
      { ...changed, substitutionId: 'sub-6' },
      { ...changed, substitutionId: 'sub-7' },
    ]);
    await fireEvent.press(await screen.findByTestId('leave-accept-all'));
    await fireEvent.press(screen.getByText(texts.acceptAllConfirm));
    expect(await screen.findAllByText(texts.acceptChanged)).toHaveLength(2);

    await fireEvent.press(screen.getByTestId('leave-decline-sub-6'));

    expect(
      within(screen.getByTestId('leave-mine-sub-6')).queryByText(texts.acceptChanged),
    ).toBeNull();
    expect(
      within(screen.getByTestId('leave-mine-sub-7')).getByText(texts.acceptChanged),
    ).toBeOnTheScreen();
  });

  it('lets the answers wait while offline (§94)', async () => {
    mockOnline = false;
    await start('u-henrique', [
      lesson({
        id: 'sub-6',
        status: 'WAITING_CONFIRMATION',
        substituteId: 'u-henrique',
        participantIds: ['u-carla', 'u-henrique'],
      }),
      lesson({
        id: 'sub-7',
        date: '2026-11-05',
        status: 'WAITING_CONFIRMATION',
        substituteId: 'u-henrique',
        participantIds: ['u-carla', 'u-henrique'],
      }),
    ]);

    expect(await screen.findByText(t.offline.banner)).toBeOnTheScreen();
    expect(screen.getByTestId('leave-accept-all')).toBeDisabled();
    expect(screen.getByTestId('leave-accept-sub-6')).toBeDisabled();
    expect(screen.getByTestId('leave-decline-sub-7')).toBeDisabled();
  });

  it('answers one lesson as in SUB-05, with no bar for a single one', async () => {
    await start('u-henrique', [
      lesson({
        id: 'sub-6',
        status: 'WAITING_CONFIRMATION',
        substituteId: 'u-henrique',
        substituteName: 'Henrique Teste',
        participantIds: ['u-carla', 'u-henrique'],
      }),
    ]);

    expect(await screen.findByText(texts.askedTitle('Carla Teste', 1))).toBeOnTheScreen();
    expect(screen.getByText('Responda para que Carla Teste saiba.')).toBeOnTheScreen();
    expect(screen.queryByText(/todas de uma vez/)).toBeNull();
    expect(screen.queryByTestId('leave-accept-all')).toBeNull();
    await fireEvent.press(screen.getByTestId('leave-accept-sub-6'));

    expect(screen.getByText(/^Você vai dar Matemática II para o 2º Ano Alfa/)).toBeOnTheScreen();
  });

  it('lets someone outside take each pending lesson on its own (V-10)', async () => {
    const ahead = lesson({ id: 'sub-9', date: '2099-03-02', status: 'PENDING_SUBSTITUTE' });
    const { substitutions } = await start('u-other', [...LESSONS, ahead]);

    expect(await screen.findByText(texts.volunteerBanner)).toBeOnTheScreen();
    expect(screen.getAllByText(t.detail.volunteer)).toHaveLength(1);
    await fireEvent.press(screen.getByTestId('volunteer-open-sub-9'));
    await fireEvent.press(screen.getByTestId('volunteer-confirm'));

    expect(substitutions.volunteer).toHaveBeenCalledWith('sub-9', ahead.version);
  });

  it('tells someone outside the lessons that the justification is restricted', async () => {
    const { substitutions } = await start('u-other');

    expect(await screen.findByText(t.detail.restricted)).toBeOnTheScreen();
    expect(substitutions.justification).not.toHaveBeenCalled();
  });

  it('opens once with the result of the registration', async () => {
    keepOutcome('lv-1', {
      total: 3,
      done: 3,
      dropped: [
        { line: texts.droppedLine('Ter, 03/11', 'Henrique Teste'), substitutionId: 'sub-3' },
      ],
      converted: [],
      failed: [],
      people: 1,
    });
    await start('u-carla');

    expect(await screen.findByText(texts.resultTitle(3, 3))).toBeOnTheScreen();
    expect(peekOutcome('lv-1')).toBeNull();
    await fireEvent.press(screen.getByTestId('leave-result-ok'));

    expect(screen.queryByText(texts.resultTitle(3, 3))).toBeNull();
  });

  it('offers to try again when the lessons could not be read', async () => {
    let calls = 0;
    const context = setup('u-carla', (listener) => {
      calls += 1;
      if (calls === 1) listener.onError('unavailable');
      else listener.onData(LESSONS, false);
    });
    await renderRouter(context.routes, { initialUrl: '/leaves/lv-1' });

    expect(await screen.findByText(texts.loadErrorTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.retry));

    expect(await screen.findByText(texts.pendingBanner(1))).toBeOnTheScreen();
  });

  it('says the leave was not found when it has no lesson', async () => {
    await start('u-carla', []);

    expect(await screen.findByText(texts.notFoundTitle)).toBeOnTheScreen();
  });
});
