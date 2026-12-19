import { ApiError, NetworkError } from '@/domain/errors';
import type { Me } from '@/domain/models/me';
import { TERMS_VERSION } from '@/domain/models/terms';
import { makeMe } from '@/test-utils/fixtures';

import { MAX_DENIED_WATCH_RETRIES, SessionService } from '../session-service';
import {
  GoogleSignInFailedError,
  SessionExpiredError,
  type SessionAuthUser,
  type SessionDependencies,
  type UserDocument,
} from '../types';

const DOMAIN = 'school.example';
const teacher = makeMe({ email: 'ana@school.example' });

function problem(status: number, code: string | null = null): ApiError {
  return new ApiError(status, code);
}

const flush = () => new Promise((resolve) => setTimeout(resolve, 0));

function setup(options: { cachedMe?: Me | null; promptSeen?: boolean } = {}) {
  let authListener: ((user: SessionAuthUser | null) => void) | null = null;
  let userHandlers: {
    onChange: (user: UserDocument | null) => void;
    onDenied: () => void;
  } | null = null;
  const calls: string[] = [];
  let storedMe: Me | null = options.cachedMe ?? null;
  let promptSeen = options.promptSeen ?? false;

  const deps = {
    allowedEmailDomain: DOMAIN,
    auth: {
      subscribe: jest.fn((listener: (user: SessionAuthUser | null) => void) => {
        authListener = listener;
        return () => {
          authListener = null;
        };
      }),
      signInWithGoogle: jest.fn(async (): Promise<SessionAuthUser | null> => ({
        uid: 'u1',
        email: teacher.email,
      })),
      signInWithEmulatorEmail: jest.fn(async (email: string) => ({ uid: 'u2', email })),
      refreshIdToken: jest.fn(async () => {
        calls.push('refreshIdToken');
      }),
      signOut: jest.fn(async () => {
        calls.push('signOut');
      }),
    },
    api: {
      startSession: jest.fn(async () => {
        calls.push('startSession');
        return teacher;
      }),
      getMe: jest.fn(async () => {
        calls.push('getMe');
        return teacher;
      }),
      acceptTerms: jest.fn(async (_version: string) => teacher),
    },
    storage: {
      loadMe: jest.fn(async () => storedMe),
      saveMe: jest.fn(async (me: Me | null) => {
        storedMe = me;
      }),
      hasSeenNotificationPrompt: jest.fn(async () => promptSeen),
      markNotificationPromptSeen: jest.fn(async () => {
        promptSeen = true;
      }),
    },
    userWatch: {
      watch: jest.fn(
        (
          _userId: string,
          handlers: { onChange: (user: UserDocument | null) => void; onDenied: () => void },
        ) => {
          userHandlers = handlers;
          return () => {
            userHandlers = null;
          };
        },
      ),
    },
    clearLocalData: jest.fn(async () => {
      calls.push('clearLocalData');
    }),
    push: {
      start: jest.fn(async () => undefined),
      stop: jest.fn(async () => undefined),
    },
  } satisfies SessionDependencies;

  const service = new SessionService(deps);
  return {
    service,
    deps,
    calls,
    stored: () => storedMe,
    emitAuth: async (user: SessionAuthUser | null) => {
      authListener?.(user);
      await flush();
    },
    userDoc: () => userHandlers,
  };
}

async function startSignedIn(options?: Parameters<typeof setup>[0]) {
  const ctx = setup(options);
  ctx.service.start();
  await ctx.emitAuth({ uid: 'u1', email: teacher.email });
  return ctx;
}

