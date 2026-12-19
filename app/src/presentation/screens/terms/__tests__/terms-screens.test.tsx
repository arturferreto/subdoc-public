import { act, fireEvent, render, screen, waitFor } from '@testing-library/react-native';
import { BackHandler } from 'react-native';

import { ApiError, NetworkError } from '@/domain/errors';
import { t } from '@/presentation/i18n';
import type { TermsSection } from '@/presentation/i18n/terms-of-use';

import { TermsAcceptanceScreen } from '../TermsAcceptanceScreen';
import { TermsScreen } from '../TermsScreen';

const sections: TermsSection[] = [{ title: '1. Título', body: ['**Forte**\nDepois', ['um item']] }];

async function setup(overrides: Partial<Parameters<typeof TermsAcceptanceScreen>[0]> = {}) {
  const props = {
    newVersion: false,
    online: true,
    sections,
    onAccept: jest.fn(async () => undefined),
    onSignOut: jest.fn(async () => undefined),
    ...overrides,
  };
  await render(<TermsAcceptanceScreen {...props} />);
  return props;
}

describe('TermsAcceptanceScreen (TER-01)', () => {
  it('shows the text with the bundled version and no banner on the first access', async () => {
    await setup();

    expect(screen.getByText('Versão 1.0')).toBeOnTheScreen();
    expect(screen.getByText('1. Título')).toBeOnTheScreen();
    expect(screen.getByText('Forte')).toBeOnTheScreen();
    expect(screen.getByText('um item')).toBeOnTheScreen();
    expect(screen.queryByText(t.termsOfUse.newVersion)).toBeNull();
  });

  it('says the terms changed when an earlier version was accepted', async () => {
    await setup({ newVersion: true });

    expect(screen.getByText(t.termsOfUse.newVersion)).toBeOnTheScreen();
  });

  it('accepts without asking to scroll to the end', async () => {
    const { onAccept } = await setup();

    await fireEvent.press(screen.getByTestId('terms-accept'));

    await waitFor(() => expect(onAccept).toHaveBeenCalledTimes(1));
  });

  it('keeps "Agora não" off while the acceptance is being recorded', async () => {
    let finish = () => {};
    const onAccept = jest.fn(() => new Promise<void>((resolve) => (finish = resolve)));
    await setup({ onAccept });

    await fireEvent.press(screen.getByTestId('terms-accept'));

    expect(screen.getByTestId('terms-decline')).toBeDisabled();
    await act(async () => finish());
    expect(screen.getByTestId('terms-decline')).toBeEnabled();
  });

  it('offline, it reads but cannot accept', async () => {
    const { onAccept } = await setup({ online: false });

    expect(screen.getByText(t.termsOfUse.offline)).toBeOnTheScreen();
    expect(screen.getByText('1. Título')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('terms-accept'));
    expect(onAccept).not.toHaveBeenCalled();
  });

  it.each([
    ['the network', new NetworkError()],
    ['a validation answer', new ApiError(400, 'VALIDATION_ERROR')],
  ])('shows the error of %s and lets the person try again', async (_name, failure) => {
    const onAccept = jest.fn<Promise<void>, []>().mockRejectedValueOnce(failure);
    await setup({ onAccept });

    await fireEvent.press(screen.getByTestId('terms-accept'));

    expect(await screen.findByText(t.termsOfUse.acceptError)).toBeOnTheScreen();
    onAccept.mockResolvedValueOnce();
    await fireEvent.press(screen.getByTestId('terms-accept'));
    await waitFor(() => expect(screen.queryByText(t.termsOfUse.acceptError)).toBeNull());
    expect(onAccept).toHaveBeenCalledTimes(2);
  });

  it('asks to wait after too many attempts (429)', async () => {
    await setup({
      onAccept: jest.fn<Promise<void>, []>().mockRejectedValue(new ApiError(429, 'RATE_LIMITED')),
    });

    await fireEvent.press(screen.getByTestId('terms-accept'));

    expect(await screen.findByText(/Aguarde um pouco/)).toBeOnTheScreen();
  });

  it('"Agora não" confirms, and "Voltar" stays on the screen', async () => {
    const { onSignOut } = await setup();

    await fireEvent.press(screen.getByTestId('terms-decline'));
    expect(screen.getByText(t.termsOfUse.declineTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.termsOfUse.declineCancel));

    expect(screen.queryByText(t.termsOfUse.declineTitle)).toBeNull();
    expect(onSignOut).not.toHaveBeenCalled();
  });

  it('"Sair" signs out without accepting', async () => {
    const { onAccept, onSignOut } = await setup();

    await fireEvent.press(screen.getByTestId('terms-decline'));
    await fireEvent.press(screen.getByText(t.termsOfUse.declineConfirm));

    await waitFor(() => expect(onSignOut).toHaveBeenCalledTimes(1));
    expect(onAccept).not.toHaveBeenCalled();
  });

  it('the Android back button opens the same dialog instead of leaving', async () => {
    const listener = jest.spyOn(BackHandler, 'addEventListener');
    await setup();
    const onBack = listener.mock.lastCall![1];

    let handled: boolean | null | undefined;
    await act(async () => {
      handled = onBack({} as Parameters<typeof onBack>[0]);
    });

    expect(handled).toBe(true);
    expect(screen.getByText(t.termsOfUse.declineTitle)).toBeOnTheScreen();
    listener.mockRestore();
  });
});

describe('TermsScreen (TER-02)', () => {
  it('shows the accepted version and date, without actions', async () => {
    await render(
      <TermsScreen
        acceptance={{ version: '1.0', acceptedAt: '2026-11-06T17:32:00Z' }}
        sections={sections}
      />,
    );

    expect(screen.getByText('Versão 1.0 · aceita em 06/11/2026 às 14:32')).toBeOnTheScreen();
    expect(screen.getByText('1. Título')).toBeOnTheScreen();
    expect(screen.queryByTestId('terms-accept')).toBeNull();
    expect(screen.queryByTestId('terms-decline')).toBeNull();
  });
});
