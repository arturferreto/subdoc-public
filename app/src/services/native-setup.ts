import {
  configureGoogleSignIn,
  connectAuthToEmulator,
  connectFirestoreToEmulator,
} from '@/firebase';

import type { AppConfig } from './config';

let done = false;

export function setUpNativeServices(config: AppConfig): void {
  if (done || !config.firebaseEnabled) {
    return;
  }
  done = true;
  if (config.firebaseEmulatorHost) {
    connectAuthToEmulator(config.firebaseEmulatorHost);
    connectFirestoreToEmulator(config.firebaseEmulatorHost);
  }
  if (config.googleWebClientId) {
    configureGoogleSignIn({ webClientId: config.googleWebClientId });
  }
}
