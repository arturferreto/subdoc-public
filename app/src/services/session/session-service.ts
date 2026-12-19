import { ApiError, NetworkError, supportCode } from '@/domain/errors';
import type { Me } from '@/domain/models/me';
import { needsTermsAcceptance, TERMS_VERSION } from '@/domain/models/terms';
import { isSubdomainEmail } from '@/domain/validation/email-domain';

import {
  GoogleSignInFailedError,
  SessionExpiredError,
  type AccessDenialReason,
  type SessionAuthUser,
  type SessionDependencies,
  type SessionState,
  type SignInError,
  type UserDocument,
} from './types';

export const MAX_DENIED_WATCH_RETRIES = 1;

type Context = 'check' | 'signIn' | 'refresh';

export class SessionService {
  private state: SessionState = { status: 'checking' };
  private readonly listeners = new Set<() => void>();
  private unsubscribeAuth: (() => void) | null = null;
  private unsubscribeUser: (() => void) | null = null;
  private busy = false;
  private authEmail: string | null = null;
  private epoch = 0;
  private deniedWatchRetries = 0;

  constructor(private readonly deps: SessionDependencies) {}

  readonly getState = (): SessionState => this.state;

  readonly subscribe = (listener: () => void): (() => void) => {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  };

  start(): void {
    if (!this.unsubscribeAuth) {
      this.unsubscribeAuth = this.deps.auth.subscribe((user) => void this.onAuthUser(user));
    }
  }

  stop(): void {
    this.unsubscribeAuth?.();
    this.unsubscribeAuth = null;
    this.stopWatchingUser();
  }

  async signIn(): Promise<void> {
    await this.runSignIn(() => this.deps.auth.signInWithGoogle());
  }

  async signInWithEmulatorEmail(email: string): Promise<void> {
    await this.runSignIn(() => this.deps.auth.signInWithEmulatorEmail(email));
  }

  async retryCheck(): Promise<void> {
    if (this.state.status !== 'checkFailed' && this.state.status !== 'offline') {
      return;
    }
    await this.checkSavedSession();
  }

  async refresh(): Promise<void> {
    if (this.state.status !== 'signedIn') {
      return;
    }
    const epoch = this.epoch;
    try {
      const me = await this.getMeRetryingOnce();
      if (epoch !== this.epoch) {
        return;
      }
      await this.deps.storage.saveMe(me);
      this.updateSignedIn((current) => ({ ...current, me, offline: false }));
      if (!this.unsubscribeUser) {
        this.watchUser(me.id);
      }
    } catch (error) {
      if (epoch !== this.epoch) {
        return;
      }
      if (error instanceof NetworkError) {
        this.updateSignedIn((current) => ({ ...current, offline: true }));
        return;
      }
      await this.handleAccountError(error, 'refresh', this.currentEmail());
    }
  }

  async acceptTerms(): Promise<void> {
    if (this.state.status !== 'signedIn') {
      return;
    }
    const epoch = this.epoch;
    try {
      const me = await this.retryingOnce(() => this.deps.api.acceptTerms(TERMS_VERSION));
      if (epoch !== this.epoch) {
        return;
      }
      await this.deps.storage.saveMe(me);
      this.updateSignedIn((current) => ({ ...current, me, offline: false }));
      if (!this.unsubscribeUser) {
        this.watchUser(me.id);
      }
      this.startPush(me);
    } catch (error) {
      if (epoch !== this.epoch) {
        return;
      }
      if (!(error instanceof NetworkError)) {
        await this.handleAccountError(error, 'refresh', this.currentEmail());
      }
      if (this.state.status === 'signedIn') {
        throw error;
      }
    }
  }

  handleApiError(error: unknown): boolean {
    if (!(error instanceof ApiError) || this.state.status !== 'signedIn') {
      return false;
    }
    if (error.code === 'USER_INACTIVE') {
      this.toDisabled();
      return true;
    }
    if (error.status === 426 || error.code === 'APP_VERSION_UNSUPPORTED') {
      this.stopWatchingUser();
      this.setState({ status: 'updateRequired' });
      return true;
    }
    return false;
  }

  async dismissNotificationPrompt(): Promise<void> {
    await this.deps.storage.markNotificationPromptSeen();
    this.updateSignedIn((current) => ({ ...current, notificationPrompt: false }));
  }

