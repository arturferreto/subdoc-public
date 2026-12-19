import { fireEvent, render, screen, waitFor } from '@testing-library/react-native';

import type { UserRepository } from '@/data/repositories/user-repository';
import { ApiError, NetworkError } from '@/domain/errors';
import type { ManagedUser } from '@/domain/models/user';

import { useUserFormModel, type UserFormModelArgs } from '../useUserFormModel';
import { UserFormScreen } from '../UserFormScreen';
import { UsersListScreen, type UsersListScreenProps } from '../UsersListScreen';

const DOMAIN = 'school.example';

function managed(overrides: Partial<ManagedUser> = {}): ManagedUser {
  return {
    id: 'u-maria',
    name: 'Maria Souza',
    email: 'maria@school.example',
    role: 'TEACHER',
    isActive: true,
    photoUrl: null,
    lastLoginAt: new Date('2026-10-13T10:42:00Z'),
    linked: true,
    version: 3,
    ...overrides,
  };
}

const admin = managed({
  id: 'u-admin',
  name: 'Ana Admin',
  email: 'ana@school.example',
  role: 'ADMIN',
});

function fakeRepository(): jest.Mocked<UserRepository> {
  const repository = {
    watchAll: jest.fn(() => () => undefined),
    create: jest.fn(async () => undefined),
    update: jest.fn(async () => undefined),
    deactivationImpact: jest.fn(async () => ({
      requesterOpenCount: 0,
      requesterPastKeptCount: 0,
      substituteOpenCount: 0,
      substitutePastKeptCount: 0,
      dependentsFlaggedCount: 0,
    })),
    resetAccess: jest.fn(async () => undefined),
  };
  return repository as unknown as jest.Mocked<UserRepository>;
}

type HarnessProps = Partial<UserFormModelArgs> & { offline?: boolean };

function Harness({ offline = false, ...overrides }: HarnessProps) {
  const args: UserFormModelArgs = {
    mode: 'edit',
    user: null,
    users: [],
    selfId: 'u-admin',
    allowedEmailDomain: DOMAIN,
    repository: fakeRepository(),
    onDone: jest.fn(),
    onToast: jest.fn(),
    onOpenUser: jest.fn(),
    ...overrides,
  };
  const model = useUserFormModel(args);
  return <UserFormScreen mode={args.mode} model={model} offline={offline} />;
}

