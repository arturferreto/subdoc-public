import type { Me } from '@/domain/models/me';

export type AccessDenialReason =
  'student-domain' | 'other-domain' | 'not-authorized' | 'inactive' | 'account-link-conflict';

export type SignInError = 'google-failed' | 'play-services' | 'network' | 'rejected' | 'unexpected';

export type SessionState =
  | { status: 'checking' }
  | { status: 'checkFailed'; supportCode: string }
  | { status: 'offline' }
  | { status: 'signedOut'; signingIn: boolean; error: SignInError | null }
  | { status: 'denied'; reason: AccessDenialReason; email: string | null }
  | { status: 'disabled' }
  | { status: 'updateRequired' }
  | { status: 'signedIn'; me: Me; offline: boolean; notificationPrompt: boolean };

export type SessionStatus = SessionState['status'];

export interface SessionAuthUser {
  uid: string;
  email: string | null;
}

export interface AuthPort {
  subscribe(listener: (user: SessionAuthUser | null) => void): () => void;
  signInWithGoogle(): Promise<SessionAuthUser | null>;
  signInWithEmulatorEmail(email: string): Promise<SessionAuthUser>;
  refreshIdToken(): Promise<void>;
  signOut(): Promise<void>;
}

export interface SessionApiPort {
  startSession(): Promise<Me>;
  getMe(): Promise<Me>;
  acceptTerms(version: string): Promise<Me>;
}

export interface SessionStoragePort {
  loadMe(): Promise<Me | null>;
  saveMe(me: Me | null): Promise<void>;
  hasSeenNotificationPrompt(): Promise<boolean>;
  markNotificationPromptSeen(): Promise<void>;
}

export interface UserDocument {
  name: string;
  email: string;
  role: Me['role'];
  isActive: boolean;
  photoUrl: string | null;
}

export interface UserWatchPort {
  watch(
    userId: string,
    handlers: { onChange: (user: UserDocument | null) => void; onDenied: () => void },
  ): () => void;
}

export interface SessionDependencies {
  auth: AuthPort;
  api: SessionApiPort;
  storage: SessionStoragePort;
  userWatch: UserWatchPort;
  clearLocalData(): Promise<void>;
  allowedEmailDomain: string | null;
  push?: { start(): Promise<void>; stop(): Promise<void> };
}

export class GoogleSignInFailedError extends Error {
  constructor(
    readonly reason: 'play-services' | 'failed',
    cause?: unknown,
  ) {
    super(`Google Sign-In failed: ${reason}`, { cause });
    this.name = 'GoogleSignInFailedError';
  }
}

export class SessionExpiredError extends Error {
  constructor(cause?: unknown) {
    super('Firebase session expired', { cause });
    this.name = 'SessionExpiredError';
  }
}