describe('SessionService — the terms acceptance (V-09)', () => {
  const pending = makeMe({ email: teacher.email, termsAcceptance: null });
  const accepted = makeMe({ email: teacher.email });

  async function startPending(options?: Parameters<typeof setup>[0]) {
    const ctx = setup(options);
    ctx.deps.api.getMe.mockResolvedValue(pending);
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });
    return ctx;
  }

  it('does not register the push device before the acceptance, but watches the account', async () => {
    const ctx = await startPending();

    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn', me: pending });
    expect(ctx.deps.push.start).not.toHaveBeenCalled();
    expect(ctx.deps.userWatch.watch).toHaveBeenCalledTimes(1);
  });

  it('records the bundled version, keeps the new user and registers the device', async () => {
    const ctx = await startPending();
    ctx.deps.api.acceptTerms.mockResolvedValue(accepted);

    await ctx.service.acceptTerms();

    expect(ctx.deps.api.acceptTerms).toHaveBeenCalledWith(TERMS_VERSION);
    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn', me: accepted });
    expect(ctx.stored()).toEqual(accepted);
    expect(ctx.deps.push.start).toHaveBeenCalledTimes(1);
  });

  it('retries once with a new token after a 401', async () => {
    const ctx = await startPending();
    ctx.deps.api.acceptTerms.mockRejectedValueOnce(problem(401)).mockResolvedValueOnce(accepted);

    await ctx.service.acceptTerms();

    expect(ctx.deps.auth.refreshIdToken).toHaveBeenCalledTimes(1);
    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn', me: accepted });
  });

  it('goes back to the login when the session expired', async () => {
    const ctx = await startPending();
    ctx.deps.api.acceptTerms.mockRejectedValue(problem(401));

    await ctx.service.acceptTerms();

    expect(ctx.service.getState()).toEqual({ status: 'signedOut', signingIn: false, error: null });
    expect(ctx.deps.push.start).not.toHaveBeenCalled();
  });

  it('goes to AUTH-04 when the user was deactivated', async () => {
    const ctx = await startPending();
    ctx.deps.api.acceptTerms.mockRejectedValue(problem(403, 'USER_INACTIVE'));

    await ctx.service.acceptTerms();

    expect(ctx.service.getState()).toEqual({ status: 'disabled' });
  });

  it('goes to AUTH-04 when the listener sees the user deactivated on the screen', async () => {
    const ctx = await startPending();

    ctx.userDoc()?.onChange({
      name: pending.name,
      email: pending.email,
      role: pending.role,
      isActive: false,
      photoUrl: null,
    });

    expect(ctx.service.getState()).toEqual({ status: 'disabled' });
  });

  it('goes to AUTH-06 on a 426', async () => {
    const ctx = await startPending();
    ctx.deps.api.acceptTerms.mockRejectedValue(problem(426, 'APP_VERSION_UNSUPPORTED'));

    await ctx.service.acceptTerms();

    expect(ctx.service.getState()).toEqual({ status: 'updateRequired' });
  });

  it.each([
    ['the network', new NetworkError()],
    ['a 400', problem(400, 'VALIDATION_ERROR')],
    ['a 429', problem(429, 'RATE_LIMITED')],
    ['a 500', problem(500, 'INTERNAL_ERROR')],
  ])('stays on the screen and rejects on %s', async (_name, failure) => {
    const ctx = await startPending();
    ctx.deps.api.acceptTerms.mockRejectedValue(failure);

    await expect(ctx.service.acceptTerms()).rejects.toBe(failure);

    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn', me: pending });
    expect(ctx.deps.push.start).not.toHaveBeenCalled();
  });

  it('drops the answer when the person signed out meanwhile', async () => {
    const ctx = await startPending();
    let finish: (me: Me) => void = () => {};
    ctx.deps.api.acceptTerms.mockReturnValueOnce(
      new Promise<Me>((resolve) => {
        finish = resolve;
      }),
    );

    const accepting = ctx.service.acceptTerms();
    await ctx.service.signOut();
    finish(accepted);
    await accepting;

    expect(ctx.service.getState()).toEqual({ status: 'signedOut', signingIn: false, error: null });
    expect(ctx.stored()).toBeNull();
    expect(ctx.deps.push.start).not.toHaveBeenCalled();
  });

  it('offline, a cached user without the acceptance still has to accept', async () => {
    const ctx = setup({ cachedMe: pending });
    ctx.deps.api.getMe.mockRejectedValueOnce(new NetworkError());
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });

    expect(ctx.service.getState()).toMatchObject({
      status: 'signedIn',
      offline: true,
      me: pending,
    });
  });

  it('accepting after an offline start starts the listener and the push device', async () => {
    const ctx = setup({ cachedMe: pending });
    ctx.deps.api.getMe.mockRejectedValueOnce(new NetworkError());
    ctx.deps.api.acceptTerms.mockResolvedValue(accepted);
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });

    await ctx.service.acceptTerms();

    expect(ctx.service.getState()).toMatchObject({ offline: false, me: accepted });
    expect(ctx.deps.userWatch.watch).toHaveBeenCalledTimes(1);
    expect(ctx.deps.push.start).toHaveBeenCalledTimes(1);
  });
});

