import { NetworkError } from '@/domain/errors';
import {
  getCurrentIdToken,
  GoogleSignInError,
  signInWithEmulatorGoogleAccount,
  signInWithGoogle,
  signInWithGoogleIdToken,
  signOutOfFirebase,
  signOutOfGoogle,
  subscribeToAuthUser,
} from '@/firebase';

import { GoogleSignInFailedError, SessionExpiredError, type AuthPort } from './types';

function firebaseCode(error: unknown): string | null {
  const code = (error as { code?: unknown } | null)?.code;
  return typeof code === 'string' ? code : null;
}

export function createFirebaseAuthAdapter(): AuthPort {
  return {
    subscribe: subscribeToAuthUser,
    async signInWithGoogle() {
      let idToken: string;
      try {
        idToken = await signInWithGoogle();
      } catch (error) {
        if (error instanceof GoogleSignInError) {
          if (error.reason === 'cancelled' || error.reason === 'in-progress') {
            return null;
          }
          throw new GoogleSignInFailedError(
            error.reason === 'play-services' ? 'play-services' : 'failed',
            error,
          );
        }
        throw new GoogleSignInFailedError('failed', error);
      }
      return signInWithGoogleIdToken(idToken);
    },
    signInWithEmulatorEmail: signInWithEmulatorGoogleAccount,
    async refreshIdToken() {
      try {
        await getCurrentIdToken(true);
      } catch (error) {
        if (firebaseCode(error) === 'auth/network-request-failed') {
          throw new NetworkError(error);
        }
        throw new SessionExpiredError(error);
      }
    },
    async signOut() {
      await Promise.allSettled([signOutOfFirebase(), signOutOfGoogle()]);
    },
  };
}
