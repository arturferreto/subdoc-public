import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, fireEvent, render, screen } from '@testing-library/react-native';

import type { SubstitutionListener } from '@/data/repositories/substitution-repository';
import type { UserRepository } from '@/data/repositories/user-repository';
import { ApiError, NetworkError } from '@/domain/errors';
import type { DependentRef, Substitution } from '@/domain/models/substitution';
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

import { SubstitutionDetailScreen } from '../SubstitutionDetailScreen';

jest.mock('@/firebase', () => ({}));
jest.mock('@/domain/time/month-grid', () => ({
  ...jest.requireActual('@/domain/time/month-grid'),
  todayIn: () => '2026-10-13',
}));
let mockOnline = true;
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => mockOnline }));
const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

const texts = t.detail;

async function show(substitution: Substitution, me: { id: string; role: 'TEACHER' | 'ADMIN' }) {
  const state: SessionState = {
    status: 'signedIn',
    me: makeMe(me),
    offline: false,
    notificationPrompt: false,
  };
  const service = {
    getState: () => state,
    subscribe: () => () => undefined,
    handleApiError: () => false,
  } as unknown as SessionService;
  const substitutions = fakeSubstitutionRepository([], substitution);
  await render(
    <QueryClientProvider client={new QueryClient()}>
      <SessionProvider service={service}>
        <RepositoriesProvider
          repositories={{
            users: {} as UserRepository,
            ...emptyAcademicRepositories(),
            substitutions,
          }}
        >
          <ToastProvider>
            <SubstitutionDetailScreen substitutionId="sub-1" />
          </ToastProvider>
        </RepositoriesProvider>
      </SessionProvider>
    </QueryClientProvider>,
  );
  return substitutions;
}

const cancelled = makeSubstitution({
  status: 'CANCELLED',
  version: 3,
  cancellationReason: 'Reunião adiada.',
  cancelledByName: 'Ana Teste',
  cancelledAt: new Date('2026-10-13T12:00:00Z'),
});

beforeEach(() => {
  mockOnline = true;
  mockPush.mockClear();
});

jest.setTimeout(60_000);

describe('SUB-04 Cancelar', () => {
  it('asks for the reason, then cancels with the version on screen', async () => {
    const substitutions = await show(makeSubstitution({ version: 2 }), {
      id: 'u-ana',
      role: 'TEACHER',
    });

    await fireEvent.press(screen.getByTestId('cancel-open'));
    expect(screen.getByText(texts.cancelTitle)).toBeOnTheScreen();
    expect(screen.getByText('Qua, 14/10 · 08:20–09:10 · 2º Ano Alfa')).toBeOnTheScreen();
    expect(screen.getByTestId('cancel-confirm')).toBeDisabled();

    await fireEvent.changeText(screen.getByTestId('cancel-reason'), 'Aula remarcada.');
    await fireEvent.press(screen.getByTestId('cancel-confirm'));

    expect(substitutions.cancel).toHaveBeenCalledWith('sub-1', 2, 'Aula remarcada.');
    expect(await screen.findByText(texts.cancelled)).toBeOnTheScreen();
    expect(screen.queryByText(texts.cancelTitle)).toBeNull();
  });

  it('sends the version seen when the sheet opened, and warns when it changed (I-1, ARQ-11)', async () => {
    const substitution = makeSubstitution({ version: 2 });
    const substitutions = await show(substitution, { id: 'u-ana', role: 'TEACHER' });

    await fireEvent.press(screen.getByTestId('cancel-open'));
    expect(screen.getByText(texts.cancelReasonNeeded)).toBeOnTheScreen();
    const listener: SubstitutionListener = substitutions.watch.mock.calls[0]![1];
    await act(async () => listener.onData({ ...substitution, version: 3 }));
    expect(screen.getByText(t.catalog.versionMismatch)).toBeOnTheScreen();

    await fireEvent.changeText(screen.getByTestId('cancel-reason'), 'Aula remarcada.');
    expect(screen.getByText(texts.reasonHelp)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('cancel-confirm'));

    expect(substitutions.cancel).toHaveBeenCalledWith('sub-1', 2, 'Aula remarcada.');
  });

  it('closes with a message when someone else already cancelled it (S-2)', async () => {
    const substitutions = await show(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });
    substitutions.cancel.mockRejectedValueOnce(new ApiError(409, 'INVALID_STATUS_TRANSITION'));

    await fireEvent.press(screen.getByTestId('cancel-open'));
    await fireEvent.changeText(screen.getByTestId('cancel-reason'), 'Aula remarcada.');
    await fireEvent.press(screen.getByTestId('cancel-confirm'));

    expect(await screen.findByText(texts.alreadyCancelled)).toBeOnTheScreen();
    expect(screen.queryByText(texts.cancelTitle)).toBeNull();
  });

  it('keeps the sheet with the message when it was completed meanwhile', async () => {
    const substitutions = await show(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });
    substitutions.cancel.mockRejectedValueOnce(new ApiError(403, 'SUBSTITUTION_COMPLETED'));

    await fireEvent.press(screen.getByTestId('cancel-open'));
    await fireEvent.changeText(screen.getByTestId('cancel-reason'), 'Aula remarcada.');
    await fireEvent.press(screen.getByTestId('cancel-confirm'));

    expect(await screen.findByText(texts.completedOnlyAdmin)).toBeOnTheScreen();
    expect(screen.getByText(texts.cancelTitle)).toBeOnTheScreen();
  });

  it('says nothing was saved when the connection fails', async () => {
    const substitutions = await show(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });
    substitutions.cancel.mockRejectedValueOnce(new NetworkError());

    await fireEvent.press(screen.getByTestId('cancel-open'));
    await fireEvent.changeText(screen.getByTestId('cancel-reason'), 'Aula remarcada.');
    await fireEvent.press(screen.getByTestId('cancel-confirm'));

    expect(await screen.findByText(t.catalog.networkError)).toBeOnTheScreen();
  });

  it('is not offered to a teacher without relation, nor to the requester of a completed one', async () => {
    await show(makeSubstitution(), { id: 'u-noa', role: 'TEACHER' });
    expect(screen.queryByTestId('cancel-open')).toBeNull();

    await show(makeSubstitution({ status: 'COMPLETED' }), { id: 'u-ana', role: 'TEACHER' });
    expect(screen.queryByTestId('cancel-open')).toBeNull();
  });

  it('is disabled without a connection (§83)', async () => {
    mockOnline = false;
    await show(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });

    expect(screen.getByTestId('cancel-open')).toBeDisabled();
  });
});

