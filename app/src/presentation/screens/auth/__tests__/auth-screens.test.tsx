import { fireEvent, render, screen } from '@testing-library/react-native';
import { StyleSheet } from 'react-native';

import type { Brand } from '@/brand/neutral';

import { AccessDeniedScreen } from '../AccessDeniedScreen';
import { AccessDisabledScreen } from '../AccessDisabledScreen';
import { AppStartScreen } from '../AppStartScreen';
import { LoginScreen } from '../LoginScreen';
import { NotificationPermissionScreen } from '../NotificationPermissionScreen';
import { UpdateRequiredScreen } from '../UpdateRequiredScreen';

const DOMAIN = 'school.example';

let mockBrand: Brand | null = null;
jest.mock('@brand', () => ({
  get brand() {
    return mockBrand;
  },
}));
const BRAND: Brand = {
  logo: { uri: 'logo.png' },
  logoLabel: 'Instituto Exemplo, Campus Exemplo',
};
afterEach(() => {
  mockBrand = null;
});

describe('AppStartScreen (AUTH-01)', () => {
  it("shows the app's symbol without the brand files", async () => {
    await render(<AppStartScreen status="checking" onRetry={jest.fn()} />);

    expect(screen.queryByRole('image')).toBeNull();
  });

  it("shows the institution's signature, read by its label (V-07)", async () => {
    mockBrand = BRAND;
    await render(<AppStartScreen status="checking" onRetry={jest.fn()} />);

    const signature = screen.getByRole('image', { name: BRAND.logoLabel });
    expect(signature.props.source).toEqual(BRAND.logo);
    expect(signature).toHaveStyle({ width: 240, height: 76, resizeMode: 'contain' });
    expect(signature.props.tintColor).toBeUndefined();
    expect(StyleSheet.flatten(signature.props.style)).not.toHaveProperty('tintColor');
    expect(screen.getByText('Verificando acesso…')).toBeOnTheScreen();
  });

  it('shows the check in progress', async () => {
    await render(<AppStartScreen status="checking" onRetry={jest.fn()} />);

    expect(screen.getByText('Verificando acesso…')).toBeOnTheScreen();
  });

  it('shows the error with the support code and retries', async () => {
    const onRetry = jest.fn();
    await render(<AppStartScreen status="checkFailed" supportCode="ERR-500" onRetry={onRetry} />);

    expect(screen.getByText('Não foi possível verificar seu acesso')).toBeOnTheScreen();
    expect(screen.getByText('ERR-500')).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: 'Tentar novamente' }));
    expect(onRetry).toHaveBeenCalled();
  });

  it('shows the full-screen offline state without a saved session', async () => {
    await render(<AppStartScreen status="offline" onRetry={jest.fn()} />);

    expect(screen.getByText('Sem conexão com a internet')).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeOnTheScreen();
  });
});

describe('LoginScreen (AUTH-02)', () => {
  const base = {
    signingIn: false,
    error: null,
    online: true,
    allowedEmailDomain: DOMAIN,
    campusName: 'Campus Exemplo',
    appVersion: '0.1.0',
    onSignIn: jest.fn(),
  };

  it('shows the app name, the institutional hint from configuration and the version', async () => {
    await render(<LoginScreen {...base} />);

    expect(screen.getByRole('header', { name: 'Substituições Docentes' })).toBeOnTheScreen();
    expect(screen.getByText('Campus Exemplo')).toBeOnTheScreen();
    expect(screen.getByText('Use sua conta institucional @school.example.')).toBeOnTheScreen();
    expect(screen.getByText('Versão 0.1.0')).toBeOnTheScreen();
    expect(screen.queryByRole('image')).toBeNull();
  });

  it("puts the institution's signature first, without the campus line it already says (V-07)", async () => {
    mockBrand = BRAND;
    await render(<LoginScreen {...base} />);

    const signature = screen.getByRole('image', { name: BRAND.logoLabel });
    expect(signature.props.source).toEqual(BRAND.logo);
    expect(signature).toHaveStyle({ width: 240, height: 76, resizeMode: 'contain' });
    expect(screen.queryByText('Campus Exemplo')).toBeNull();
    expect(screen.getByRole('header', { name: 'Substituições Docentes' })).toBeOnTheScreen();
  });

  it('signs in with Google', async () => {
    const onSignIn = jest.fn();
    await render(<LoginScreen {...base} onSignIn={onSignIn} />);

    await fireEvent.press(screen.getByRole('button', { name: 'Entrar com Google' }));

    expect(onSignIn).toHaveBeenCalled();
  });

  it('keeps the button busy while signing in', async () => {
    await render(<LoginScreen {...base} signingIn />);

    const button = screen.getByRole('button', { name: 'Entrar com Google' });
    expect(button).toBeBusy();
    expect(button).toBeDisabled();
  });

  it('shows the login error message', async () => {
    await render(<LoginScreen {...base} error="network" />);

    expect(
      screen.getByText('Sem conexão com o servidor. Confira a internet e tente novamente.'),
    ).toBeOnTheScreen();
  });

  it('shows the offline banner and disables the sign-in', async () => {
    await render(<LoginScreen {...base} online={false} />);

    expect(screen.getByText('Sem conexão. Conecte-se para entrar.')).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: 'Entrar com Google' })).toBeDisabled();
  });

  it('offers the emulator sign-in only when enabled', async () => {
    const onEmulatorSignIn = jest.fn();
    const { rerender } = await render(<LoginScreen {...base} />);
    expect(screen.queryByTestId('emulator-email')).toBeNull();

    await rerender(<LoginScreen {...base} onEmulatorSignIn={onEmulatorSignIn} />);
    await fireEvent.changeText(screen.getByTestId('emulator-email'), 'admin@school.example');
    await fireEvent.press(screen.getByRole('button', { name: 'Entrar no emulador' }));

    expect(onEmulatorSignIn).toHaveBeenCalledWith('admin@school.example');
  });
});

