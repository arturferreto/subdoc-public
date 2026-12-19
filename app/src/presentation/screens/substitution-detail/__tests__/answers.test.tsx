import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react-native';

import type { SubstitutionListener } from '@/data/repositories/substitution-repository';
import type { UserRepository } from '@/data/repositories/user-repository';
import { ApiError } from '@/domain/errors';
import type { Release, Substitution } from '@/domain/models/substitution';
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
let mockNow = new Date('2026-10-13T12:00:00-03:00');
jest.mock('@/presentation/hooks/useNow', () => ({ useNow: () => mockNow }));
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => true }));
jest.mock('expo-router', () => ({ useRouter: () => ({ push: jest.fn() }) }));

const texts = t.detail;

async function show(
  substitution: Substitution,
  me: { id: string; role: 'TEACHER' | 'ADMIN' },
  release: Release | null = null,
  prepare: (repository: ReturnType<typeof fakeSubstitutionRepository>) => void = () => undefined,
) {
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
  const substitutions = fakeSubstitutionRepository([], substitution, release);
  prepare(substitutions);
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

const withBia = (overrides: Partial<Substitution> = {}) =>
  makeSubstitution({
    status: 'WAITING_CONFIRMATION',
    version: 5,
    substituteId: 'u-bia',
    substituteName: 'Bia Teste',
    participantIds: ['u-ana', 'u-bia'],
    ...overrides,
  });

const bia = { id: 'u-bia', role: 'TEACHER' } as const;
const admin = { id: 'u-adm', role: 'ADMIN' } as const;

beforeEach(() => {
  mockNow = new Date('2026-10-13T12:00:00-03:00');
});

describe('SUB-05 Aceitar e recusar', () => {
  it('lets the designated answer in the bar and confirms the lesson', async () => {
    const substitutions = await show(withBia(), bia);

    expect(screen.getByText(texts.designated('Ana Teste'))).toBeOnTheScreen();
    expect(screen.queryByTestId('edit-open')).toBeNull();
    await fireEvent.press(screen.getByTestId('accept-open'));
    expect(
      screen.getByText(
        texts.acceptSelf('Matemática II', '2º Ano Alfa', 'na quarta, 14/10', '08:20', '09:10'),
      ),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getAllByText(texts.acceptConfirm).at(-1)!);

    expect(substitutions.accept).toHaveBeenCalledWith('sub-1', 5);
    expect(await screen.findByText(texts.accepted('Ana Teste'))).toBeOnTheScreen();
  });

  it('still answers a lesson that already happened, saying so', async () => {
    await show(withBia({ date: '2026-10-09' }), bia);

    expect(screen.getByText(texts.designatedPast)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('accept-open'));
    expect(screen.getByText(texts.acceptPastSelf('09/10'))).toBeOnTheScreen();
  });

  it('keeps the dialog with the reason when a conflict appeared meanwhile', async () => {
    const substitutions = await show(withBia(), bia);
    substitutions.accept.mockRejectedValueOnce(new ApiError(409, 'SCHEDULE_CONFLICT'));

    await fireEvent.press(screen.getByTestId('accept-open'));
    await fireEvent.press(screen.getAllByText(texts.acceptConfirm).at(-1)!);

    expect(await screen.findByText(texts.acceptConflictSelf)).toBeOnTheScreen();
  });

  it('closes with the reload message when someone else changed it (412)', async () => {
    const substitutions = await show(withBia(), bia);
    substitutions.accept.mockRejectedValueOnce(new ApiError(412, 'VERSION_MISMATCH'));

    await fireEvent.press(screen.getByTestId('accept-open'));
    await fireEvent.press(screen.getAllByText(texts.acceptConfirm).at(-1)!);

    expect(await screen.findByText(t.catalog.versionMismatch)).toBeOnTheScreen();
    expect(screen.queryByText(texts.acceptConfirm)).toBeNull();
  });

  it('declines with the required reason', async () => {
    const substitutions = await show(withBia(), bia);

    await fireEvent.press(screen.getByTestId('decline-open'));
    expect(screen.getByText(texts.declineInfo('Ana Teste'))).toBeOnTheScreen();
    expect(screen.getByTestId('decline-confirm')).toBeDisabled();
    await fireEvent.changeText(screen.getByTestId('decline-reason'), 'Banca no mesmo horário.');
    await fireEvent.press(screen.getByTestId('decline-confirm'));

    expect(substitutions.decline).toHaveBeenCalledWith('sub-1', 5, 'Banca no mesmo horário.');
    expect(await screen.findByText(texts.declined('Ana Teste'))).toBeOnTheScreen();
  });

  it('lets an ADMIN accept on behalf of the substitute (M-05)', async () => {
    const substitutions = await show(withBia(), admin);

    expect(screen.getByTestId('edit-open')).toBeOnTheScreen();
    expect(screen.queryByTestId('accept-open')).toBeNull();
    await fireEvent.press(screen.getByText(texts.respondFor('Bia Teste')));
    expect(screen.getByText(texts.respondText('Bia Teste'))).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('respond-accept'));
    expect(
      screen.getByText(
        texts.acceptOther(
          'Bia Teste',
          'Matemática II',
          '2º Ano Alfa',
          'na quarta, 14/10',
          '08:20',
          '09:10',
        ),
      ),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getAllByText(texts.acceptConfirm).at(-1)!);

    expect(substitutions.accept).toHaveBeenCalledWith('sub-1', 5);
    expect(await screen.findByText(texts.acceptedFor('Bia Teste'))).toBeOnTheScreen();
  });

  it('lets an ADMIN decline on behalf, with the reason', async () => {
    const substitutions = await show(withBia(), admin);

    await fireEvent.press(screen.getByTestId('respond-open'));
    await fireEvent.press(screen.getByTestId('respond-decline'));
    expect(screen.getByText(texts.declineTitleFor('Bia Teste'))).toBeOnTheScreen();
    expect(screen.getByText(texts.declineInfoFor('Ana Teste', 'Bia Teste'))).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByTestId('decline-reason'), 'Avisou por telefone.');
    await fireEvent.press(screen.getByTestId('decline-confirm'));

    expect(substitutions.decline).toHaveBeenCalledWith('sub-1', 5, 'Avisou por telefone.');
    expect(await screen.findByText(texts.declinedFor('Bia Teste'))).toBeOnTheScreen();
  });

  it('offers no answer to the requester or a teacher without relation', async () => {
    await show(withBia(), { id: 'u-ana', role: 'TEACHER' });
    expect(screen.queryByTestId('accept-open')).toBeNull();
    expect(screen.queryByTestId('respond-open')).toBeNull();

    await show(withBia(), { id: 'u-noa', role: 'TEACHER' });
    expect(screen.queryByTestId('decline-open')).toBeNull();
  });

  it('names the ADMIN who accepted on behalf in Pessoas', async () => {
    await show(
      withBia({ status: 'CONFIRMED', confirmedById: 'u-adm', confirmedByName: 'Dora Teste' }),
      { id: 'u-ana', role: 'TEACHER' },
    );

    expect(screen.getByText(texts.confirmedBy)).toBeOnTheScreen();
    expect(screen.getByText('Dora Teste')).toBeOnTheScreen();
  });
});