describe('Revisão necessária (M-12)', () => {
  const marked = makeSubstitution({
    status: 'CONFIRMED',
    substituteId: 'u-bia',
    substituteName: 'Bia Teste',
    participantIds: ['u-ana', 'u-bia'],
    reviewRequired: true,
    reviewReasonCode: 'LESSON_NOT_IN_REQUESTER_SCHEDULE',
  });

  it('shows the badge and why, with Revisar for the requester', async () => {
    await show(marked, { id: 'u-ana', role: 'TEACHER' });

    expect(screen.getByText(t.review.badge)).toBeOnTheScreen();
    expect(screen.getByText(t.review.strip(t.review.notInSchedule(null)))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.review.revise));
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]/edit',
      params: { id: 'sub-1' },
    });
  });

  it('only informs whoever cannot edit', async () => {
    await show(marked, { id: 'u-bia', role: 'TEACHER' });

    expect(screen.getByText(t.review.strip(t.review.notInSchedule('Ana Teste')))).toBeOnTheScreen();
    expect(screen.queryByText(t.review.revise)).toBeNull();
  });
});

describe('Editar (5.3)', () => {
  it('offers Editar and Editar justificativa to the requester', async () => {
    await show(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });

    await fireEvent.press(screen.getByTestId('edit-open'));
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]/edit',
      params: { id: 'sub-1' },
    });
    expect(await screen.findByTestId('edit-justification')).toBeOnTheScreen();
  });

  it('offers Editar without the justification link to an ADMIN who is not the requester', async () => {
    await show(makeSubstitution(), { id: 'u-adm', role: 'ADMIN' });

    expect(screen.getByTestId('edit-open')).toBeOnTheScreen();
    expect(screen.queryByTestId('edit-justification')).toBeNull();
  });

  it('offers neither to a teacher without relation', async () => {
    await show(makeSubstitution(), { id: 'u-noa', role: 'TEACHER' });

    expect(screen.queryByTestId('edit-open')).toBeNull();
  });
});

