import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { renderRouter } from 'expo-router/testing-library';
import { Text } from 'react-native';

import type { SubstitutionListener } from '@/data/repositories/substitution-repository';
import type { UserRepository } from '@/data/repositories/user-repository';
import { ApiError } from '@/domain/errors';
import type { DependentRef, ScheduleOccurrence, Substitution } from '@/domain/models/substitution';
import { ToastProvider } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import {
  emptyAcademicRepositories,
  fakeSubstitutionRepository,
  makeSubstitution,
} from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { EditSubstitutionScreen } from '../EditSubstitutionScreen';

jest.mock('@/firebase', () => ({}));
jest.mock('@/domain/time/month-grid', () => ({
  ...jest.requireActual('@/domain/time/month-grid'),
  todayIn: () => '2026-10-13',
}));
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => true }));

const texts = t.editSubstitution;
const formTexts = t.newSubstitution;

const slot = (id: string, start: string, end: string, order: number) => ({
  id,
  name: `${order}º Período`,
  shift: 'MORNING' as const,
  startTime: start,
  endTime: end,
  order,
});

const occurrences: ScheduleOccurrence[] = [
  {
    date: '2026-10-14',
    offeringId: 'k-2a__s-mat',
    subjectName: 'Matemática II',
    classId: 'k-2a',
    className: '2º Ano Alfa',
    courseId: 'c-alfa',
    courseName: 'Curso Técnico Alfa',
    timeSlots: [slot('s2', '08:20', '09:10', 2)],
  },
  {
    date: '2026-10-21',
    offeringId: 'k-2a__s-mat',
    subjectName: 'Matemática II',
    classId: 'k-2a',
    className: '2º Ano Alfa',
    courseId: 'c-alfa',
    courseName: 'Curso Técnico Alfa',
    timeSlots: [slot('s2', '08:20', '09:10', 2), slot('s3', '09:10', '10:00', 3)],
  },
];

async function open(
  substitution: Substitution,
  me: { id: string; role: 'TEACHER' | 'ADMIN' },
  {
    openSwap = false,
    prepare = () => undefined,
  }: {
    openSwap?: boolean;
    prepare?: (repository: ReturnType<typeof fakeSubstitutionRepository>) => void;
  } = {},
) {
  const state: SessionState = {
    status: 'signedIn',
    me: makeMe({ ...me, name: me.role === 'ADMIN' ? 'Dora Teste' : 'Ana Teste' }),
    offline: false,
    notificationPrompt: false,
  };
  const service = {
    getState: () => state,
    subscribe: () => () => undefined,
    handleApiError: () => false,
  } as unknown as SessionService;
  const substitutions = fakeSubstitutionRepository(occurrences, substitution);
  prepare(substitutions);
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
            }}
          >
            <ToastProvider>
              <Stack />
            </ToastProvider>
          </RepositoriesProvider>
        </SessionProvider>
      </QueryClientProvider>
    ),
    index: () => <Text>detail</Text>,
    'substitutions/[id]': function Dependent() {
      return <Text>dependent {useLocalSearchParams<{ id: string }>().id}</Text>;
    },
    edit: () => <EditSubstitutionScreen substitutionId="sub-1" openSwap={openSwap} />,
  };
  await renderRouter(routes, { initialUrl: '/' });
  await act(async () => router.push('/edit'));
  await screen.findByText(openSwap ? formTexts.swapTeacherTitle : texts.title);
  return substitutions;
}

async function saveWithDeclaration() {
  await fireEvent.press(screen.getByTestId('save'));
  expect(screen.getByText(texts.declarationTitle)).toBeOnTheScreen();
  await fireEvent.press(screen.getByText(formTexts.declarationAccept));
}

