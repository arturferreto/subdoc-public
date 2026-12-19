import {
  connectAuthEmulator,
  getAuth,
  getIdToken,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithCredential,
  signOut,
  type User,
} from '@react-native-firebase/auth';

export interface AuthUser {
  uid: string;
  email: string | null;
}

function toAuthUser(user: User): AuthUser {
  return { uid: user.uid, email: user.email };
}

export function connectAuthToEmulator(host: string, port = 9099): void {
  connectAuthEmulator(getAuth(), `http://${host}:${port}`);
}

export function subscribeToAuthUser(listener: (user: AuthUser | null) => void): () => void {
  return onAuthStateChanged(getAuth(), (user) => listener(user ? toAuthUser(user) : null));
}

export async function signInWithGoogleIdToken(idToken: string): Promise<AuthUser> {
  const credential = GoogleAuthProvider.credential(idToken);
  const result = await signInWithCredential(getAuth(), credential);
  return toAuthUser(result.user);
}

export async function getCurrentIdToken(forceRefresh = false): Promise<string | null> {
  const user = getAuth().currentUser;
  return user ? getIdToken(user, forceRefresh) : null;
}

export async function signOutOfFirebase(): Promise<void> {
  if (getAuth().currentUser) {
    await signOut(getAuth());
  }
}

export async function signInWithEmulatorGoogleAccount(email: string): Promise<AuthUser> {
  const normalized = email.trim().toLowerCase();
  const fakeIdToken = JSON.stringify({
    sub: `emulator-${normalized}`,
    email: normalized,
    email_verified: true,
  });
  return signInWithGoogleIdToken(fakeIdToken);
}
