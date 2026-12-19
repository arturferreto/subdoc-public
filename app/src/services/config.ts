import Constants from 'expo-constants';
import { Platform } from 'react-native';

export type AppVariant = 'development' | 'preview' | 'production';

export interface AppConfig {
  apiUrl: string | null;
  allowedEmailDomain: string | null;
  appVariant: AppVariant;
  appVersion: string;
  diagnosticsEnabled: boolean;
  firebaseEnabled: boolean;
  firebaseEmulatorHost: string | null;
  googleWebClientId: string | null;
  campusName: string | null;
  institutionName: string | null;
  termsContact: string | null;
  apkDownloadUrl: string | null;
}

interface Extra {
  appVariant?: AppVariant;
  diagnosticsEnabled?: boolean;
  firebase?: { android?: boolean; ios?: boolean };
}

function normalizeUrl(value: string | undefined): string | null {
  const trimmed = value?.trim();
  return trimmed ? trimmed.replace(/\/+$/, '') : null;
}

function optional(value: string | undefined): string | null {
  return value?.trim() || null;
}

function readConfig(): AppConfig {
  const extra = (Constants.expoConfig?.extra ?? {}) as Extra;
  const appVariant = extra.appVariant ?? 'production';
  return {
    apiUrl: normalizeUrl(process.env.EXPO_PUBLIC_API_URL),
    allowedEmailDomain: optional(process.env.EXPO_PUBLIC_ALLOWED_EMAIL_DOMAIN),
    appVariant,
    appVersion: Constants.expoConfig?.version ?? '0.0.0',
    diagnosticsEnabled: extra.diagnosticsEnabled ?? false,
    firebaseEnabled:
      Platform.OS === 'android' || Platform.OS === 'ios'
        ? (extra.firebase?.[Platform.OS] ?? false)
        : false,
    firebaseEmulatorHost:
      appVariant === 'production' ? null : optional(process.env.EXPO_PUBLIC_FIREBASE_EMULATOR_HOST),
    googleWebClientId: optional(process.env.EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID),
    campusName: optional(process.env.EXPO_PUBLIC_CAMPUS_NAME),
    institutionName: optional(process.env.EXPO_PUBLIC_INSTITUTION_NAME),
    termsContact: optional(process.env.EXPO_PUBLIC_TERMS_CONTACT),
    apkDownloadUrl: normalizeUrl(process.env.EXPO_PUBLIC_APK_DOWNLOAD_URL),
  };
}

export const appConfig: AppConfig = readConfig();
