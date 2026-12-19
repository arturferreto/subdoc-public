import {
  GoogleSignin,
  isCancelledResponse,
  isErrorWithCode,
  statusCodes,
} from '@react-native-google-signin/google-signin';

export type GoogleSignInFailure = 'cancelled' | 'in-progress' | 'play-services' | 'failed';

export class GoogleSignInError extends Error {
  constructor(
    readonly reason: GoogleSignInFailure,
    cause?: unknown,
  ) {
    super(`Google Sign-In failed: ${reason}`, { cause });
    this.name = 'GoogleSignInError';
  }
}

export interface GoogleSignInOptions {
  webClientId: string;
}

export function configureGoogleSignIn(options: GoogleSignInOptions): void {
  GoogleSignin.configure({ webClientId: options.webClientId });
}

export async function signInWithGoogle(): Promise<string> {
  try {
    await GoogleSignin.hasPlayServices({ showPlayServicesUpdateDialog: true });
    const response = await GoogleSignin.signIn();
    if (isCancelledResponse(response)) {
      throw new GoogleSignInError('cancelled');
    }
    const idToken = response.data.idToken;
    if (!idToken) {
      throw new GoogleSignInError('failed');
    }
    return idToken;
  } catch (error) {
    if (error instanceof GoogleSignInError) {
      throw error;
    }
    if (isErrorWithCode(error)) {
      if (error.code === statusCodes.SIGN_IN_CANCELLED) {
        throw new GoogleSignInError('cancelled', error);
      }
      if (error.code === statusCodes.IN_PROGRESS) {
        throw new GoogleSignInError('in-progress', error);
      }
      if (error.code === statusCodes.PLAY_SERVICES_NOT_AVAILABLE) {
        throw new GoogleSignInError('play-services', error);
      }
    }
    throw new GoogleSignInError('failed', error);
  }
}

export async function signOutOfGoogle(): Promise<void> {
  try {
    await GoogleSignin.signOut();
  } catch {}
}