describe('SUB-06 Desistir (M-05, P31)', () => {
  const confirmed = withBia({ status: 'CONFIRMED', version: 6 });

  it('withdraws before the first period with the required reason', async () => {
    const substitutions = await show(confirmed, bia);

    await fireEvent.press(screen.getByTestId('withdraw-open'));
    expect(
      screen.getByText(texts.withdrawInfo('Ana Teste', 'qua, 14/10', '08:20–09:10')),
    ).toBeOnTheScreen();
    expect(screen.getByTestId('withdraw-confirm')).toBeDisabled();
    await fireEvent.changeText(screen.getByTestId('withdraw-reason'), 'Conselho de classe.');
    await fireEvent.press(screen.getByTestId('withdraw-confirm'));

    expect(substitutions.withdraw).toHaveBeenCalledWith('sub-1', 6, 'Conselho de classe.');
    expect(
      await screen.findByText(
        'Você desistiu da substituição. Aviso enviado a Ana Teste e à Direção de Ensino.',
      ),
    ).toBeOnTheScreen();
  });

  it('is gone once the first period started', async () => {
    mockNow = new Date('2026-10-14T08:20:00-03:00');
    await show(confirmed, bia);

    expect(screen.queryByTestId('withdraw-open')).toBeNull();
  });

  it('explains a 422 that came because the lesson started meanwhile', async () => {
    const substitutions = await show(confirmed, bia);
    substitutions.withdraw.mockRejectedValueOnce(new ApiError(422, 'WITHDRAWAL_DEADLINE_PASSED'));

    await fireEvent.press(screen.getByTestId('withdraw-open'));
    await fireEvent.changeText(screen.getByTestId('withdraw-reason'), 'Conselho de classe.');
    await fireEvent.press(screen.getByTestId('withdraw-confirm'));

    expect(await screen.findByText(texts.lateText('14/10', '08:20'))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.understood));
    expect(screen.queryByText(texts.lateTitle)).toBeNull();
  });
});