describe('UsersListScreen (ADM-02)', () => {
  const base: UsersListScreenProps = {
    state: { status: 'ready', users: [], fromCache: false },
    query: '',
    onQueryChange: jest.fn(),
    showInactive: false,
    onShowInactiveChange: jest.fn(),
    offline: false,
    onOpenUser: jest.fn(),
    onAdd: jest.fn(),
    onRetry: jest.fn(),
  };

  it('shows the loading state', async () => {
    await render(<UsersListScreen {...base} state={{ status: 'loading' }} />);
    expect(screen.getByText('Carregando…')).toBeOnTheScreen();
  });

  it('lists active users with e-mail, role and "Ainda não acessou", and opens one', async () => {
    const onOpenUser = jest.fn();
    const users = [
      managed(),
      managed({
        id: 'u-new',
        name: 'Bruno Novo',
        email: 'bruno@school.example',
        lastLoginAt: null,
      }),
      managed({
        id: 'u-old',
        name: 'Carla Antiga',
        email: 'carla@school.example',
        isActive: false,
      }),
    ];
    await render(
      <UsersListScreen
        {...base}
        state={{ status: 'ready', users, fromCache: false }}
        onOpenUser={onOpenUser}
      />,
    );

    expect(screen.getByText('maria@school.example · Professor(a)')).toBeOnTheScreen();
    expect(
      screen.getByText('bruno@school.example · Professor(a) · Ainda não acessou'),
    ).toBeOnTheScreen();
    expect(screen.queryByText('Carla Antiga')).toBeNull();
    await fireEvent.press(screen.getByTestId('user-u-maria'));
    expect(onOpenUser).toHaveBeenCalledWith('u-maria');
  });

  it('shows inactive users with the tag when asked', async () => {
    const users = [managed({ isActive: false })];
    await render(
      <UsersListScreen
        {...base}
        state={{ status: 'ready', users, fromCache: false }}
        showInactive
      />,
    );
    expect(screen.getByText('Inativo')).toBeOnTheScreen();
  });

  it('distinguishes an empty register from a search without results', async () => {
    const onQueryChange = jest.fn();
    const { rerender } = await render(<UsersListScreen {...base} />);
    expect(screen.getByText('Nenhum usuário cadastrado')).toBeOnTheScreen();

    await rerender(
      <UsersListScreen
        {...base}
        state={{ status: 'ready', users: [managed()], fromCache: false }}
        query="zzz"
        onQueryChange={onQueryChange}
      />,
    );
    expect(screen.getByText('Nenhum resultado para a pesquisa')).toBeOnTheScreen();
    await fireEvent.press(screen.getAllByRole('button', { name: 'Limpar pesquisa' }).at(-1)!);
    expect(onQueryChange).toHaveBeenCalledWith('');
  });

  it('shows the error state with retry', async () => {
    const onRetry = jest.fn();
    await render(
      <UsersListScreen
        {...base}
        state={{ status: 'error', code: 'firestore/permission-denied' }}
        onRetry={onRetry}
      />,
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Tentar novamente' }));
    expect(onRetry).toHaveBeenCalled();
  });
});

describe('UserFormScreen (ADM-03) — create', () => {
  it('validates the institutional domain and the student subdomain in the field', async () => {
    const repository = fakeRepository();
    await render(<Harness mode="create" repository={repository} />);

    await fireEvent.changeText(screen.getByTestId('user-name'), 'Aluno Teste');
    await fireEvent.changeText(screen.getByTestId('user-email'), 'aluno@students.school.example');
    await fireEvent.press(screen.getByTestId('user-save'));
    expect(screen.getByText('E-mails de estudante não podem ser autorizados')).toBeOnTheScreen();

    await fireEvent.changeText(screen.getByTestId('user-email'), 'aluno@gmail.com');
    await fireEvent.press(screen.getByTestId('user-save'));
    expect(screen.getByText('Use um e-mail @school.example.')).toBeOnTheScreen();
    expect(repository.create).not.toHaveBeenCalled();
  });

  it('creates the user and leaves with the "pode entrar" toast', async () => {
    const repository = fakeRepository();
    const onDone = jest.fn();
    await render(<Harness mode="create" repository={repository} onDone={onDone} />);

    await fireEvent.changeText(screen.getByTestId('user-name'), 'Gabriela Tonin');
    await fireEvent.changeText(screen.getByTestId('user-email'), 'gabriela@school.example');
    await fireEvent.press(screen.getByRole('radio', { name: 'Administrador(a)' }));
    await fireEvent.press(screen.getByTestId('user-save'));

    await waitFor(() =>
      expect(repository.create).toHaveBeenCalledWith({
        name: 'Gabriela Tonin',
        email: 'gabriela@school.example',
        role: 'ADMIN',
        isActive: true,
      }),
    );
    expect(onDone).toHaveBeenCalledWith(
      'Gabriela Tonin pode entrar com a conta Google institucional.',
    );
  });

  it('offers "Abrir cadastro" when the e-mail is already authorized, inactive users included', async () => {
    const repository = fakeRepository();
    repository.create.mockRejectedValueOnce(new ApiError(409, 'EMAIL_ALREADY_AUTHORIZED'));
    const onOpenUser = jest.fn();
    const existing = managed({ isActive: false });
    await render(
      <Harness mode="create" repository={repository} users={[existing]} onOpenUser={onOpenUser} />,
    );

    await fireEvent.changeText(screen.getByTestId('user-name'), 'Maria');
    await fireEvent.changeText(screen.getByTestId('user-email'), ' MARIA@school.example ');
    await fireEvent.press(screen.getByTestId('user-save'));

    expect(await screen.findByText('Este e-mail já está cadastrado')).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: 'Abrir cadastro' }));
    expect(onOpenUser).toHaveBeenCalledWith('u-maria');
  });

  it('shows the API field errors on their fields', async () => {
    const repository = fakeRepository();
    repository.create.mockRejectedValueOnce(
      new ApiError(400, 'VALIDATION_ERROR', null, [{ field: 'name', code: 'MAX_LENGTH' }]),
    );
    await render(<Harness mode="create" repository={repository} />);

    await fireEvent.changeText(screen.getByTestId('user-name'), 'Nome');
    await fireEvent.changeText(screen.getByTestId('user-email'), 'nome@school.example');
    await fireEvent.press(screen.getByTestId('user-save'));

    expect(await screen.findByText('Use até 120 caracteres.')).toBeOnTheScreen();
  });
});