describe('SUB-07 Reabrir (M-04)', () => {
  it('reopens with the version on screen and shows the toast', async () => {
    const substitutions = await show(cancelled, { id: 'u-ana', role: 'TEACHER' });

    expect(screen.queryByTestId('cancel-open')).toBeNull();
    await fireEvent.press(screen.getByTestId('reopen-open'));
    expect(screen.getByText(texts.reopenWithout)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.reopenConfirm));

    expect(substitutions.reopen).toHaveBeenCalledWith('sub-1', 3);
    expect(
      await screen.findByText('Substituição reaberta. Aviso enviado à Direção de Ensino.'),
    ).toBeOnTheScreen();
  });

  it('shows a 422 inside the dialog and leaves only Voltar', async () => {
    const substitutions = await show(cancelled, { id: 'u-adm', role: 'ADMIN' });
    substitutions.reopen.mockRejectedValueOnce(
      new ApiError(422, 'LESSON_NOT_IN_REQUESTER_SCHEDULE'),
    );

    await fireEvent.press(screen.getByTestId('reopen-open'));
    await fireEvent.press(screen.getByText(texts.reopenConfirm));

    expect(await screen.findByText(texts.reopenNotInSchedule('Ana Teste'))).toBeOnTheScreen();
    expect(screen.queryByText(texts.reopenConfirm)).toBeNull();
    expect(screen.getByText(texts.back)).toBeOnTheScreen();
  });

  it('turns a 409 into "Não foi possível reabrir" with the way to the record', async () => {
    const substitutions = await show(cancelled, { id: 'u-ana', role: 'TEACHER' });
    substitutions.reopen.mockRejectedValueOnce(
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
            conflicting_substitution_id: 'sub-other',
          },
        ],
      ),
    );

    await fireEvent.press(screen.getByTestId('reopen-open'));
    await fireEvent.press(screen.getByText(texts.reopenConfirm));

    expect(await screen.findByText(texts.reopenFailedTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('reopen-open-conflict'));
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]',
      params: { id: 'sub-other' },
    });
  });

  it('explains why a cancelled one with a past date cannot be reopened', async () => {
    await show({ ...cancelled, date: '2026-10-05' }, { id: 'u-ana', role: 'TEACHER' });

    expect(screen.queryByTestId('reopen-open')).toBeNull();
    expect(screen.getByText(texts.pastNote)).toBeOnTheScreen();
  });

  it('shows the automatic cancellation from its code, never the API reason (M-13)', async () => {
    const automatic = {
      ...cancelled,
      cancellationReason: null,
      cancellationReasonCode: 'REQUESTER_DEACTIVATED',
      cancelledByName: null,
      cancelledAt: new Date('2026-10-13T19:20:00Z'),
    };
    await show(automatic, { id: 'u-adm', role: 'ADMIN' });

    expect(screen.getByText(texts.cancelledAutomatically)).toBeOnTheScreen();
    expect(screen.getByText('13/10/2026 às 16:20')).toBeOnTheScreen();
    expect(screen.getByText(texts.requesterDeactivated)).toBeOnTheScreen();
    expect(screen.queryByText(texts.cancelledBy)).toBeNull();
    expect(screen.getByText(texts.reopensIfActive)).toBeOnTheScreen();
  });

  it('names no one for an imported cancellation, keeping the reason of the sheet (P19)', async () => {
    await show(
      { ...cancelled, origin: 'IMPORT', cancelledByName: 'Ana Admin' },
      { id: 'u-adm', role: 'ADMIN' },
    );

    expect(screen.getByText(texts.cancelledBy)).toBeOnTheScreen();
    expect(screen.getByText(texts.importedRecord)).toBeOnTheScreen();
    expect(screen.queryByText('Ana Admin')).toBeNull();
    expect(screen.queryByText(texts.cancelledAt)).toBeNull();
    expect(screen.getByText('Reunião adiada.')).toBeOnTheScreen();
  });

  it('never shows a technical reason that comes with the code', async () => {
    await show(
      {
        ...cancelled,
        cancellationReason: 'Requester deactivated',
        cancellationReasonCode: 'REQUESTER_DEACTIVATED',
      },
      { id: 'u-adm', role: 'ADMIN' },
    );

    expect(screen.queryByText('Requester deactivated')).toBeNull();
    expect(screen.getByText(texts.requesterDeactivated)).toBeOnTheScreen();
  });

  it('offers nothing to a teacher without relation', async () => {
    await show(cancelled, { id: 'u-noa', role: 'TEACHER' });

    expect(screen.queryByTestId('reopen-open')).toBeNull();
    expect(screen.queryByText(texts.pastNote)).toBeNull();
  });

  const withSubstitute = { ...cancelled, substituteId: 'u-bia', substituteName: 'Bia Teste' };

  it('says the substitute must accept again, if still free, and keeps them (P38)', async () => {
    await show(withSubstitute, { id: 'u-ana', role: 'TEACHER' });

    await fireEvent.press(screen.getByTestId('reopen-open'));
    expect(screen.getByText(texts.reopenWith('Bia Teste'))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.reopenConfirm));

    expect(await screen.findByText(texts.reopenedToast('Bia Teste'))).toBeOnTheScreen();
  });

  it('tells when the reopening dropped the substitute (P38)', async () => {
    const substitutions = await show(withSubstitute, { id: 'u-ana', role: 'TEACHER' });
    substitutions.reopen.mockResolvedValueOnce({ substituteDropped: true });

    await fireEvent.press(screen.getByTestId('reopen-open'));
    await fireEvent.press(screen.getByText(texts.reopenConfirm));

    expect(await screen.findByText(texts.reopenedDropped('Bia Teste'))).toBeOnTheScreen();
  });
});