describe('SessionService — the push device (M7)', () => {
  it('registers it in an online session only', async () => {
    const online = await startSignedIn();
    expect(online.deps.push.start).toHaveBeenCalledTimes(1);

    const offline = setup({ cachedMe: teacher });
    offline.deps.api.getMe.mockRejectedValueOnce(new NetworkError());
    offline.service.start();
    await offline.emitAuth({ uid: 'u1', email: teacher.email });
    expect(offline.service.getState()).toMatchObject({ status: 'signedIn', offline: true });
    expect(offline.deps.push.start).not.toHaveBeenCalled();
  });

  it('removes it before anything else when signing out, while the token still works', async () => {
    const { service, deps, calls } = await startSignedIn();
    deps.push.stop.mockImplementation(async () => {
      calls.push('push.stop');
    });
    calls.length = 0;

    await service.signOut();

    expect(calls[0]).toBe('push.stop');
    expect(calls.indexOf('push.stop')).toBeLessThan(calls.indexOf('signOut'));
  });
});

describe('SessionService — saved session (AUTH-01)', () => {
  it('starts in checking and goes to the login when there is no Firebase session', async () => {
    const { service, emitAuth } = setup();
    expect(service.getState()).toEqual({ status: 'checking' });

    service.start();
    await emitAuth(null);

    expect(service.getState()).toEqual({ status: 'signedOut', signingIn: false, error: null });
  });

  it('verifies a saved session with GET /me, caches the user and watches its document', async () => {
    const { service, deps, stored } = await startSignedIn();

    expect(service.getState()).toEqual({
      status: 'signedIn',
      me: teacher,
      offline: false,
      notificationPrompt: true,
    });
    expect(stored()).toEqual(teacher);
    expect(deps.userWatch.watch).toHaveBeenCalledWith(teacher.id, expect.any(Object));
  });

  it('does not ask for notifications again on this device', async () => {
    const { service } = await startSignedIn({ promptSeen: true });

    expect(service.getState()).toMatchObject({ status: 'signedIn', notificationPrompt: false });
  });

  it('opens with the cached user and the offline flag when the API is unreachable', async () => {
    const ctx = setup({ cachedMe: teacher });
    ctx.deps.api.getMe.mockRejectedValueOnce(new NetworkError());
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });

    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn', offline: true });
    expect(ctx.deps.userWatch.watch).not.toHaveBeenCalled();
  });

  it('shows the offline screen without a cached user and recovers on retry', async () => {
    const ctx = setup();
    ctx.deps.api.getMe.mockRejectedValueOnce(new NetworkError());
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });
    expect(ctx.service.getState()).toEqual({ status: 'offline' });

    await ctx.service.retryCheck();

    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn', offline: false });
  });

  it('refreshes the token silently and retries once on 401', async () => {
    const ctx = setup();
    ctx.deps.api.getMe.mockRejectedValueOnce(problem(401, 'UNAUTHENTICATED'));
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });

    expect(ctx.deps.api.getMe).toHaveBeenCalledTimes(2);
    expect(ctx.calls).toEqual(['refreshIdToken', 'getMe']);
    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn' });
  });

  it('goes back to the login when the retry is still 401', async () => {
    const ctx = setup({ cachedMe: teacher });
    ctx.deps.api.getMe.mockRejectedValue(problem(401, 'UNAUTHENTICATED'));
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });

    expect(ctx.service.getState()).toEqual({ status: 'signedOut', signingIn: false, error: null });
    expect(ctx.deps.auth.signOut).toHaveBeenCalled();
    expect(ctx.stored()).toBeNull();
  });

  it('shows the inactive variant of AUTH-03 (not AUTH-04) when the saved user is inactive', async () => {
    const ctx = setup();
    ctx.deps.api.getMe.mockRejectedValue(problem(403, 'USER_INACTIVE'));
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });

    expect(ctx.service.getState()).toEqual({
      status: 'denied',
      reason: 'inactive',
      email: teacher.email,
    });
  });

  it('shows the check error with a support code on other failures', async () => {
    const ctx = setup();
    ctx.deps.api.getMe.mockRejectedValue(problem(500, 'INTERNAL_ERROR'));
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });

    expect(ctx.service.getState()).toEqual({
      status: 'checkFailed',
      supportCode: 'ERR-500-INTERNAL_ERROR',
    });
  });

  it('asks for an update on APP_VERSION_UNSUPPORTED', async () => {
    const ctx = setup();
    ctx.deps.api.getMe.mockRejectedValue(problem(426, 'APP_VERSION_UNSUPPORTED'));
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });

    expect(ctx.service.getState()).toEqual({ status: 'updateRequired' });
  });
});

