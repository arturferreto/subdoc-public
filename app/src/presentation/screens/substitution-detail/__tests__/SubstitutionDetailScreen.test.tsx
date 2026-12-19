import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react-native';

import type { UserRepository } from '@/data/repositories/user-repository';
import type { Substitution } from '@/domain/models/substitution';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import {
  emptyAcademicRepositories,
  fakeCatalogRepository,
  fakeSubstitutionRepository,
  makeClass,
  makeCourse,
  makeSubject,
  makeSubstitution,
  makeTeacher,
} from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { SubstitutionDetailScreen } from '../SubstitutionDetailScreen';

jest.mock('@/firebase', () => ({}));
let mockOnline = true;
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => mockOnline }));

const texts = t.detail;

async function show(
  substitution: Substitution | null,
  me: { id: string; role: 'TEACHER' | 'ADMIN'; name?: string },
  catalogs: Partial<ReturnType<typeof emptyAcademicRepositories>> = {},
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
  const substitutions = fakeSubstitutionRepository([], substitution);
  await render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <SessionProvider service={service}>
        <RepositoriesProvider
          repositories={{
            users: {} as UserRepository,
            ...emptyAcademicRepositories(),
            ...catalogs,
            substitutions,
          }}
        >
          <SubstitutionDetailScreen substitutionId="sub-1" />
        </RepositoriesProvider>
      </SessionProvider>
    </QueryClientProvider>,
  );
  return substitutions;
}

beforeEach(() => {
  mockOnline = true;
});

jest.setTimeout(60_000);