describe('AccessDeniedScreen (AUTH-03)', () => {
  const base = {
    email: 'person@example.test',
    allowedEmailDomain: DOMAIN,
    campusName: 'Campus Exemplo',
    online: true,
    busy: false,
    onUseAnotherAccount: jest.fn(),
    onRetry: jest.fn(),
  };

  it.each([
    ['student-domain', 'Acesso exclusivo para servidores'],
    ['other-domain', 'Use sua conta institucional'],
    ['not-authorized', 'Seu acesso ainda não foi liberado'],
    ['inactive', 'Seu acesso está desativado'],
    ['account-link-conflict', 'Seu acesso precisa ser redefinido'],
  ] as const)('shows the %s variant', async (reason, title) => {
    await render(<AccessDeniedScreen {...base} reason={reason} />);

    expect(screen.getByRole('header', { name: title })).toBeOnTheScreen();
    expect(screen.getByText('Você entrou como person@example.test')).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: 'Usar outra conta' })).toBeOnTheScreen();
  });

  it('puts "Tentar novamente" first and names the configured campus when not authorized', async () => {
    await render(<AccessDeniedScreen {...base} reason="not-authorized" />);

    const labels = screen.getAllByRole('button').map((button) => button.props.accessibilityLabel);
    expect(labels).toEqual(['Tentar novamente', 'Usar outra conta']);
    expect(
      screen.getByText(
        'Procure a Direção de Ensino do Campus Exemplo para solicitar seu cadastro.',
      ),
    ).toBeOnTheScreen();
  });

  it('uses the configured domain in the other-domain text', async () => {
    await render(<AccessDeniedScreen {...base} reason="other-domain" />);

    expect(screen.getByText('Entre com um e-mail @school.example.')).toBeOnTheScreen();
  });

  it('offers "Tentar novamente" only when the access is not released yet', async () => {
    const onRetry = jest.fn();
    const { rerender } = await render(
      <AccessDeniedScreen {...base} reason="not-authorized" onRetry={onRetry} />,
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Tentar novamente' }));
    expect(onRetry).toHaveBeenCalled();

    await rerender(<AccessDeniedScreen {...base} reason="account-link-conflict" />);
    expect(screen.queryByRole('button', { name: 'Tentar novamente' })).toBeNull();
  });

  it('uses another account', async () => {
    const onUseAnotherAccount = jest.fn();
    await render(
      <AccessDeniedScreen {...base} reason="inactive" onUseAnotherAccount={onUseAnotherAccount} />,
    );

    await fireEvent.press(screen.getByRole('button', { name: 'Usar outra conta' }));

    expect(onUseAnotherAccount).toHaveBeenCalled();
  });

  it('disables the actions offline', async () => {
    await render(<AccessDeniedScreen {...base} reason="not-authorized" online={false} />);

    expect(screen.getByRole('button', { name: 'Usar outra conta' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeDisabled();
  });
});

describe('AccessDisabledScreen (AUTH-04)', () => {
  it('only offers "Sair"', async () => {
    const onSignOut = jest.fn();
    await render(<AccessDisabledScreen busy={false} onSignOut={onSignOut} />);

    expect(screen.getByRole('header', { name: 'Seu acesso foi desativado' })).toBeOnTheScreen();
    expect(screen.getAllByRole('button')).toHaveLength(1);
    await fireEvent.press(screen.getByRole('button', { name: 'Sair' }));
    expect(onSignOut).toHaveBeenCalled();
  });
});

describe('NotificationPermissionScreen (AUTH-05)', () => {
  it('enables notifications or skips', async () => {
    const onEnable = jest.fn();
    const onLater = jest.fn();
    await render(
      <NotificationPermissionScreen busy={false} onEnable={onEnable} onLater={onLater} />,
    );

    await fireEvent.press(screen.getByRole('button', { name: 'Ativar notificações' }));
    await fireEvent.press(screen.getByRole('button', { name: 'Agora não' }));

    expect(onEnable).toHaveBeenCalled();
    expect(onLater).toHaveBeenCalled();
  });
});

describe('UpdateRequiredScreen (AUTH-06)', () => {
  it('opens the APK download link from configuration', async () => {
    const onDownload = jest.fn();
    await render(
      <UpdateRequiredScreen downloadUrl="https://example.test/app.apk" onDownload={onDownload} />,
    );

    await fireEvent.press(screen.getByRole('button', { name: 'Baixar atualização' }));

    expect(onDownload).toHaveBeenCalledWith('https://example.test/app.apk');
  });

  it('explains what to do when the build has no download link', async () => {
    await render(<UpdateRequiredScreen downloadUrl={null} onDownload={jest.fn()} />);

    expect(screen.queryByRole('button')).toBeNull();
    expect(screen.getByText('Peça o link da versão nova à Direção de Ensino.')).toBeOnTheScreen();
  });
});
