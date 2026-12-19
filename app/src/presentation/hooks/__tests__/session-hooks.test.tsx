import { act, render, renderHook, screen } from '@testing-library/react-native';
import type { ReactNode } from 'react';

import { ToastProvider } from '@/presentation/components';
import type { SessionService, SessionState } from '@/services/session';
import { makeMe } from '@/test-utils/fixtures';

import { useRoleChangeToast } from '../useRoleChangeToast';
import { useSessionReconnect } from '../useSessionReconnect';

function fakeSession() {
  return {
    refresh: jest.fn(async () => undefined),
    retryCheck: jest.fn(async () => undefined),
  } as unknown as SessionService & { refresh: jest.Mock; retryCheck: jest.Mock };
}

describe('useSessionReconnect', () => {
  const offlineSession: SessionState = {
    status: 'signedIn',
    me: makeMe(),
    offline: true,
    notificationPrompt: false,
  };

  it('calls GET /me when the connection comes back on a session opened offline', async () => {
    const session = fakeSession();
    const { rerender } = await renderHook(
      ({ online }: { online: boolean }) => useSessionReconnect(session, offlineSession, online),
      { initialProps: { online: false } },
    );
    expect(session.refresh).not.toHaveBeenCalled();

    await rerender({ online: true });

    expect(session.refresh).toHaveBeenCalledTimes(1);
  });

  it('checks the saved session again from the full-screen offline state', async () => {
    const session = fakeSession();
    const { rerender } = await renderHook(
      ({ online }: { online: boolean }) =>
        useSessionReconnect(session, { status: 'offline' }, online),
      { initialProps: { online: false } },
    );

    await rerender({ online: true });

    expect(session.retryCheck).toHaveBeenCalledTimes(1);
  });

  it('does nothing while online the whole time', async () => {
    const session = fakeSession();
    const { rerender } = await renderHook(
      ({ online }: { online: boolean }) => useSessionReconnect(session, offlineSession, online),
      { initialProps: { online: true } },
    );
    await rerender({ online: true });

    expect(session.refresh).not.toHaveBeenCalled();
  });
});

describe('useRoleChangeToast', () => {
  function Probe({ role }: { role: 'TEACHER' | 'ADMIN' | null }) {
    useRoleChangeToast(role);
    return null;
  }
  const wrap = (children: ReactNode) => <ToastProvider>{children}</ToastProvider>;

  it('announces the new role, but not the first one', async () => {
    jest.useFakeTimers();
    const { rerender } = await render(wrap(<Probe role="ADMIN" />));
    expect(screen.queryByTestId('toast')).toBeNull();

    await rerender(wrap(<Probe role="TEACHER" />));

    expect(screen.getByText('Seu perfil agora é Professor(a)')).toBeOnTheScreen();
    await act(async () => {
      jest.advanceTimersByTime(4000);
    });
    expect(screen.queryByTestId('toast')).toBeNull();
    jest.useRealTimers();
  });
});
