import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, fireEvent, render, screen } from '@testing-library/react-native';
import type { ReactElement } from 'react';

import type { AppConfig } from '@/services/config';

import { DiagnosticsScreen } from '../DiagnosticsScreen';

const config: AppConfig = {
  apiUrl: 'https://api.test',
  allowedEmailDomain: 'campus.example.edu.br',
  appVariant: 'preview',
  appVersion: '0.1.0',
  diagnosticsEnabled: true,
  firebaseEnabled: false,
  firebaseEmulatorHost: null,
  googleWebClientId: null,
  campusName: null,
  institutionName: null,
  termsContact: null,
  apkDownloadUrl: null,
};

async function renderWithQuery(ui: ReactElement) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return await render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>);
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('DiagnosticsScreen', () => {
  const fetchSpy = jest.spyOn(globalThis, 'fetch');

  afterEach(() => fetchSpy.mockReset());
  afterAll(() => fetchSpy.mockRestore());

  it('shows the loading state and then the API and database status', async () => {
    let respond: (response: Response) => void = () => {};
    fetchSpy.mockReturnValue(
      new Promise<Response>((resolve) => {
        respond = resolve;
      }),
    );

    await renderWithQuery(<DiagnosticsScreen config={config} />);

    expect(screen.getByText('Verificando a API…')).toBeOnTheScreen();

    await act(async () => {
      respond(
        jsonResponse({
          status: 'UP',
          version: '0.1.0',
          time: '2026-10-13T15:00:00Z',
          firestore: 'UP',
        }),
      );
    });

    expect(await screen.findByLabelText('Status da API: Funcionando')).toBeOnTheScreen();
    expect(screen.queryByText('Verificando a API…')).not.toBeOnTheScreen();
    expect(screen.getByLabelText('Banco de dados: Funcionando')).toBeOnTheScreen();
    expect(screen.getByLabelText('Variante do app: preview')).toBeOnTheScreen();
    expect(fetchSpy).toHaveBeenCalledWith('https://api.test/v1/health', expect.anything());
  });

  it('shows DOWN when the API answers 503', async () => {
    fetchSpy.mockResolvedValue(
      jsonResponse(
        { status: 'DOWN', version: '0.1.0', time: '2026-10-13T15:00:00Z', firestore: 'DOWN' },
        503,
      ),
    );

    await renderWithQuery(<DiagnosticsScreen config={config} />);

    expect(await screen.findByLabelText('Status da API: Fora do ar')).toBeOnTheScreen();
    expect(screen.getByLabelText('Banco de dados: Fora do ar')).toBeOnTheScreen();
  });

  it('shows the error state with a support code and retries', async () => {
    fetchSpy.mockResolvedValueOnce(jsonResponse({}, 500));

    await renderWithQuery(<DiagnosticsScreen config={config} />);

    expect(await screen.findByText('Não foi possível falar com a API')).toBeOnTheScreen();
    expect(screen.getByText('ERR-500-HEALTH')).toBeOnTheScreen();

    fetchSpy.mockResolvedValueOnce(
      jsonResponse({
        status: 'UP',
        version: '0.1.0',
        time: '2026-10-13T15:00:00Z',
        firestore: 'UP',
      }),
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Tentar novamente' }));

    expect(await screen.findByLabelText('Status da API: Funcionando')).toBeOnTheScreen();
    expect(fetchSpy).toHaveBeenCalledTimes(2);
  });

  it('explains how to configure the API URL when it is missing', async () => {
    await renderWithQuery(<DiagnosticsScreen config={{ ...config, apiUrl: null }} />);

    expect(
      await screen.findByText('Configure EXPO_PUBLIC_API_URL e gere o app de novo.'),
    ).toBeOnTheScreen();
    expect(fetchSpy).not.toHaveBeenCalled();
  });
});