describe('ADMIN on a completed substitution (M-06)', () => {
  it('warns in the cancel sheet that it cannot be reopened later', async () => {
    const completed = makeSubstitution({
      status: 'COMPLETED',
      date: '2026-10-08',
      substituteId: 'u-bia',
      substituteName: 'Bia Teste',
    });
    await show(completed, { id: 'u-adm', role: 'ADMIN' });

    await fireEvent.press(screen.getByTestId('cancel-open'));

    expect(screen.getByText(texts.completedCancel)).toBeOnTheScreen();
  });
});

describe('Definir substituto', () => {
  const people = [
    {
      id: 'u-bia',
      name: 'Bia Teste',
      email: 'bia@school.example',
      photoUrl: null,
      available: true,
      conflict: null,
    },
    {
      id: 'u-cris',
      name: 'Cris Teste',
      email: 'cris@school.example',
      photoUrl: null,
      available: false,
      conflict: { code: 'SUBSTITUTE_SCHEDULE_CONFLICT', start_time: '08:20' },
    },
  ];

  async function pickBia(substitutions: ReturnType<typeof fakeSubstitutionRepository>) {
    substitutions.candidates.mockResolvedValue(people);
    await fireEvent.press(screen.getByText(texts.setSubstitute));
    await fireEvent.press(await screen.findByTestId('candidate-u-bia'));
  }

  it('picks a free teacher, confirms the declaration and saves the version on screen', async () => {
    const substitutions = await show(makeSubstitution({ version: 2 }), {
      id: 'u-ana',
      role: 'TEACHER',
    });
    substitutions.candidates.mockResolvedValue(people);

    await fireEvent.press(screen.getByText(texts.setSubstitute));
    expect(
      screen.getByText('Qua, 14/10 · 08:20–09:10 · 2º Ano Alfa · Matemática II'),
    ).toBeOnTheScreen();
    expect(await screen.findByTestId('candidate-u-cris')).toBeDisabled();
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
    expect(screen.getByTestId('substitute-confirm')).toBeDisabled();
    expect(screen.getByText(texts.pickSubstitute)).toBeOnTheScreen();

    await fireEvent.press(screen.getByTestId('candidate-u-bia'));
    await fireEvent.press(screen.getByText(texts.pick('Bia Teste')));
    expect(screen.getByText(t.editSubstitution.declarationTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.newSubstitution.declarationAccept));

    expect(substitutions.changeSubstitute).toHaveBeenCalledWith('sub-1', 2, 'u-bia');
    expect(await screen.findByText(texts.substituteSet('Bia Teste'))).toBeOnTheScreen();
    expect(screen.queryByTestId('substitute-confirm')).toBeNull();
  });

  it('asks for the requester when an ADMIN defines it, declaring on their behalf', async () => {
    const substitutions = await show(makeSubstitution(), { id: 'u-adm', role: 'ADMIN' });

    await pickBia(substitutions);
    await fireEvent.press(screen.getByTestId('substitute-confirm'));

    expect(substitutions.candidates).toHaveBeenCalledWith(
      expect.objectContaining({ requesterId: 'u-ana' }),
      'SUBSTITUTE',
    );
    expect(screen.getByText(t.newSubstitution.declarationOnBehalf('Ana Teste'))).toBeOnTheScreen();
  });

  it('shows a conflict found on saving and loads the list again (§41)', async () => {
    const substitutions = await show(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });
    substitutions.changeSubstitute.mockRejectedValueOnce(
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
            teacher_name: 'Bia Teste',
          },
        ],
      ),
    );

    await pickBia(substitutions);
    await fireEvent.press(screen.getByTestId('substitute-confirm'));
    await fireEvent.press(screen.getByText(t.newSubstitution.declarationAccept));

    const when = t.newSubstitution.when('qua, 14/10', '08:20', '09:10');
    expect(
      await screen.findByText(t.newSubstitution.substituteBusy('Bia Teste', when)),
    ).toBeOnTheScreen();
    expect(substitutions.candidates).toHaveBeenCalledTimes(2);
    expect(screen.getByTestId('substitute-confirm')).toBeDisabled();
  });

  it('retries with the newer version after a 412, keeping the choice (ARQ-11)', async () => {
    const substitution = makeSubstitution({ version: 2 });
    const substitutions = await show(substitution, { id: 'u-ana', role: 'TEACHER' });
    substitutions.changeSubstitute.mockRejectedValueOnce(new ApiError(412, 'VERSION_MISMATCH'));

    await pickBia(substitutions);
    await fireEvent.press(screen.getByTestId('substitute-confirm'));
    await fireEvent.press(screen.getByText(t.newSubstitution.declarationAccept));
    expect(await screen.findByText(t.catalog.versionMismatch)).toBeOnTheScreen();

    const listener: SubstitutionListener = substitutions.watch.mock.calls[0]![1];
    await act(async () => listener.onData({ ...substitution, version: 3 }));
    expect(screen.queryByText(t.catalog.versionMismatch)).toBeNull();
    await fireEvent.press(screen.getByText(texts.pick('Bia Teste')));
    await fireEvent.press(screen.getByText(t.newSubstitution.declarationAccept));

    expect(substitutions.changeSubstitute).toHaveBeenLastCalledWith('sub-1', 3, 'u-bia');
  });

  it('is offered only to the requester and the ADMINs, and only online', async () => {
    await show(makeSubstitution(), { id: 'u-noa', role: 'TEACHER' });
    expect(screen.queryByText(texts.setSubstitute)).toBeNull();

    mockOnline = false;
    await show(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });
    expect(screen.getByText(texts.pendingBanner)).toBeOnTheScreen();
    expect(screen.queryByText(texts.setSubstitute)).toBeNull();
  });
});