describe('SessionService — sign-in (AUTH-02 and AUTH-03)', () => {
  async function signedOut() {
    const ctx = setup();
    ctx.service.start();
    await ctx.emitAuth(null);
    return ctx;
  }

  it('signs in with Google, starts the session and then refreshes the token for the claim', async () => {
    const ctx = await signedOut();

    await ctx.service.signIn();

    expect(ctx.calls).toEqual(['signOut', 'startSession', 'refreshIdToken']);
    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn', me: teacher });
  });

  it('ignores auth events fired while it signs in', async () => {
    const ctx = await signedOut();
    ctx.deps.auth.signInWithGoogle.mockImplementationOnce(async () => {
      await ctx.emitAuth({ uid: 'u1', email: teacher.email });
      return { uid: 'u1', email: teacher.email };
    });

    await ctx.service.signIn();

    expect(ctx.deps.api.getMe).not.toHaveBeenCalled();
    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn' });
  });

  it('shows the loading state while signing in', async () => {
    const ctx = await signedOut();
    let release: (user: SessionAuthUser | null) => void = () => {};
    ctx.deps.auth.signInWithGoogle.mockReturnValueOnce(
      new Promise((resolve) => {
        release = resolve;
      }),
    );

    const pending = ctx.service.signIn();
    await flush();
    expect(ctx.service.getState()).toEqual({ status: 'signedOut', signingIn: true, error: null });

    release(null);
    await pending;
    expect(ctx.service.getState()).toEqual({ status: 'signedOut', signingIn: false, error: null });
  });

  it.each([
    ['failed', 'google-failed'],
    ['play-services', 'play-services'],
  ] as const)('maps a Google %s failure to the %s login error', async (reason, error) => {
    const ctx = await signedOut();
    ctx.deps.auth.signInWithGoogle.mockRejectedValueOnce(new GoogleSignInFailedError(reason));

    await ctx.service.signIn();

    expect(ctx.service.getState()).toEqual({ status: 'signedOut', signingIn: false, error });
  });

  it.each([
    ['x@students.school.example', 403, 'EMAIL_DOMAIN_NOT_ALLOWED', 'student-domain'],
    ['x@gmail.com', 403, 'EMAIL_DOMAIN_NOT_ALLOWED', 'other-domain'],
    ['x@school.example', 403, 'USER_NOT_AUTHORIZED', 'not-authorized'],
    ['x@school.example', 403, 'USER_INACTIVE', 'inactive'],
    ['x@school.example', 409, 'ACCOUNT_LINK_CONFLICT', 'account-link-conflict'],
  ])('shows AUTH-03 for %s answered %i %s', async (email, status, code, reason) => {
    const ctx = await signedOut();
    ctx.deps.auth.signInWithGoogle.mockResolvedValueOnce({ uid: 'u9', email });
    ctx.deps.api.startSession.mockRejectedValueOnce(problem(status, code));

    await ctx.service.signIn();

    expect(ctx.service.getState()).toEqual({ status: 'denied', reason, email });
    expect(ctx.calls.slice(-1)).toEqual(['signOut']);
    expect(ctx.deps.clearLocalData).toHaveBeenCalled();
  });

  it('lets "Usar outra conta" sign in again from AUTH-03', async () => {
    const ctx = await signedOut();
    ctx.deps.api.startSession.mockRejectedValueOnce(problem(403, 'USER_NOT_AUTHORIZED'));
    await ctx.service.signIn();
    expect(ctx.service.getState()).toMatchObject({ status: 'denied' });

    await ctx.service.signIn();

    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn' });
  });

  it.each([
    [problem(401, 'UNAUTHENTICATED'), 'rejected'],
    [new NetworkError(), 'network'],
    [problem(500, 'INTERNAL_ERROR'), 'unexpected'],
  ])('shows a login error and signs out on %p', async (error, expected) => {
    const ctx = await signedOut();
    ctx.deps.api.startSession.mockRejectedValueOnce(error);

    await ctx.service.signIn();

    expect(ctx.service.getState()).toEqual({
      status: 'signedOut',
      signingIn: false,
      error: expected,
    });
    expect(ctx.deps.auth.signOut).toHaveBeenCalledTimes(2);
  });

  it('signs in to the emulator with the typed e-mail', async () => {
    const ctx = await signedOut();

    await ctx.service.signInWithEmulatorEmail('admin@school.example');

    expect(ctx.deps.auth.signInWithEmulatorEmail).toHaveBeenCalledWith('admin@school.example');
    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn' });
  });

  it('does not start a sign-in while signed in', async () => {
    const ctx = await startSignedIn();

    await ctx.service.signIn();

    expect(ctx.deps.auth.signInWithGoogle).not.toHaveBeenCalled();
  });
});