describe('SUB-02 detail', () => {
  it('shows the requester their own record awaiting a substitute', async () => {
    const substitutions = await show(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });

    expect(screen.getByText('Aguardando substituto')).toBeOnTheScreen();
    expect(screen.getByText(`Ana Teste → ${texts.noSubstitute}`)).toBeOnTheScreen();
    expect(screen.getByText(texts.pendingBanner)).toBeOnTheScreen();
    expect(screen.getByText('quarta-feira, 14/10/2026')).toBeOnTheScreen();
    expect(screen.getByText('2º Período · Manhã · 08:20–09:10')).toBeOnTheScreen();
    expect(screen.getByText(texts.you('Ana Teste'))).toBeOnTheScreen();
    expect(screen.getByText(texts.notDefined)).toBeOnTheScreen();
    expect(screen.getByText(texts.declaredByYou)).toBeOnTheScreen();
    expect(await screen.findByText('Formação fora do campus.')).toBeOnTheScreen();
    expect(substitutions.justification).toHaveBeenCalledWith('sub-1');
    expect(screen.getAllByText('13/10/2026 às 07:58')).toHaveLength(2);
  });

  it('hides the justification from a teacher without relation, without trying to read it (M-02)', async () => {
    const substitutions = await show(
      makeSubstitution({
        status: 'CONFIRMED',
        substituteId: 'u-bia',
        substituteName: 'Bia Teste',
        participantIds: ['u-ana', 'u-bia'],
      }),
      { id: 'u-noa', role: 'TEACHER' },
    );

    expect(screen.getByText('Ana Teste → Bia Teste')).toBeOnTheScreen();
    expect(screen.getByText(texts.restricted)).toBeOnTheScreen();
    expect(screen.getByText(texts.declaredBy('Ana Teste'))).toBeOnTheScreen();
    expect(substitutions.justification).not.toHaveBeenCalled();
    expect(screen.queryByText(texts.pendingBanner)).toBeNull();
  });

  it('lets an ADMIN read the justification and names who registered on behalf', async () => {
    const substitutions = await show(
      makeSubstitution({
        createdById: 'u-adm',
        createdByName: 'Dora Teste',
        activityDeclaredById: 'u-adm',
      }),
      { id: 'u-adm', role: 'ADMIN' },
    );

    expect(await screen.findByText('Formação fora do campus.')).toBeOnTheScreen();
    expect(substitutions.justification).toHaveBeenCalled();
    expect(screen.getByText(texts.registeredBy)).toBeOnTheScreen();
    expect(screen.getByText(texts.you('Dora Teste'))).toBeOnTheScreen();
    expect(screen.getByText(texts.declaredByYou)).toBeOnTheScreen();
  });

  it('tells the requester the declaration was made by the ADMIN who registered it', async () => {
    await show(
      makeSubstitution({
        createdById: 'u-adm',
        createdByName: 'Dora Teste',
        activityDeclaredById: 'u-adm',
      }),
      { id: 'u-ana', role: 'TEACHER' },
    );

    expect(screen.getByText(texts.declaredOnBehalf('Dora Teste'))).toBeOnTheScreen();
  });

  it('shows the section skeleton until the document arrives', async () => {
    const substitutions = fakeSubstitutionRepository();
    substitutions.watch.mockImplementationOnce(() => () => undefined);
    const state = { status: 'signedIn', me: makeMe(), offline: false, notificationPrompt: false };
    const service = {
      getState: () => state,
      subscribe: () => () => undefined,
      handleApiError: () => false,
    } as unknown as SessionService;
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
            <SubstitutionDetailScreen substitutionId="sub-1" />
          </RepositoriesProvider>
        </SessionProvider>
      </QueryClientProvider>,
    );

    expect(screen.getByLabelText(t.states.loading)).toBeOnTheScreen();
  });

  it('shows why and by whom a substitution was cancelled', async () => {
    await show(
      makeSubstitution({
        status: 'CANCELLED',
        cancellationReason: 'A reunião foi adiada.',
        cancelledByName: 'Ana Teste',
        cancelledAt: new Date('2026-10-13T12:12:00Z'),
      }),
      { id: 'u-ana', role: 'TEACHER' },
    );

    expect(screen.getByText('Cancelada')).toBeOnTheScreen();
    expect(screen.getByText('A reunião foi adiada.')).toBeOnTheScreen();
    expect(screen.getByText('13/10/2026 às 09:12')).toBeOnTheScreen();
    expect(screen.queryByText(texts.pendingBanner)).toBeNull();
  });

  it('says a completed one was closed automatically', async () => {
    await show(makeSubstitution({ status: 'COMPLETED' }), { id: 'u-ana', role: 'TEACHER' });

    expect(screen.getByText('Concluída')).toBeOnTheScreen();
    expect(screen.getByText(texts.completedAuto('13/10/2026 às 07:58'))).toBeOnTheScreen();
  });

  it('says when the substitution does not exist', async () => {
    await show(null, { id: 'u-ana', role: 'TEACHER' });

    expect(screen.getByText(texts.notFoundTitle)).toBeOnTheScreen();
  });

  it('keeps the cached data with the offline banner', async () => {
    mockOnline = false;
    await show(makeSubstitution(), { id: 'u-ana', role: 'TEACHER' });

    expect(screen.getByText(t.offline.banner)).toBeOnTheScreen();
    expect(screen.getByText(`Ana Teste → ${texts.noSubstitute}`)).toBeOnTheScreen();
  });

  it('shows the error state with a retry when the listener fails', async () => {
    const substitutions = fakeSubstitutionRepository();
    substitutions.watch.mockImplementationOnce((_id, listener) => {
      listener.onError('firestore/unavailable');
      return () => undefined;
    });
    const state: SessionState = {
      status: 'signedIn',
      me: makeMe({ id: 'u-ana' }),
      offline: false,
      notificationPrompt: false,
    };
    const service = {
      getState: () => state,
      subscribe: () => () => undefined,
      handleApiError: () => false,
    } as unknown as SessionService;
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
            <SubstitutionDetailScreen substitutionId="sub-1" />
          </RepositoriesProvider>
        </SessionProvider>
      </QueryClientProvider>,
    );

    expect(screen.getByText('ERR-SUBSTITUTION-firestore/unavailable')).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.states.retry));
    expect(substitutions.watch).toHaveBeenCalledTimes(2);
  });
});