describe('Escolher troca (M5 A2)', () => {
  it('opens the edit on the swap teacher of a swap without its side', async () => {
    mockPush.mockClear();
    const declined = makeSubstitution({ type: 'CLASS_SWAP', classSwap: null });
    await show(declined, { id: 'u-ana', role: 'TEACHER' });

    expect(screen.getByText(texts.substitute)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.chooseSwap));
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]/edit',
      params: { id: 'sub-1', view: 'swap' },
    });
  });
});

describe('Bloqueio por dependência (P41 a)', () => {
  const dependent = (id: string, overrides: Partial<DependentRef> = {}): DependentRef => ({
    substitutionId: id,
    teacherName: 'Bia Teste',
    date: '2026-10-16',
    startTime: '10:20',
    endTime: '11:10',
    className: '3º Ano Beta',
    requesterId: 'u-hen',
    requesterName: 'Henrique Teste',
    substituteId: 'u-bia',
    substituteName: 'Bia Teste',
    status: 'CONFIRMED',
    ...overrides,
  });
  const swap = (dependents: DependentRef[]) =>
    makeSubstitution({
      status: 'CONFIRMED',
      type: 'CLASS_SWAP',
      substituteId: 'u-bia',
      substituteName: 'Bia Teste',
      participantIds: ['u-ana', 'u-bia'],
      classSwap: {
        offeringId: 'k-2a__s-fis',
        subjectId: 's-fis',
        subjectName: 'Física I',
        date: '2026-10-16',
        timeSlots: [],
      },
      dependents,
    });

  it('says why a swap with a dependent cannot be cancelled, and opens the dependent', async () => {
    mockPush.mockClear();
    const substitutions = await show(swap([dependent('sub-2')]), { id: 'u-ana', role: 'TEACHER' });

    expect(
      screen.getByText(texts.dependencyOne('Bia Teste', 'sex, 16/10', '10:20–11:10')),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getByLabelText(texts.blockedLabel(texts.cancel)));
    expect(screen.getByText(texts.blockedTitle.cancel)).toBeOnTheScreen();
    expect(screen.getByText(texts.blockedOne)).toBeOnTheScreen();
    expect(screen.getByText('Henrique Teste → Bia Teste')).toBeOnTheScreen();
    expect(screen.getByText('Sex, 16/10 · 10:20–11:10 · 3º Ano Beta')).toBeOnTheScreen();
    expect(substitutions.cancel).not.toHaveBeenCalled();
    await fireEvent.press(screen.getByTestId('dependency-see'));
    expect(mockPush).toHaveBeenCalledWith({
      pathname: '/substitutions/[id]',
      params: { id: 'sub-2' },
    });
  });

  it('shows up to three dependents, then all of them in the same sheet (M5-6)', async () => {
    const many = ['sub-2', 'sub-3', 'sub-4', 'sub-5', 'sub-6'].map((id, index) =>
      dependent(id, {
        requesterId: index === 1 ? 'u-ana' : 'u-hen',
        className: `${index + 1}º Ano Beta`,
      }),
    );
    await show(swap(many), { id: 'u-ana', role: 'TEACHER' });

    expect(screen.getByText(texts.dependencyMany(5))).toBeOnTheScreen();
    await fireEvent.press(screen.getByLabelText(texts.blockedLabel(texts.cancel)));
    expect(screen.getByText(texts.blockedMany)).toBeOnTheScreen();
    expect(screen.getByText(texts.andMore(2))).toBeOnTheScreen();
    expect(screen.getByText('Você → Bia Teste')).toBeOnTheScreen();
    expect(screen.queryByText('Sex, 16/10 · 10:20–11:10 · 4º Ano Beta')).toBeNull();

    await fireEvent.press(screen.getByTestId('dependency-see'));
    expect(screen.getByText(texts.dependentsTitle)).toBeOnTheScreen();
    expect(screen.getByText('Sex, 16/10 · 10:20–11:10 · 5º Ano Beta')).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.back));
    expect(screen.getByText(texts.blockedTitle.cancel)).toBeOnTheScreen();
  });

  it('turns the 409 of a dependent that appeared meanwhile into the same sheet', async () => {
    const substitutions = await show(swap([]), { id: 'u-ana', role: 'TEACHER' });
    substitutions.cancel.mockRejectedValueOnce(new ApiError(409, 'DEPENDENT_SUBSTITUTION_EXISTS'));

    await fireEvent.press(screen.getByTestId('cancel-open'));
    await fireEvent.changeText(screen.getByTestId('cancel-reason'), 'Mudança de planos.');
    await fireEvent.press(screen.getByTestId('cancel-confirm'));

    expect(await screen.findByText(texts.blockedTitle.cancel)).toBeOnTheScreen();
  });
});

