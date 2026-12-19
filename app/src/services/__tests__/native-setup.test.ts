import { GoogleSignin } from '@react-native-google-signin/google-signin';

import type { AppConfig } from '../config';
import { setUpNativeServices } from '../native-setup';

jest.mock('@react-native-google-signin/google-signin', () => ({
  GoogleSignin: { configure: jest.fn() },
}));
jest.mock('@/firebase', () => ({
  ...jest.requireActual('@/firebase/google-sign-in'),
  connectAuthToEmulator: jest.fn(),
  connectFirestoreToEmulator: jest.fn(),
}));

const config: AppConfig = {
  apiUrl: 'https://api.example',
  allowedEmailDomain: 'school.example',
  appVariant: 'production',
  appVersion: '1.0.0',
  diagnosticsEnabled: false,
  firebaseEnabled: true,
  firebaseEmulatorHost: null,
  googleWebClientId: 'web-client-id',
  campusName: null,
  institutionName: null,
  termsContact: null,
  apkDownloadUrl: null,
};

describe('setUpNativeServices', () => {
  it('shows every Google account in the picker, even with a domain configured (O-13)', () => {
    setUpNativeServices(config);

    expect(GoogleSignin.configure).toHaveBeenCalledWith({ webClientId: 'web-client-id' });
  });
});