describe('"(cadastro inativo)" in the detail (§8)', () => {
  it('marks the deactivated course, class, subject and substitute', async () => {
    await show(
      makeSubstitution({
        status: 'COMPLETED',
        substituteId: 'u-bia',
        substituteName: 'Bia Teste',
        participantIds: ['u-ana', 'u-bia'],
      }),
      { id: 'u-ana', role: 'TEACHER' },
      {
        courses: fakeCatalogRepository([makeCourse({ id: 'c-alfa', isActive: false })]).repository,
        classes: fakeCatalogRepository([makeClass({ id: 'k-2a', isActive: false })]).repository,
        subjects: fakeCatalogRepository([makeSubject({ id: 's-mat', isActive: false })]).repository,
        teacherDirectory: fakeCatalogRepository([
          { ...makeTeacher({ id: 'u-bia', name: 'Bia Teste', isActive: false }), version: 1 },
        ]).repository,
      },
    );

    expect(await screen.findByText('Ana Teste → Bia Teste (cadastro inativo)')).toBeOnTheScreen();
    expect(screen.getByText('Curso Técnico Alfa (cadastro inativo)')).toBeOnTheScreen();
    expect(screen.getByText('2º Ano Alfa (cadastro inativo)')).toBeOnTheScreen();
    expect(screen.getByText('Matemática II (cadastro inativo)')).toBeOnTheScreen();
    expect(screen.getAllByText('Bia Teste (cadastro inativo)').length).toBeGreaterThan(0);
  });
});

describe('Troca de aulas no detalhe (M5)', () => {
  const slot = (id: string, name: string, startTime: string, endTime: string, order: number) => ({
    id,
    name,
    shift: 'MORNING' as const,
    startTime,
    endTime,
    order,
  });
  const swap = makeSubstitution({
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
      timeSlots: [slot('s4', '4º Período', '10:20', '11:10', 4)],
    },
  });

  it('shows the swap lesson and who gives what to the requester', async () => {
    await show(swap, { id: 'u-ana', role: 'TEACHER' });

    expect(screen.getByText(texts.swapSection)).toBeOnTheScreen();
    expect(screen.getAllByText(texts.swapTeacher)).toHaveLength(2);
    expect(screen.queryByText(texts.substitute)).toBeNull();
    expect(screen.getByText('Física I')).toBeOnTheScreen();
    expect(screen.getByText('sexta-feira, 16/10/2026')).toBeOnTheScreen();
    expect(screen.getByText('4º Período · Manhã · 10:20–11:10')).toBeOnTheScreen();
    expect(screen.getByText('Na sua aula · qua 14/10, 08:20–09:10 · 1 período')).toBeOnTheScreen();
    expect(screen.getByText('Bia Teste dá Física I para o 2º Ano Alfa')).toBeOnTheScreen();
    expect(
      screen.getByText('Na aula de Bia · sex 16/10, 10:20–11:10 · 1 período'),
    ).toBeOnTheScreen();
    expect(screen.getByText('Você dá Matemática II para o 2º Ano Alfa')).toBeOnTheScreen();
    expect(screen.queryByText(texts.declarationSection)).toBeNull();
    expect(screen.getByTestId('edit-justification')).toBeOnTheScreen();
  });

  it('tells someone else who gives what, and a shorter swap side', async () => {
    await show(
      makeSubstitution({
        ...swap,
        timeSlots: [
          slot('s2', '2º Período', '08:20', '09:10', 2),
          slot('s3', '3º Período', '09:10', '10:00', 3),
        ],
      }),
      { id: 'u-adm', role: 'ADMIN' },
    );

    expect(
      screen.getByText('Na aula de Ana · qua 14/10, 08:20–10:00 · 2 períodos'),
    ).toBeOnTheScreen();
    expect(screen.getByText('Bia Teste dá Física I para o 2º Ano Alfa')).toBeOnTheScreen();
    expect(screen.getByText('Ana Teste dá Matemática II para o 2º Ano Alfa')).toBeOnTheScreen();
    expect(
      screen.getByLabelText(
        'Na aula de Bia, sex 16/10, 10:20–11:10, a troca cobre 1 dos 2 períodos',
      ),
    ).toHaveTextContent('Na aula de Bia · sex 16/10, 10:20–11:10 · 1 de 2 períodos');
  });
});