describe('the link to its leave (V-04)', () => {
  it('opens the whole leave, with its count once the lessons are read', async () => {
    const substitutions = await show(
      makeSubstitution({ leave: { id: 'lv-1', startDate: '2026-11-02', endDate: '2026-11-07' } }),
      { id: 'u-ana', role: 'TEACHER' },
    );

    expect(substitutions.watchLeave).toHaveBeenCalledWith('lv-1', expect.anything());
    expect(screen.getByText(t.leave.partOf(t.leave.dayRange('02/11', '07/11')))).toBeOnTheScreen();
    expect(screen.getByText(t.leave.partOfAll)).toBeOnTheScreen();
    const listener = substitutions.watchLeave.mock.calls[0]![1];
    await act(async () =>
      listener.onData([makeSubstitution(), makeSubstitution({ id: 'sub-2' })], false),
    );
    expect(screen.getByText(t.leave.partOfCount(2))).toBeOnTheScreen();

    await fireEvent.press(screen.getByTestId('detail-leave'));
    expect(mockPush).toHaveBeenCalledWith({ pathname: '/leaves/[id]', params: { id: 'lv-1' } });
  });

  it('has no link for a lesson of no leave', async () => {
    const substitutions = await show(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });

    expect(screen.queryByTestId('detail-leave')).toBeNull();
    expect(substitutions.watchLeave).not.toHaveBeenCalled();
  });
});