describe('SUB-03 in edit mode', () => {
  it('opens filled, with the requester locked, and sends only the changed fields', async () => {
    const substitutions = await open(makeSubstitution({ version: 4 }), {
      id: 'u-ana',
      role: 'TEACHER',
    });

    expect(screen.getByText(texts.requesterLocked)).toBeOnTheScreen();
    expect(screen.getByDisplayValue('Formação fora do campus.')).toBeOnTheScreen();
    expect(screen.getByTestId('slot-s2')).toBeChecked();

    await fireEvent.press(screen.getByTestId('date'));
    await fireEvent.press(screen.getByTestId('day-2026-10-21'));
    await fireEvent.press(screen.getByTestId('calendar-confirm'));
    await fireEvent.press(screen.getByTestId('slot-s3'));
    await saveWithDeclaration();

    expect(substitutions.update).toHaveBeenCalledWith('sub-1', 4, {
      date: '2026-10-21',
      timeSlotIds: ['s3'],
    });
    expect(await screen.findByText('Alterações salvas.')).toBeOnTheScreen();
    expect(await screen.findByText('detail')).toBeOnTheScreen();
  });

  it('lets the requester change the justification alone, with the declaration again', async () => {
    const substitutions = await open(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });

    await fireEvent.changeText(screen.getByTestId('justification'), 'Outro motivo.');
    await saveWithDeclaration();

    expect(substitutions.update).toHaveBeenCalledWith('sub-1', 1, {
      justification: 'Outro motivo.',
    });
  });

  it('tells no one when only the justification changes, even with a substitute (I-1)', async () => {
    const substitutions = await open(
      makeSubstitution({
        status: 'CONFIRMED',
        substituteId: 'u-bia',
        substituteName: 'Bia Teste',
        participantIds: ['u-ana', 'u-bia'],
      }),
      { id: 'u-ana', role: 'TEACHER' },
    );

    await fireEvent.changeText(screen.getByTestId('justification'), 'Outro motivo.');
    await saveWithDeclaration();

    expect(substitutions.update).toHaveBeenCalledWith('sub-1', 1, {
      justification: 'Outro motivo.',
    });
    expect(await screen.findByText('Alterações salvas.')).toBeOnTheScreen();
    expect(screen.queryByText(texts.saved('Bia Teste', null))).toBeNull();
  });

  it('discards a changed draft through the navigation itself, not the router queue', async () => {
    await open(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });
    const back = jest.spyOn(router, 'back');

    await fireEvent.changeText(screen.getByTestId('justification'), 'Outro motivo.');
    await fireEvent.press(screen.getByTestId('edit-substitution-close'));
    await fireEvent.press(screen.getByText(formTexts.discardConfirm));

    expect(await screen.findByText('detail')).toBeOnTheScreen();
    expect(back).not.toHaveBeenCalled();
    back.mockRestore();
  });

  it('locks the justification for an ADMIN who is not the requester', async () => {
    const substitutions = await open(makeSubstitution(), { id: 'u-adm', role: 'ADMIN' });

    expect(screen.getByText(texts.justificationOwnerOnly)).toBeOnTheScreen();
    expect(screen.getByTestId('justification')).toBeDisabled();
    await fireEvent.press(screen.getByTestId('save'));
    expect(substitutions.update).not.toHaveBeenCalled();
    expect(await screen.findByText('detail')).toBeOnTheScreen();
  });

  it('warns that a confirmed one goes back to its substitute before the declaration (§86)', async () => {
    const substitutions = await open(
      makeSubstitution({
        status: 'CONFIRMED',
        substituteId: 'u-bia',
        substituteName: 'Bia Teste',
        participantIds: ['u-ana', 'u-bia'],
      }),
      { id: 'u-ana', role: 'TEACHER' },
    );
    expect(screen.getByText(texts.reconfirmInfo('Bia Teste'))).toBeOnTheScreen();

    await fireEvent.press(screen.getByTestId('date'));
    await fireEvent.press(screen.getByTestId('day-2026-10-21'));
    await fireEvent.press(screen.getByTestId('calendar-confirm'));
    await fireEvent.press(screen.getByTestId('slot-s2'));
    await fireEvent.press(screen.getByTestId('save'));

    expect(screen.getByText(texts.reconfirmTitle('Bia Teste'))).toBeOnTheScreen();
    await fireEvent.press(screen.getAllByText(texts.save).at(-1)!);
    await fireEvent.press(screen.getByText(formTexts.declarationAccept));
    await waitFor(() => expect(substitutions.update).toHaveBeenCalled());
  });

  it('keeps the edits and takes the new version after a 412', async () => {
    const substitution = makeSubstitution({ version: 1 });
    const substitutions = await open(substitution, { id: 'u-ana', role: 'TEACHER' });
    substitutions.update.mockRejectedValueOnce(new ApiError(412, 'VERSION_MISMATCH'));

    await fireEvent.changeText(screen.getByTestId('justification'), 'Outro motivo.');
    const listener: SubstitutionListener = substitutions.watch.mock.calls[0]![1];
    await act(async () => listener.onData({ ...substitution, version: 2 }));
    await saveWithDeclaration();

    expect(await screen.findByText(t.catalog.versionMismatch)).toBeOnTheScreen();
    expect(screen.getByDisplayValue('Outro motivo.')).toBeOnTheScreen();
    await saveWithDeclaration();
    expect(substitutions.update).toHaveBeenLastCalledWith('sub-1', 2, {
      justification: 'Outro motivo.',
    });
  });

  it('rebases when the newer version arrives only after the 412 (S-1)', async () => {
    const substitution = makeSubstitution({ version: 1 });
    const substitutions = await open(substitution, { id: 'u-ana', role: 'TEACHER' });
    substitutions.update.mockRejectedValueOnce(new ApiError(412, 'VERSION_MISMATCH'));

    await fireEvent.changeText(screen.getByTestId('justification'), 'Outro motivo.');
    await saveWithDeclaration();
    expect(await screen.findByText(t.catalog.versionMismatch)).toBeOnTheScreen();

    const listener: SubstitutionListener = substitutions.watch.mock.calls[0]![1];
    await act(async () => listener.onData({ ...substitution, version: 2 }));
    await saveWithDeclaration();
    expect(substitutions.update).toHaveBeenLastCalledWith('sub-1', 2, {
      justification: 'Outro motivo.',
    });
  });

  it('reads the current justification on every opening (I-1)', async () => {
    const substitution = makeSubstitution({ version: 1 });
    const substitutions = await open(substitution, { id: 'u-ana', role: 'TEACHER' });
    await fireEvent.changeText(screen.getByTestId('justification'), 'Texto novo.');
    await saveWithDeclaration();
    await screen.findByText('detail');

    substitutions.justification.mockResolvedValue('Texto novo.');
    substitutions.watch.mockImplementation((_id, listener) => {
      listener.onData({ ...substitution, version: 2 });
      return () => undefined;
    });
    await act(async () => router.push('/edit'));

    expect(await screen.findByDisplayValue('Texto novo.')).toBeOnTheScreen();
  });

  it('maps a conflict to the sheet (§40)', async () => {
    const substitutions = await open(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });
    substitutions.update.mockRejectedValueOnce(
      new ApiError(
        409,
        'SCHEDULE_CONFLICT',
        null,
        [],
        [
          {
            code: 'CLASS_SCHEDULE_CONFLICT',
            date: '2026-10-21',
            start_time: '08:20',
            end_time: '09:10',
            class_name: '2º Ano Alfa',
          },
        ],
      ),
    );

    await fireEvent.changeText(screen.getByTestId('justification'), 'Outro motivo.');
    await saveWithDeclaration();

    expect(
      await screen.findByText(
        formTexts.classBusy('2º Ano Alfa', formTexts.when('qua, 21/10', '08:20', '09:10')),
      ),
    ).toBeOnTheScreen();
  });

  it('says why a marked one needs a review, at the top (M-12)', async () => {
    await open(makeSubstitution({ reviewRequired: true, reviewReasonCode: 'NON_SCHOOL_DAY' }), {
      id: 'u-ana',
      role: 'TEACHER',
    });

    expect(screen.getByText(t.review.strip(t.review.nonSchoolDay('14/10')))).toBeOnTheScreen();
  });

  it('does not open for the requester of a completed one (§37)', async () => {
    await open(makeSubstitution({ status: 'COMPLETED' }), { id: 'u-ana', role: 'TEACHER' }).catch(
      () => undefined,
    );

    expect(screen.getByText(texts.notEditableTitle)).toBeOnTheScreen();
  });
});