describe('Troca de aulas (4.5, 4.7, M5)', () => {
  const swap = (overrides: Partial<Substitution> = {}) =>
    withBia({
      type: 'CLASS_SWAP',
      classSwap: {
        offeringId: 'k-2a__s-fis',
        subjectId: 's-fis',
        subjectName: 'Física I',
        date: '2026-10-16',
        timeSlots: [
          {
            id: 's4',
            name: '4º Período',
            shift: 'MORNING',
            startTime: '10:20',
            endTime: '11:10',
            order: 4,
          },
        ],
      },
      ...overrides,
    });

  it('accepts showing both lessons from the swap teacher', async () => {
    const substitutions = await show(swap(), bia);

    await fireEvent.press(screen.getByTestId('accept-open'));
    expect(screen.getByText(texts.acceptSwapTitle)).toBeOnTheScreen();
    expect(screen.getAllByText('Na aula de Ana · qua 14/10, 08:20–09:10 · 1 período')).toHaveLength(
      2,
    );
    expect(screen.getAllByText('Você dá Física I para o 2º Ano Alfa')).toHaveLength(2);
    expect(screen.getAllByText('Na sua aula · sex 16/10, 10:20–11:10 · 1 período')).toHaveLength(2);
    expect(screen.getAllByText('Ana Teste dá Matemática II para o 2º Ano Alfa')).toHaveLength(2);
    await fireEvent.press(screen.getAllByText(texts.acceptConfirm).at(-1)!);

    expect(substitutions.accept).toHaveBeenCalledWith('sub-1', 5);
  });

  it('declines saying the swap lesson leaves the swap', async () => {
    const substitutions = await show(swap(), bia);

    await fireEvent.press(screen.getByTestId('decline-open'));
    expect(screen.getByText(texts.declineSwapTitle)).toBeOnTheScreen();
    expect(screen.getByText(texts.declineSwapInfo('sex 16/10', 'Ana Teste'))).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByTestId('decline-reason'), 'Visita técnica.');
    await fireEvent.press(screen.getByText(texts.declineSwapConfirm));

    expect(substitutions.decline).toHaveBeenCalledWith('sub-1', 5, 'Visita técnica.');
  });

  it('lets an ADMIN decline for the swap teacher, in the third person', async () => {
    await show(swap(), admin);

    await fireEvent.press(screen.getByTestId('respond-open'));
    await fireEvent.press(screen.getByTestId('respond-decline'));
    expect(
      screen.getByText(texts.declineSwapInfoFor('Bia Teste', 'sex 16/10', 'Ana Teste')),
    ).toBeOnTheScreen();
  });

  it('withdraws saying the swap lesson leaves the swap', async () => {
    const substitutions = await show(swap({ status: 'CONFIRMED', version: 6 }), bia);

    expect(screen.getByText(texts.withdraw)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('withdraw-open'));
    expect(screen.getByText(texts.withdrawSwapTitle)).toBeOnTheScreen();
    expect(
      screen.getByText(
        texts.withdrawSwapInfo('Ana Teste', 'qua, 14/10', '08:20–09:10', 'sex 16/10'),
      ),
    ).toBeOnTheScreen();
    expect(screen.getByText(texts.keepSwap)).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByTestId('withdraw-reason'), 'Conselho de classe.');
    await fireEvent.press(screen.getByText(texts.withdrawSwap));

    expect(substitutions.withdraw).toHaveBeenCalledWith('sub-1', 6, 'Conselho de classe.');
  });
});