  async signOut(): Promise<void> {
    this.busy = true;
    this.epoch += 1;
    try {
      this.stopWatchingUser();
      await this.clearLocalSession();
      this.setState({ status: 'signedOut', signingIn: false, error: null });
    } finally {
      this.busy = false;
    }
  }

  private async onAuthUser(user: SessionAuthUser | null): Promise<void> {
    if (this.busy) {
      return;
    }
    if (user) {
      this.authEmail = user.email;
      if (this.state.status === 'checking') {
        await this.checkSavedSession();
      }
      return;
    }
    if (
      this.state.status === 'checking' ||
      this.state.status === 'signedIn' ||
      this.state.status === 'offline' ||
      this.state.status === 'checkFailed'
    ) {
      this.epoch += 1;
      this.stopWatchingUser();
      await this.deps.storage.saveMe(null);
      this.setState({ status: 'signedOut', signingIn: false, error: null });
    }
  }

  private async checkSavedSession(): Promise<void> {
    const epoch = this.epoch;
    this.setState({ status: 'checking' });
    try {
      const me = await this.getMeRetryingOnce();
      if (epoch !== this.epoch) {
        return;
      }
      await this.enterSession(me, false);
    } catch (error) {
      if (epoch !== this.epoch) {
        return;
      }
      if (error instanceof NetworkError) {
        const cached = await this.deps.storage.loadMe();
        if (cached) {
          await this.enterSession(cached, true);
        } else {
          this.setState({ status: 'offline' });
        }
        return;
      }
      await this.handleAccountError(error, 'check', this.authEmail);
    }
  }

  private async runSignIn(signInWith: () => Promise<SessionAuthUser | null>): Promise<void> {
    if (this.state.status !== 'signedOut' && this.state.status !== 'denied') {
      return;
    }
    this.busy = true;
    this.setState({ status: 'signedOut', signingIn: true, error: null });
    let user: SessionAuthUser | null = null;
    try {
      await this.deps.auth.signOut();
      user = await signInWith();
      if (!user) {
        this.setState({ status: 'signedOut', signingIn: false, error: null });
        return;
      }
      const me = await this.deps.api.startSession();
      await this.deps.auth.refreshIdToken();
      await this.enterSession(me, false);
    } catch (error) {
      await this.handleSignInError(error, user?.email ?? null);
    } finally {
      this.busy = false;
    }
  }

  private async handleSignInError(error: unknown, email: string | null): Promise<void> {
    if (error instanceof GoogleSignInFailedError) {
      this.toSignedOutWithError(
        error.reason === 'play-services' ? 'play-services' : 'google-failed',
      );
      return;
    }
    if (error instanceof NetworkError) {
      await this.clearLocalSession();
      this.toSignedOutWithError('network');
      return;
    }
    if (error instanceof SessionExpiredError) {
      await this.clearLocalSession();
      this.toSignedOutWithError('rejected');
      return;
    }
    if (error instanceof ApiError) {
      await this.handleAccountError(error, 'signIn', email);
      return;
    }
    await this.clearLocalSession();
    this.toSignedOutWithError('unexpected');
  }

  private async handleAccountError(
    error: unknown,
    context: Context,
    knownEmail: string | null,
  ): Promise<void> {
    const apiError = error instanceof ApiError ? error : null;

    if (apiError && (apiError.status === 426 || apiError.code === 'APP_VERSION_UNSUPPORTED')) {
      this.stopWatchingUser();
      this.setState({ status: 'updateRequired' });
      return;
    }
    if (apiError?.code === 'USER_INACTIVE' && context === 'refresh') {
      this.toDisabled();
      return;
    }
    const reason = apiError ? this.denialReason(apiError, knownEmail) : null;
    if (reason) {
      const email = knownEmail ?? this.currentEmail();
      this.stopWatchingUser();
      await this.clearLocalSession();
      this.setState({ status: 'denied', reason, email });
      return;
    }
    if (apiError?.status === 401 || error instanceof SessionExpiredError) {
      this.stopWatchingUser();
      await this.clearLocalSession();
      this.setState({
        status: 'signedOut',
        signingIn: false,
        error: context === 'signIn' ? 'rejected' : null,
      });
      return;
    }
    if (context === 'signIn') {
      await this.clearLocalSession();
      this.toSignedOutWithError('unexpected');
      return;
    }
    if (context === 'check') {
      this.setState({ status: 'checkFailed', supportCode: supportCode(error) });
    }
  }