describe('the substitute in the edit (§87, 148:359 and 31:7003)', () => {
  const withBia = (overrides: Partial<Substitution> = {}) =>
    makeSubstitution({
      status: 'CONFIRMED',
      version: 3,
      substituteId: 'u-bia',
      substituteName: 'Bia Teste',
      participantIds: ['u-ana', 'u-bia'],
      ...overrides,
    });
  const person = (id: string, name: string) => ({
    id,
    name,
    email: `${id.slice(2)}@school.example`,
    photoUrl: null,
    available: true,
    conflict: null,
  });
  const people = [person('u-bia', 'Bia Teste'), person('u-cris', 'Cris Teste')];

  async function toSubstitute(substitutions: ReturnType<typeof fakeSubstitutionRepository>) {
    substitutions.candidates.mockResolvedValue(people);
    await fireEvent.press(screen.getByTestId('change-substitute'));
    await fireEvent.press(screen.getByTestId('continue'));
    await screen.findByTestId('candidate-u-cris');
  }

  it('swaps the substitute after W2, ignoring its own locks in the list', async () => {
    const substitutions = await open(withBia(), { id: 'u-ana', role: 'TEACHER' });
    await toSubstitute(substitutions);

    expect(screen.getByText(texts.substituteTitle)).toBeOnTheScreen();
    expect(screen.getByTestId('candidate-u-bia')).toBeChecked();
    expect(screen.getByText(texts.removes('Bia Teste'))).toBeOnTheScreen();
    expect(substitutions.candidates).toHaveBeenCalledWith(
      {
        requesterId: null,
        offeringId: 'k-2a__s-mat',
        date: '2026-10-14',
        timeSlotIds: ['s2'],
        substitutionId: 'sub-1',
      },
      'SUBSTITUTE',
    );

    await fireEvent.press(screen.getByTestId('candidate-u-cris'));
    await fireEvent.press(screen.getByTestId('save'));
    expect(screen.getByText(texts.swapText('Bia Teste', 'Cris Teste'))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.swapConfirm));
    await fireEvent.press(screen.getByText(formTexts.declarationAccept));

    expect(substitutions.update).toHaveBeenCalledWith('sub-1', 3, { substituteId: 'u-cris' });
    expect(await screen.findByText(texts.saved('Cris Teste', 'Bia Teste'))).toBeOnTheScreen();
  });

  it('removes the substitute after W3 with "Definir depois"', async () => {
    const substitutions = await open(withBia(), { id: 'u-ana', role: 'TEACHER' });
    await toSubstitute(substitutions);

    await fireEvent.press(screen.getByTestId('substitute-later'));
    expect(screen.getByTestId('substitute-later')).toBeChecked();
    await fireEvent.press(screen.getByTestId('save'));
    expect(screen.getByText(texts.removeTitle('Bia Teste'))).toBeOnTheScreen();
    expect(screen.getByText(texts.removeText('Bia Teste'))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.removeConfirm));
    await fireEvent.press(screen.getByText(formTexts.declarationAccept));

    expect(substitutions.update).toHaveBeenCalledWith('sub-1', 3, { substituteId: null });
    expect(
      await screen.findByText(
        'Alterações salvas. Aviso enviado a Bia Teste e à Direção de Ensino.',
      ),
    ).toBeOnTheScreen();
  });

  it('defines one on a pending substitution without a warning, back on the form', async () => {
    const substitutions = await open(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });
    await toSubstitute(substitutions);
    expect(screen.getByText(texts.laterText)).toBeOnTheScreen();

    await fireEvent.press(screen.getByTestId('candidate-u-cris'));
    await act(async () => router.back());
    expect(screen.getByText(texts.title)).toBeOnTheScreen();
    expect(screen.getByText('Cris Teste')).toBeOnTheScreen();
    await saveWithDeclaration();

    expect(substitutions.update).toHaveBeenCalledWith('sub-1', 1, { substituteId: 'u-cris' });
    expect(await screen.findByText(texts.saved('Cris Teste', null))).toBeOnTheScreen();
  });

  it('takes a 409 about the new substitute back to the choice (§41)', async () => {
    const substitutions = await open(withBia(), { id: 'u-ana', role: 'TEACHER' });
    substitutions.update.mockRejectedValueOnce(
      new ApiError(
        409,
        'SCHEDULE_CONFLICT',
        null,
        [],
        [
          {
            code: 'SUBSTITUTE_SCHEDULE_CONFLICT',
            date: '2026-10-14',
            start_time: '08:20',
            end_time: '09:10',
            teacher_name: 'Cris Teste',
          },
        ],
      ),
    );
    await toSubstitute(substitutions);
    await fireEvent.press(screen.getByTestId('candidate-u-cris'));
    await fireEvent.press(screen.getByTestId('save'));
    await fireEvent.press(screen.getByText(texts.swapConfirm));
    await fireEvent.press(screen.getByText(formTexts.declarationAccept));

    await fireEvent.press(await screen.findByText(formTexts.goToSubstitute));
    expect(screen.getByText(texts.substituteTitle)).toBeOnTheScreen();
  });

  it('shows the M-06 notes to an ADMIN on a completed one and warns on a lesson change', async () => {
    const completed = withBia({ status: 'COMPLETED', date: '2026-10-08' });
    const substitutions = await open(completed, { id: 'u-adm', role: 'ADMIN' });

    expect(screen.getByText(texts.completedInfo('Bia Teste'))).toBeOnTheScreen();
    expect(screen.getByText(texts.pastDate)).toBeOnTheScreen();
    expect(screen.getByText(texts.justificationCompleted)).toBeOnTheScreen();

    await fireEvent.press(screen.getByTestId('date'));
    await fireEvent.press(screen.getByTestId('day-2026-10-21'));
    await fireEvent.press(screen.getByTestId('calendar-confirm'));
    await fireEvent.press(screen.getByTestId('slot-s2'));
    await fireEvent.press(screen.getByTestId('save'));

    expect(screen.getByText(texts.reconfirmTitle('Bia Teste'))).toBeOnTheScreen();
    expect(screen.getByText(texts.reconfirmCompletedText)).toBeOnTheScreen();
    await fireEvent.press(screen.getAllByText(texts.save).at(-1)!);
    await fireEvent.press(screen.getByText(formTexts.declarationAccept));
    await waitFor(() =>
      expect(substitutions.update).toHaveBeenCalledWith('sub-1', 3, { date: '2026-10-21' }),
    );
  });
});