describe('Última recusa ou desistência (P35)', () => {
  const pending = makeSubstitution({ version: 7 });
  const declined = (overrides: Partial<Release> = {}): Release => ({
    kind: 'DECLINED',
    teacherId: 'u-bia',
    teacherName: 'Bia Teste',
    reason: 'Banca no mesmo horário.',
    releasedAt: new Date('2026-10-13T13:05:00Z'),
    actedByName: null,
    ...overrides,
  });

  it('shows the requester who declined and why, with the way to another', async () => {
    const substitutions = await show(pending, { id: 'u-ana', role: 'TEACHER' }, declined());

    expect(
      await screen.findByText(
        texts.released('Bia Teste', 'DECLINED', '13/10', 'Banca no mesmo horário.'),
      ),
    ).toBeOnTheScreen();
    expect(substitutions.lastRelease).toHaveBeenCalledWith('sub-1', 'u-ana');
    expect(screen.getByText(texts.declinedStrip('Bia Teste'))).toBeOnTheScreen();
    expect(screen.getByText(texts.setSubstitute)).toBeOnTheScreen();
    expect(screen.getByText(texts.releaseNote(true, 'DECLINED'))).toBeOnTheScreen();
  });

  it('shows whoever withdrew their own reason, without the link', async () => {
    await show(pending, bia, declined({ kind: 'WITHDRAWN' }));

    expect(
      await screen.findByText(texts.releasedSelf('WITHDRAWN', '13/10', 'Banca no mesmo horário.')),
    ).toBeOnTheScreen();
    expect(screen.getByText(texts.volunteerStrip)).toBeOnTheScreen();
    expect(screen.queryByText(texts.setSubstitute)).toBeNull();
  });

  it('reads every release for an ADMIN, naming who declined on behalf', async () => {
    const substitutions = await show(pending, admin, declined({ actedByName: 'Dora Teste' }));

    expect(
      await screen.findByText(
        texts.declinedByAdmin('Dora Teste', 'Bia Teste', '13/10', 'Banca no mesmo horário.'),
      ),
    ).toBeOnTheScreen();
    expect(substitutions.lastRelease).toHaveBeenCalledWith('sub-1', null);
  });

  it('keeps no reason on screen when the read fails (R2-ARQ-05)', async () => {
    const substitutions = await show(pending, { id: 'u-ana', role: 'TEACHER' }, null, (repo) =>
      repo.lastRelease.mockRejectedValue(new Error('permission-denied')),
    );

    await waitFor(() => expect(substitutions.lastRelease).toHaveBeenCalled());
    expect(screen.getByText(texts.pendingBanner)).toBeOnTheScreen();
    expect(screen.queryByText(texts.releaseSection)).toBeNull();
  });

  it('is not read once there is a substitute again', async () => {
    const substitutions = await show(withBia(), { id: 'u-ana', role: 'TEACHER' }, declined());

    expect(substitutions.lastRelease).not.toHaveBeenCalled();
    expect(screen.queryByText(texts.releaseSection)).toBeNull();
  });
});

describe('a swap after the decline of its teacher (M5 A2)', () => {
  it('asks the requester to choose another teacher and lesson', async () => {
    const declined = makeSubstitution({ type: 'CLASS_SWAP', classSwap: null, version: 7 });
    await show(
      declined,
      { id: 'u-ana', role: 'TEACHER' },
      {
        kind: 'DECLINED',
        teacherId: 'u-bia',
        teacherName: 'Bia Teste',
        reason: 'Visita técnica.',
        releasedAt: new Date('2026-10-13T10:00:00-03:00'),
        actedByName: null,
      },
    );

    expect(await screen.findByText(texts.swapDeclinedStrip('Bia Teste'))).toBeOnTheScreen();
    expect(screen.getByText(texts.chooseSwap)).toBeOnTheScreen();
  });
});

