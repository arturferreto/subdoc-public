import { fireEvent, render, screen, waitFor } from '@testing-library/react-native';

import type { Brand } from '@/brand/neutral';
import { initialsOf } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';
import { makeMe } from '@/test-utils/fixtures';

import { ProfileScreen } from '../ProfileScreen';

let mockBrand: Brand | null = null;
jest.mock('@brand', () => ({
  get brand() {
    return mockBrand;
  },
}));

describe('ProfileScreen (PER-01)', () => {
  const me = makeMe({ name: 'Ana Maria Teste', email: 'ana@school.example', role: 'ADMIN' });
  const push = {
    notificationsAllowed: true,
    onOpenNotificationSettings: jest.fn(),
    onOpenTerms: jest.fn(),
  };

  afterEach(() => {
    mockBrand = null;
  });

  it('shows when the terms were accepted and opens them (V-09)', async () => {
    await render(
      <ProfileScreen me={me} appVersion="0.1.0" offline={false} onSignOut={jest.fn()} {...push} />,
    );

    expect(screen.getByText('Aceitos em 06/11/2026 · versão 1.0')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('open-terms'));
    expect(push.onOpenTerms).toHaveBeenCalledTimes(1);
  });

  it("ends with the institution's signature on white, read by its label (V-07)", async () => {
    mockBrand = {
      logo: { uri: 'logo.png' },
      logoLabel: 'Instituto Exemplo, Campus Exemplo',
    };
    await render(
      <ProfileScreen me={me} appVersion="0.1.0" offline={false} onSignOut={jest.fn()} {...push} />,
    );

    const signature = screen.getByRole('image', { name: 'Instituto Exemplo, Campus Exemplo' });
    expect(signature.props.source).toEqual({ uri: 'logo.png' });
    expect(signature).toHaveStyle({ width: 176, height: 56, resizeMode: 'contain' });
    expect(screen.getByTestId('profile-brand')).toHaveStyle({
      backgroundColor: theme.color.bg.surface,
    });
  });

  it('has no signature without the brand files', async () => {
    await render(
      <ProfileScreen me={me} appVersion="0.1.0" offline={false} onSignOut={jest.fn()} {...push} />,
    );

    expect(screen.queryByRole('image')).toBeNull();
  });

  it('shows the initials, name, e-mail, role and version', async () => {
    await render(
      <ProfileScreen me={me} appVersion="0.1.0" offline={false} onSignOut={jest.fn()} {...push} />,
    );

    expect(screen.getByText('AT')).toBeOnTheScreen();
    expect(screen.getByText('Ana Maria Teste')).toBeOnTheScreen();
    expect(screen.getByText('ana@school.example')).toBeOnTheScreen();
    expect(screen.getByText('Administrador(a)')).toBeOnTheScreen();
    expect(screen.getByText('Versão 0.1.0')).toBeOnTheScreen();
  });

  it('asks for confirmation before signing out', async () => {
    const onSignOut = jest.fn().mockResolvedValue(undefined);
    await render(
      <ProfileScreen me={me} appVersion="0.1.0" offline={false} onSignOut={onSignOut} {...push} />,
    );

    await fireEvent.press(screen.getByRole('button', { name: 'Sair' }));
    expect(screen.getByText('Sair da conta?')).toBeOnTheScreen();
    expect(onSignOut).not.toHaveBeenCalled();

    const buttons = screen.getAllByRole('button', { name: 'Sair' });
    await fireEvent.press(buttons[buttons.length - 1]!);

    await waitFor(() => expect(onSignOut).toHaveBeenCalledTimes(1));
  });

  it('keeps the session when the confirmation is dismissed', async () => {
    const onSignOut = jest.fn();
    await render(
      <ProfileScreen me={me} appVersion="0.1.0" offline={false} onSignOut={onSignOut} {...push} />,
    );

    await fireEvent.press(screen.getByRole('button', { name: 'Sair' }));
    await fireEvent.press(screen.getByRole('button', { name: 'Voltar' }));

    expect(screen.queryByText('Sair da conta?')).toBeNull();
    expect(onSignOut).not.toHaveBeenCalled();
  });

  it('shows the offline banner when the session opened from the cache', async () => {
    await render(
      <ProfileScreen me={me} appVersion="0.1.0" offline onSignOut={jest.fn()} {...push} />,
    );

    expect(screen.getByText('Sem conexão. Os dados podem estar desatualizados.')).toBeOnTheScreen();
  });
});

describe('ProfileScreen notifications (UX PER-01, M7)', () => {
  const me = makeMe({ name: 'Ana Teste', role: 'TEACHER' });

  it('opens the system settings from "Notificações"', async () => {
    const onOpenNotificationSettings = jest.fn();
    await render(
      <ProfileScreen
        me={me}
        appVersion="0.1.0"
        offline={false}
        onSignOut={jest.fn()}
        notificationsAllowed
        onOpenNotificationSettings={onOpenNotificationSettings}
        onOpenTerms={jest.fn()}
      />,
    );
    expect(screen.getByText(t.push.itemOn)).toBeOnTheScreen();
    expect(screen.queryByText(t.push.offText)).toBeNull();
    await fireEvent.press(screen.getByTestId('open-notification-settings'));
    expect(onOpenNotificationSettings).toHaveBeenCalled();
  });

  it('says when the system turned them off, with a way to the settings', async () => {
    const onOpenNotificationSettings = jest.fn();
    await render(
      <ProfileScreen
        me={me}
        appVersion="0.1.0"
        offline={false}
        onSignOut={jest.fn()}
        notificationsAllowed={false}
        onOpenNotificationSettings={onOpenNotificationSettings}
        onOpenTerms={jest.fn()}
      />,
    );
    expect(screen.getByText(t.push.offText)).toBeOnTheScreen();
    expect(screen.getByText(t.push.itemOff)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.push.openSettings));
    expect(onOpenNotificationSettings).toHaveBeenCalled();
  });
});

describe('initialsOf', () => {
  it('takes the first letters of the first and last names', () => {
    expect(initialsOf('Ana Maria Teste')).toBe('AT');
    expect(initialsOf('  bruno  ')).toBe('B');
    expect(initialsOf('')).toBe('');
  });
});