  private denialReason(error: ApiError, email: string | null): AccessDenialReason | null {
    switch (error.code) {
      case 'EMAIL_DOMAIN_NOT_ALLOWED': {
        const domain = this.deps.allowedEmailDomain;
        return email && domain && isSubdomainEmail(email, domain)
          ? 'student-domain'
          : 'other-domain';
      }
      case 'USER_NOT_AUTHORIZED':
        return 'not-authorized';
      case 'USER_INACTIVE':
        return 'inactive';
      case 'ACCOUNT_LINK_CONFLICT':
        return 'account-link-conflict';
      default:
        return null;
    }
  }

  private getMeRetryingOnce(): Promise<Me> {
    return this.retryingOnce(() => this.deps.api.getMe());
  }

  private async retryingOnce(request: () => Promise<Me>): Promise<Me> {
    try {
      return await request();
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        await this.deps.auth.refreshIdToken();
        return request();
      }
      throw error;
    }
  }

  private async enterSession(me: Me, offline: boolean): Promise<void> {
    if (!offline) {
      await this.deps.storage.saveMe(me);
    }
    const notificationPrompt = !(await this.deps.storage.hasSeenNotificationPrompt());
    this.deniedWatchRetries = 0;
    this.setState({ status: 'signedIn', me, offline, notificationPrompt });
    if (!offline) {
      this.watchUser(me.id);
      this.startPush(me);
    }
  }

  private startPush(me: Me): void {
    if (!needsTermsAcceptance(me.termsAcceptance)) {
      void this.deps.push?.start().catch(() => undefined);
    }
  }

  private watchUser(userId: string): void {
    this.stopWatchingUser();
    this.unsubscribeUser = this.deps.userWatch.watch(userId, {
      onChange: (user) => {
        this.deniedWatchRetries = 0;
        this.onUserDocument(user);
      },
      onDenied: () => {
        this.unsubscribeUser = null;
        void this.recoverDeniedWatch(userId);
      },
    });
  }

  private async recoverDeniedWatch(userId: string): Promise<void> {
    if (this.deniedWatchRetries >= MAX_DENIED_WATCH_RETRIES) {
      return;
    }
    this.deniedWatchRetries += 1;
    const epoch = this.epoch;
    try {
      await this.deps.auth.refreshIdToken();
      const me = await this.deps.api.getMe();
      if (epoch !== this.epoch || this.state.status !== 'signedIn') {
        return;
      }
      this.updateSignedIn((current) => ({ ...current, me, offline: false }));
      this.watchUser(userId);
    } catch (error) {
      if (epoch !== this.epoch) {
        return;
      }
      if (error instanceof NetworkError) {
        this.updateSignedIn((current) => ({ ...current, offline: true }));
        return;
      }
      await this.handleAccountError(error, 'refresh', this.currentEmail());
    }
  }

  private onUserDocument(user: UserDocument | null): void {
    if (!user || this.state.status !== 'signedIn') {
      return;
    }
    if (!user.isActive) {
      this.toDisabled();
      return;
    }
    this.updateSignedIn((current) => ({
      ...current,
      me: {
        ...current.me,
        name: user.name,
        email: user.email,
        role: user.role,
        photoUrl: user.photoUrl,
      },
    }));
  }

  private toDisabled(): void {
    this.stopWatchingUser();
    this.setState({ status: 'disabled' });
  }

  private toSignedOutWithError(error: SignInError): void {
    this.setState({ status: 'signedOut', signingIn: false, error });
  }

  private stopWatchingUser(): void {
    this.unsubscribeUser?.();
    this.unsubscribeUser = null;
  }

  private async clearLocalSession(): Promise<void> {
    await this.deps.push?.stop().catch(() => undefined);
    await Promise.allSettled([this.deps.clearLocalData(), this.deps.storage.saveMe(null)]);
    await this.deps.auth.signOut().catch(() => undefined);
  }

  private currentEmail(): string | null {
    return this.state.status === 'signedIn' ? this.state.me.email : this.authEmail;
  }

  private updateSignedIn(
    update: (current: Extract<SessionState, { status: 'signedIn' }>) => SessionState,
  ): void {
    if (this.state.status === 'signedIn') {
      this.setState(update(this.state));
    }
  }

  private setState(next: SessionState): void {
    this.state = next;
    for (const listener of this.listeners) {
      listener();
    }
  }
}