describe('the edit of a class swap (M5 A2, B2)', () => {
  const ana = { id: 'u-ana', role: 'TEACHER' } as const;
  const physics = { offeringId: 'k-2a__s-fis', subjectId: 's-fis', subjectName: 'Física I' };
  const swap = (overrides: Partial<Substitution> = {}) =>
    makeSubstitution({
      status: 'CONFIRMED',
      type: 'CLASS_SWAP',
      substituteId: 'u-bia',
      substituteName: 'Bia Teste',
      participantIds: ['u-ana', 'u-bia'],
      classSwap: { ...physics, date: '2026-10-16', timeSlots: [slot('s4', '10:20', '11:10', 4)] },
      ...overrides,
    });
  const biaLessons: ScheduleOccurrence[] = [
    {
      ...occurrences[0]!,
      ...physics,
      date: '2026-10-16',
      timeSlots: [slot('s4', '10:20', '11:10', 4)],
    },
    {
      ...occurrences[0]!,
      ...physics,
      date: '2026-10-19',
      timeSlots: [slot('s1', '07:30', '08:20', 1)],
    },
  ];
  const person = (id: string, name: string) => ({
    id,
    name,
    email: `${id.slice(2)}@school.example`,
    photoUrl: null,
    available: true,
    conflict: null,
  });
  const swapMocks = (repository: ReturnType<typeof fakeSubstitutionRepository>) => {
    repository.candidates.mockResolvedValue([
      person('u-bia', 'Bia Teste'),
      person('u-cris', 'Cris Teste'),
    ]);
    (repository.occurrences as jest.Mock).mockImplementation(async (id: string) =>
      id === 'u-ana' ? occurrences : biaLessons,
    );
  };

  async function toSwapTeacher() {
    await fireEvent.press(screen.getByTestId('change-substitute'));
    expect(screen.getByText(formTexts.modeTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('continue'));
    await screen.findByTestId('candidate-u-cris');
  }

  async function pickLesson(title: string) {
    await fireEvent.press(await screen.findByText(title));
    await waitFor(() => expect(screen.getByTestId('continue')).toBeEnabled());
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.press(screen.getByTestId('continue'));
    await screen.findByText(texts.title);
  }

  it('shows the swap card and saves a new lesson of the same teacher after the reconfirmation', async () => {
    const substitutions = await open(swap(), ana, { prepare: swapMocks });
    expect(screen.getByText(texts.swapCard)).toBeOnTheScreen();
    expect(
      screen.getByText(texts.swapLessonValue('Sex, 16/10', '10:20–11:10', 'Física I')),
    ).toBeOnTheScreen();
    expect(screen.getByText(texts.swapReconfirmInfo('Bia Teste'))).toBeOnTheScreen();

    await toSwapTeacher();
    await fireEvent.press(screen.getByTestId('continue'));
    await pickLesson('Seg, 19/10 · 07:30–08:20');
    await fireEvent.press(screen.getByTestId('save'));
    expect(screen.getByText(texts.reconfirmTitle('Bia Teste'))).toBeOnTheScreen();
    await fireEvent.press(screen.getAllByText(texts.save).at(-1)!);

    expect(screen.queryByText(texts.declarationTitle)).toBeNull();
    expect(substitutions.update).toHaveBeenCalledWith('sub-1', 1, {
      classSwap: {
        teacherId: 'u-bia',
        offeringId: 'k-2a__s-fis',
        date: '2026-10-19',
        timeSlotIds: ['s1'],
      },
    });
  });

  it('changes the swap teacher after W2', async () => {
    const substitutions = await open(swap(), ana, { prepare: swapMocks });
    await toSwapTeacher();
    await fireEvent.press(screen.getByTestId('candidate-u-cris'));
    await fireEvent.press(screen.getByTestId('continue'));
    await pickLesson('Sex, 16/10 · 10:20–11:10');

    await fireEvent.press(screen.getByTestId('save'));
    expect(
      screen.getByText(texts.swapTeacherText('Bia Teste', 'sex 16/10', 'Cris Teste')),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.swapConfirm));

    expect(substitutions.update).toHaveBeenCalledWith('sub-1', 1, {
      classSwap: {
        teacherId: 'u-cris',
        offeringId: 'k-2a__s-fis',
        date: '2026-10-16',
        timeSlotIds: ['s4'],
      },
    });
  });

  it('removes the swap after W3, back to Aguardando substituto', async () => {
    const substitutions = await open(swap(), ana, { prepare: swapMocks });
    await toSwapTeacher();
    await fireEvent.press(screen.getByText(texts.removeSwapRow));
    await fireEvent.press(screen.getByTestId('save'));

    expect(screen.getByText(texts.removeSwapText('Bia Teste', 'sex 16/10'))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.removeConfirm));
    expect(substitutions.update).toHaveBeenCalledWith('sub-1', 1, { classSwap: null });
  });

  it('turns a swap into an activity application, keeping the teacher (B2 row 8)', async () => {
    const substitutions = await open(swap(), ana, { prepare: swapMocks });
    await fireEvent.press(screen.getByTestId('change-substitute'));
    await fireEvent.press(screen.getByTestId('mode-activity'));
    expect(screen.getByText(texts.swapToActivity('Bia Teste', 'sex 16/10'))).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('continue'));
    await act(async () => router.back());

    await fireEvent.press(screen.getByTestId('save'));
    await fireEvent.press(screen.getAllByText(texts.save).at(-1)!);
    await fireEvent.press(screen.getByText(formTexts.declarationAccept));
    expect(substitutions.update).toHaveBeenCalledWith('sub-1', 1, { type: 'ACTIVITY_APPLICATION' });
  });

  it('opens on the swap teacher for "Escolher troca" after a decline', async () => {
    const declined = swap({
      status: 'PENDING_SUBSTITUTE',
      substituteId: null,
      substituteName: null,
      classSwap: null,
      participantIds: ['u-ana'],
    });
    const substitutions = await open(declined, ana, { openSwap: true, prepare: swapMocks });
    await fireEvent.press(await screen.findByTestId('candidate-u-bia'));
    await fireEvent.press(screen.getByTestId('continue'));
    await pickLesson('Sex, 16/10 · 10:20–11:10');

    await fireEvent.press(screen.getByTestId('save'));
    expect(substitutions.update).toHaveBeenCalledWith('sub-1', 1, {
      classSwap: {
        teacherId: 'u-bia',
        offeringId: 'k-2a__s-fis',
        date: '2026-10-16',
        timeSlotIds: ['s4'],
      },
    });
  });

  it('leaves "Escolher troca" with one back from the swap teacher, asking first after a choice', async () => {
    const declined = swap({
      status: 'PENDING_SUBSTITUTE',
      substituteId: null,
      substituteName: null,
      classSwap: null,
      participantIds: ['u-ana'],
    });
    await open(declined, ana, { openSwap: true, prepare: swapMocks });

    await fireEvent.press(await screen.findByTestId('candidate-u-bia'));
    await fireEvent.press(screen.getByTestId('continue'));
    await fireEvent.press(await screen.findByText('Sex, 16/10 · 10:20–11:10'));
    await act(async () => router.back());
    expect(screen.getByText(formTexts.swapTeacherTitle)).toBeOnTheScreen();
    await act(async () => router.back());
    expect(screen.getByText(formTexts.discardTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(formTexts.discardConfirm));
    expect(await screen.findByText('detail')).toBeOnTheScreen();
  });

  it('leaves "Escolher troca" at once when nothing was chosen', async () => {
    const declined = swap({
      status: 'PENDING_SUBSTITUTE',
      substituteId: null,
      substituteName: null,
      classSwap: null,
      participantIds: ['u-ana'],
    });
    await open(declined, ana, { openSwap: true, prepare: swapMocks });
    await screen.findByTestId('candidate-u-bia');

    await act(async () => router.back());
    expect(await screen.findByText('detail')).toBeOnTheScreen();
  });
  describe('locked by its dependents (P41)', () => {
    const dependent = (id: string, className = '3º Ano Beta'): DependentRef => ({
      substitutionId: id,
      teacherName: 'Bia Teste',
      date: '2026-10-16',
      startTime: '10:20',
      endTime: '11:10',
      className,
      requesterId: 'u-hen',
      requesterName: 'Henrique Teste',
      substituteId: 'u-bia',
      substituteName: 'Bia Teste',
      status: 'CONFIRMED',
    });

    it('locks the lesson and the swap, opens the dependent and saves only the justification', async () => {
      const substitutions = await open(swap({ dependents: [dependent('sub-2')] }), ana, {
        prepare: swapMocks,
      });

      expect(screen.getByText(texts.lockedOne('Bia Teste', 'sex, 16/10'))).toBeOnTheScreen();
      expect(screen.getAllByText(texts.lockedField('Bia', 'sex, 16/10'))).toHaveLength(4);
      expect(screen.getByTestId('course')).toHaveDisplayValue('Curso Técnico Alfa');
      expect(screen.getByTestId('date')).toHaveDisplayValue('Qua, 14/10/2026');
      expect(screen.getByTestId('slot-s2')).toBeDisabled();
      expect(screen.queryByTestId('change-substitute')).toBeNull();
      expect(screen.queryByText(texts.swapReconfirmInfo('Bia Teste'))).toBeNull();

      await fireEvent.changeText(screen.getByTestId('justification'), 'Orientação de estágio.');
      await fireEvent.press(screen.getByTestId('save'));
      expect(screen.queryByText(texts.reconfirmTitle('Bia Teste'))).toBeNull();
      expect(substitutions.update).toHaveBeenCalledWith('sub-1', 1, {
        justification: 'Orientação de estágio.',
      });
    });

    it('opens the dependent from the strip, and the list when there are several', async () => {
      await open(swap({ dependents: [dependent('sub-2')] }), ana, { prepare: swapMocks });
      await fireEvent.press(screen.getByText(t.detail.seeSubstitution));
      expect(await screen.findByText('dependent sub-2')).toBeOnTheScreen();
    });

    it('lists several dependents in the same sheet', async () => {
      await open(
        swap({ dependents: [dependent('sub-2'), dependent('sub-3', '1º Ano Beta')] }),
        ana,
        { prepare: swapMocks },
      );

      expect(screen.getByText(texts.lockedMany(2))).toBeOnTheScreen();
      expect(screen.getAllByText(texts.lockedFieldMany)).toHaveLength(4);
      await fireEvent.press(screen.getByText(t.detail.seeSubstitutions));
      expect(screen.getByText(t.detail.dependentsTitle)).toBeOnTheScreen();
      await fireEvent.press(screen.getByTestId('dependent-sub-3'));
      expect(await screen.findByText('dependent sub-3')).toBeOnTheScreen();
    });

    it('drops what was being changed when a dependent appears meanwhile', async () => {
      const substitution = swap();
      const substitutions = await open(substitution, ana, { prepare: swapMocks });
      await fireEvent.press(screen.getByTestId('change-substitute'));
      await fireEvent.press(screen.getByTestId('mode-activity'));

      const listener: SubstitutionListener = substitutions.watch.mock.calls[0]![1];
      await act(async () => listener.onData({ ...substitution, dependents: [dependent('sub-2')] }));
      expect(screen.getByText(texts.title)).toBeOnTheScreen();
      expect(
        screen.getByText(`${texts.lockedOne('Bia Teste', 'sex, 16/10')} ${texts.lockedDiscarded}`),
      ).toBeOnTheScreen();

      await fireEvent.changeText(screen.getByTestId('justification'), 'Orientação de estágio.');
      await fireEvent.press(screen.getByTestId('save'));
      expect(substitutions.update).toHaveBeenCalledWith('sub-1', 1, {
        justification: 'Orientação de estágio.',
      });
    });
  });
});