describe('SessionService — during the session (9.3)', () => {
  it('goes to AUTH-04 when GET /me answers USER_INACTIVE', async () => {
    const ctx = await startSignedIn();
    ctx.deps.api.getMe.mockRejectedValueOnce(problem(403, 'USER_INACTIVE'));

    await ctx.service.refresh();

    expect(ctx.service.getState()).toEqual({ status: 'disabled' });
    expect(ctx.userDoc()).toBeNull();
  });

  it('keeps the session and flags offline when the refresh has no connection', async () => {
    const ctx = await startSignedIn();
    ctx.deps.api.getMe.mockRejectedValueOnce(new NetworkError());

    await ctx.service.refresh();

    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn', offline: true });
  });

  it('updates the user and clears the offline flag on a successful refresh', async () => {
    const ctx = await startSignedIn();
    ctx.deps.api.getMe.mockResolvedValueOnce({ ...teacher, role: 'ADMIN' });

    await ctx.service.refresh();

    expect(ctx.service.getState()).toMatchObject({
      status: 'signedIn',
      offline: false,
      me: { role: 'ADMIN' },
    });
  });

  it('returns to the login when the refresh is still 401 after the token refresh', async () => {
    const ctx = await startSignedIn();
    ctx.deps.api.getMe.mockRejectedValue(problem(401, 'UNAUTHENTICATED'));

    await ctx.service.refresh();

    expect(ctx.service.getState()).toEqual({ status: 'signedOut', signingIn: false, error: null });
  });

  it('keeps the session on unexpected refresh failures', async () => {
    const ctx = await startSignedIn();
    ctx.deps.api.getMe.mockRejectedValueOnce(problem(503, 'SERVICE_UNAVAILABLE'));

    await ctx.service.refresh();

    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn' });
  });

  it('goes to AUTH-04 as soon as the user document says inactive', async () => {
    const ctx = await startSignedIn();

    ctx.userDoc()?.onChange({
      name: teacher.name,
      email: teacher.email,
      role: 'TEACHER',
      isActive: false,
      photoUrl: null,
    });

    expect(ctx.service.getState()).toEqual({ status: 'disabled' });
  });

  it('applies role and name changes from the user document', async () => {
    const ctx = await startSignedIn();

    ctx.userDoc()?.onChange({
      name: 'Ana Nova',
      email: teacher.email,
      role: 'ADMIN',
      isActive: true,
      photoUrl: 'https://example.test/a.png',
    });

    expect(ctx.service.getState()).toMatchObject({
      status: 'signedIn',
      me: { name: 'Ana Nova', role: 'ADMIN', photoUrl: 'https://example.test/a.png' },
    });
  });

  it('confirms with GET /me when the Rules deny the user document', async () => {
    const ctx = await startSignedIn();
    ctx.deps.api.getMe.mockRejectedValueOnce(problem(403, 'USER_INACTIVE'));

    ctx.userDoc()?.onDenied();
    await flush();

    expect(ctx.service.getState()).toEqual({ status: 'disabled' });
  });

  it('lets other API calls report USER_INACTIVE and APP_VERSION_UNSUPPORTED', async () => {
    const ctx = await startSignedIn();
    expect(ctx.service.handleApiError(problem(404, 'NOT_FOUND'))).toBe(false);

    expect(ctx.service.handleApiError(problem(403, 'USER_INACTIVE'))).toBe(true);
    expect(ctx.service.getState()).toEqual({ status: 'disabled' });
  });

  it('remembers that AUTH-05 was answered', async () => {
    const ctx = await startSignedIn();

    await ctx.service.dismissNotificationPrompt();

    expect(ctx.service.getState()).toMatchObject({ notificationPrompt: false });
    expect(ctx.deps.storage.markNotificationPromptSeen).toHaveBeenCalled();
  });

  it('clears local data and signs out on "Sair"', async () => {
    const ctx = await startSignedIn();

    await ctx.service.signOut();

    expect(ctx.deps.clearLocalData).toHaveBeenCalled();
    expect(ctx.stored()).toBeNull();
    expect(ctx.deps.auth.signOut).toHaveBeenCalled();
    expect(ctx.userDoc()).toBeNull();
    expect(ctx.service.getState()).toEqual({ status: 'signedOut', signingIn: false, error: null });
  });

  it('goes to the login when Firebase drops the session', async () => {
    const ctx = await startSignedIn();

    await ctx.emitAuth(null);

    expect(ctx.service.getState()).toEqual({ status: 'signedOut', signingIn: false, error: null });
  });

  it('notifies subscribers on every change', async () => {
    const ctx = setup();
    const listener = jest.fn();
    const unsubscribe = ctx.service.subscribe(listener);
    ctx.service.start();
    await ctx.emitAuth(null);

    expect(listener).toHaveBeenCalled();
    unsubscribe();
  });
});