describe('UserFormScreen (ADM-03) — edit', () => {
  it('locks the e-mail and leaves without a request when nothing changed', async () => {
    const repository = fakeRepository();
    const onDone = jest.fn();
    await render(
      <Harness
        user={managed()}
        users={[managed(), admin]}
        repository={repository}
        onDone={onDone}
      />,
    );

    expect(
      screen.getByText(
        'O e-mail não pode ser alterado. Para corrigir, desative este cadastro e crie outro.',
      ),
    ).toBeOnTheScreen();
    expect(screen.getByTestId('user-email').props.editable).toBe(false);
    await fireEvent.press(screen.getByTestId('user-save'));

    expect(onDone).toHaveBeenCalledWith(null);
    expect(repository.update).not.toHaveBeenCalled();
  });

  it('asks before making someone an administrator and sends If-Match with the version', async () => {
    const repository = fakeRepository();
    const onDone = jest.fn();
    await render(
      <Harness
        user={managed()}
        users={[managed(), admin]}
        repository={repository}
        onDone={onDone}
      />,
    );

    await fireEvent.press(screen.getByRole('radio', { name: 'Administrador(a)' }));
    await fireEvent.press(screen.getByTestId('user-save'));
    expect(screen.getByText('Tornar Maria Souza administrador(a)?')).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: 'Tornar Administrador(a)' }));

    await waitFor(() =>
      expect(repository.update).toHaveBeenCalledWith('u-maria', 3, { role: 'ADMIN' }),
    );
    expect(onDone).toHaveBeenCalledWith('Salvo');
  });

  it('blocks Professor(a) and Ativo for the last active ADMIN', async () => {
    await render(<Harness user={admin} users={[admin, managed()]} />);

    expect(screen.getByRole('radio', { name: 'Professor(a)' })).toBeDisabled();
    expect(screen.getByTestId('user-active')).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Desativar usuário' })).toBeNull();
  });

  it('shows the deactivation impact before confirming', async () => {
    const repository = fakeRepository();
    repository.deactivationImpact.mockResolvedValueOnce({
      requesterOpenCount: 3,
      requesterPastKeptCount: 1,
      substituteOpenCount: 2,
      substitutePastKeptCount: 0,
      dependentsFlaggedCount: 1,
    });
    const onDone = jest.fn();
    await render(
      <Harness
        user={managed()}
        users={[managed(), admin]}
        repository={repository}
        onDone={onDone}
      />,
    );

    await fireEvent.press(screen.getByRole('button', { name: 'Desativar usuário' }));

    expect(await screen.findByText('Desativar Maria Souza?')).toBeOnTheScreen();
    expect(
      await screen.findByText(
        '• 3 substituições futuras em que Maria Souza é solicitante serão canceladas.',
      ),
    ).toBeOnTheScreen();
    expect(screen.getByText('• 1 já começou e será mantida.')).toBeOnTheScreen();
    expect(
      screen.getByText(
        '• Em 2, Maria Souza sai da substituição, e elas voltam para Aguardando substituto.',
      ),
    ).toBeOnTheScreen();
    expect(
      screen.getByText(
        '• 1 substituição de outro professor dependia de uma troca com Maria Souza e será marcada para revisão.',
      ),
    ).toBeOnTheScreen();
    expect(
      screen.getByText('Os envolvidos e a Direção de Ensino receberão um aviso.'),
    ).toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('button', { name: 'Desativar' }));
    await waitFor(() =>
      expect(repository.update).toHaveBeenCalledWith('u-maria', 3, { isActive: false }),
    );
    expect(onDone).toHaveBeenCalledWith(
      'Acesso de Maria Souza desativado. 6 substituições atualizadas. Aviso enviado aos envolvidos.',
    );
  });

  it('keeps only the first sentence when nothing is affected, and cancelling keeps the user active', async () => {
    const repository = fakeRepository();
    await render(<Harness user={managed()} users={[managed(), admin]} repository={repository} />);

    await fireEvent.press(screen.getByRole('button', { name: 'Desativar usuário' }));
    expect(
      await screen.findByText('Maria Souza perderá o acesso imediatamente.'),
    ).toBeOnTheScreen();
    await waitFor(() => expect(repository.deactivationImpact).toHaveBeenCalled());
    expect(
      screen.queryByText('Os envolvidos e a Direção de Ensino receberão um aviso.'),
    ).toBeNull();

    await fireEvent.press(screen.getByRole('button', { name: 'Voltar' }));
    expect(screen.getByTestId('user-active').props.value).toBe(true);
    expect(repository.update).not.toHaveBeenCalled();
  });

  it('shows LAST_ADMIN from the API at the top of the form', async () => {
    const repository = fakeRepository();
    repository.update.mockRejectedValueOnce(new ApiError(409, 'LAST_ADMIN'));
    await render(<Harness user={managed()} users={[managed(), admin]} repository={repository} />);

    await fireEvent.changeText(screen.getByTestId('user-name'), 'Maria S. Souza');
    await fireEvent.press(screen.getByTestId('user-save'));

    expect(
      await screen.findByText('É preciso ter pelo menos um administrador ativo.'),
    ).toBeOnTheScreen();
  });

  it('on 412 shows the banner and keeps the typed name when the new version arrives', async () => {
    const repository = fakeRepository();
    repository.update.mockRejectedValueOnce(new ApiError(412, 'VERSION_MISMATCH'));
    const users = [managed(), admin];
    const { rerender } = await render(
      <Harness user={managed()} users={users} repository={repository} />,
    );

    await fireEvent.changeText(screen.getByTestId('user-name'), 'Maria Editada');
    await fireEvent.press(screen.getByTestId('user-save'));
    expect(
      await screen.findByText(
        'Este registro foi alterado por outra pessoa. Recarregamos os dados.',
      ),
    ).toBeOnTheScreen();

    const changedElsewhere = managed({ role: 'ADMIN', version: 4 });
    await rerender(
      <Harness user={changedElsewhere} users={[changedElsewhere, admin]} repository={repository} />,
    );

    expect(screen.getByTestId('user-name').props.value).toBe('Maria Editada');
    expect(screen.getByRole('radio', { name: 'Administrador(a)' })).toBeChecked();
  });

  it('resets the access of a linked user, but never of the ADMIN themself', async () => {
    const repository = fakeRepository();
    const onToast = jest.fn();
    const { rerender } = await render(
      <Harness
        user={managed()}
        users={[managed(), admin]}
        repository={repository}
        onToast={onToast}
      />,
    );

    await fireEvent.press(screen.getByRole('button', { name: 'Redefinir acesso' }));
    expect(screen.getByText('Redefinir o acesso de Maria Souza?')).toBeOnTheScreen();
    await fireEvent.press(screen.getAllByRole('button', { name: 'Redefinir acesso' }).at(-1)!);
    await waitFor(() => expect(repository.resetAccess).toHaveBeenCalledWith('u-maria', 3));
    expect(onToast).toHaveBeenCalledWith('Acesso redefinido');

    await rerender(<Harness key="self" user={admin} users={[admin, managed({ role: 'ADMIN' })]} />);
    expect(screen.queryByRole('button', { name: 'Redefinir acesso' })).toBeNull();
  });

  it('reports a failed reset with an error toast', async () => {
    const repository = fakeRepository();
    repository.resetAccess.mockRejectedValueOnce(new NetworkError());
    const onToast = jest.fn();
    await render(
      <Harness
        user={managed()}
        users={[managed(), admin]}
        repository={repository}
        onToast={onToast}
      />,
    );

    await fireEvent.press(screen.getByRole('button', { name: 'Redefinir acesso' }));
    await fireEvent.press(screen.getAllByRole('button', { name: 'Redefinir acesso' }).at(-1)!);

    await waitFor(() =>
      expect(onToast).toHaveBeenCalledWith('Não foi possível redefinir o acesso', 'error'),
    );
  });

  it('shows "Aguardando o próximo login" and no reset for an unlinked user', async () => {
    await render(
      <Harness user={managed({ linked: false, lastLoginAt: null })} users={[managed(), admin]} />,
    );

    expect(screen.getByText('Ainda não acessou · Aguardando o próximo login')).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: 'Redefinir acesso' })).toBeNull();
  });

  it('disables saving offline', async () => {
    await render(<Harness user={managed()} users={[managed(), admin]} offline />);

    expect(screen.getByTestId('user-save')).toBeDisabled();
  });
});