describe('"Posso substituir" (V-10)', () => {
  const pending = (overrides: Partial<Substitution> = {}) =>
    makeSubstitution({ status: 'PENDING_SUBSTITUTE', version: 7, ...overrides });
  const noa = { id: 'u-noa', role: 'TEACHER' } as const;

  async function confirm() {
    await fireEvent.press(screen.getByTestId('volunteer-open'));
    expect(screen.getByText(texts.volunteerInfo('Ana Teste'))).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('volunteer-confirm'));
  }

  it('lets another teacher take the lesson with the version seen', async () => {
    const substitutions = await show(pending(), noa);
    expect(screen.getByText(texts.volunteerStrip)).toBeOnTheScreen();

    await confirm();

    expect(substitutions.volunteer).toHaveBeenCalledWith('sub-1', 7);
    expect(await screen.findByText(texts.volunteered('Ana Teste'))).toBeOnTheScreen();
  });

  it('is not offered to the requester, an ADMIN or on a swap', async () => {
    await show(pending(), { id: 'u-ana', role: 'TEACHER' });
    expect(screen.queryByTestId('volunteer-open')).toBeNull();
    await show(pending(), admin);
    expect(screen.queryByTestId('volunteer-open')).toBeNull();
    await show(pending({ type: 'CLASS_SWAP' }), noa);
    expect(screen.queryByTestId('volunteer-open')).toBeNull();
  });

  it.each([
    [
      'someone else took it',
      new ApiError(412, 'VERSION_MISMATCH'),
      { status: 'CONFIRMED', version: 8, substituteId: 'u-bia', substituteName: 'Bia Teste' },
      texts.volunteerTaken,
    ],
    [
      'it was cancelled',
      new ApiError(409, 'INVALID_STATUS_TRANSITION'),
      { status: 'CANCELLED', version: 8 },
      texts.volunteerChanged,
    ],
    [
      'it was edited',
      new ApiError(412, 'VERSION_MISMATCH'),
      { version: 8 },
      texts.volunteerChanged,
    ],
  ] as const)('says %s, from the live document, and closes', async (_case, error, change, text) => {
    let listener: SubstitutionListener | undefined;
    const substitutions = await show(pending(), noa, null, (repository) => {
      repository.watch.mockImplementation((_id: string, next: SubstitutionListener) => {
        listener = next;
        next.onData(pending());
        return () => undefined;
      });
      repository.volunteer.mockImplementationOnce(async () => {
        listener!.onData(pending(change as Partial<Substitution>));
        throw error;
      });
    });

    await confirm();

    expect(await screen.findByText(text)).toBeOnTheScreen();
    expect(screen.queryByTestId('volunteer-confirm')).toBeNull();
    expect(substitutions.volunteer).toHaveBeenCalledTimes(1);
  });

  it('explains a conflict with its time and closes on Entendi', async () => {
    const substitutions = await show(pending(), noa);
    substitutions.volunteer.mockRejectedValueOnce(
      new ApiError(
        409,
        'SCHEDULE_CONFLICT',
        'conflict',
        [],
        [
          {
            code: 'SUBSTITUTE_SCHEDULE_CONFLICT',
            date: '2026-10-14',
            start_time: '08:20',
            end_time: '09:10',
          },
        ],
      ),
    );

    await confirm();

    expect(
      await screen.findByText(texts.volunteerConflict('qua, 14/10, 08:20–09:10')),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(texts.understood));
    expect(screen.queryByText(texts.volunteerConflictTitle)).toBeNull();
  });

  it('says who may not take it', async () => {
    const substitutions = await show(pending(), noa);
    substitutions.volunteer.mockRejectedValueOnce(new ApiError(422, 'SUBSTITUTE_NOT_ELIGIBLE'));

    await confirm();

    expect(await screen.findByText(texts.volunteerNotEligible)).toBeOnTheScreen();
  });
});