describe('SessionService — review fixes', () => {
  it('stops resubscribing when the Rules keep denying the user document (I-1)', async () => {
    const ctx = await startSignedIn();
    const getMeBefore = ctx.deps.api.getMe.mock.calls.length;

    for (let i = 0; i < 5; i += 1) {
      ctx.userDoc()?.onDenied();
      await flush();
    }

    expect(ctx.deps.userWatch.watch).toHaveBeenCalledTimes(1 + MAX_DENIED_WATCH_RETRIES);
    expect(ctx.deps.api.getMe.mock.calls.length - getMeBefore).toBe(MAX_DENIED_WATCH_RETRIES);
    expect(ctx.deps.auth.refreshIdToken).toHaveBeenCalledTimes(MAX_DENIED_WATCH_RETRIES);
    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn' });
  });

  it('resubscribes on the next scheduled check after the retry budget is spent', async () => {
    const ctx = await startSignedIn();
    ctx.userDoc()?.onDenied();
    await flush();
    ctx.userDoc()?.onDenied();
    await flush();
    const watches = ctx.deps.userWatch.watch.mock.calls.length;

    await ctx.service.refresh();

    expect(ctx.deps.userWatch.watch).toHaveBeenCalledTimes(watches + 1);
  });

  it('allows new retries once the listener delivers data again', async () => {
    const ctx = await startSignedIn();
    ctx.userDoc()?.onDenied();
    await flush();
    ctx.userDoc()?.onChange({
      name: teacher.name,
      email: teacher.email,
      role: 'TEACHER',
      isActive: true,
      photoUrl: null,
    });
    const watches = ctx.deps.userWatch.watch.mock.calls.length;

    ctx.userDoc()?.onDenied();
    await flush();

    expect(ctx.deps.userWatch.watch).toHaveBeenCalledTimes(watches + 1);
  });

  it('goes to the login when Firebase refuses to renew the token (I-4)', async () => {
    const ctx = setup({ cachedMe: teacher });
    ctx.deps.api.getMe.mockRejectedValueOnce(problem(401, 'UNAUTHENTICATED'));
    ctx.deps.auth.refreshIdToken.mockRejectedValueOnce(new SessionExpiredError());
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });

    expect(ctx.service.getState()).toEqual({ status: 'signedOut', signingIn: false, error: null });
    expect(ctx.stored()).toBeNull();
  });

  it('opens offline from the cache when the token renewal has no connection (I-4)', async () => {
    const ctx = setup({ cachedMe: teacher });
    ctx.deps.api.getMe.mockRejectedValueOnce(problem(401, 'UNAUTHENTICATED'));
    ctx.deps.auth.refreshIdToken.mockRejectedValueOnce(new NetworkError());
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });

    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn', offline: true });
  });

  it('shows the login error when the claim refresh is refused after /session', async () => {
    const ctx = setup();
    ctx.service.start();
    await ctx.emitAuth(null);
    ctx.deps.auth.refreshIdToken.mockRejectedValueOnce(new SessionExpiredError());

    await ctx.service.signIn();

    expect(ctx.service.getState()).toEqual({
      status: 'signedOut',
      signingIn: false,
      error: 'rejected',
    });
  });

  it('keeps the sign-out when Firebase drops the user while the check is running (I-4 race)', async () => {
    const ctx = setup();
    let fail: (error: unknown) => void = () => {};
    ctx.deps.api.getMe.mockReturnValueOnce(
      new Promise<Me>((_resolve, reject) => {
        fail = reject;
      }),
    );
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });

    await ctx.emitAuth(null);
    fail(problem(500, 'INTERNAL_ERROR'));
    await flush();

    expect(ctx.service.getState()).toEqual({ status: 'signedOut', signingIn: false, error: null });
  });

  it('starts the listener when a refresh succeeds after an offline start (I-3)', async () => {
    const ctx = setup({ cachedMe: teacher });
    ctx.deps.api.getMe.mockRejectedValueOnce(new NetworkError());
    ctx.service.start();
    await ctx.emitAuth({ uid: 'u1', email: teacher.email });
    expect(ctx.deps.userWatch.watch).not.toHaveBeenCalled();

    await ctx.service.refresh();

    expect(ctx.service.getState()).toMatchObject({ status: 'signedIn', offline: false });
    expect(ctx.deps.userWatch.watch).toHaveBeenCalledTimes(1);
  });
});
