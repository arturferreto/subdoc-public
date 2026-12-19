import fs from 'node:fs';
import path from 'node:path';

import type { ConfigContext, ExpoConfig } from 'expo/config';

export type AppVariant = 'development' | 'preview' | 'production';

type Platform = 'android' | 'ios';

const APP_ID = 'com.arturferreto.subdoc';
const APP_NAME = 'Substituições Docentes';

export function appIdFor(variant: AppVariant): string {
  if (variant === 'development') return `${APP_ID}.dev`;
  if (variant === 'preview') return `${APP_ID}.preview`;
  return APP_ID;
}

export function appNameFor(variant: AppVariant): string {
  if (variant === 'development') return `${APP_NAME} (dev)`;
  if (variant === 'preview') return `${APP_NAME} (preview)`;
  return APP_NAME;
}

const FIREBASE_FILES: Record<Platform, { envName: string; localName: string }> = {
  android: { envName: 'GOOGLE_SERVICES_JSON', localName: 'google-services.json' },
  ios: { envName: 'GOOGLE_SERVICE_INFO_PLIST', localName: 'GoogleService-Info.plist' },
};

export interface BuildEnv {
  APP_VARIANT?: string;
  EXPO_PUBLIC_API_URL?: string;
  GOOGLE_SERVICES_JSON?: string;
  GOOGLE_SERVICE_INFO_PLIST?: string;
  EAS_BUILD?: string;
  EAS_BUILD_PLATFORM?: string;
  ALLOW_INCOMPLETE_PRODUCTION_BUILD?: string;
}

export interface BuildSettings {
  variant: AppVariant;
  diagnosticsEnabled: boolean;
  firebaseFiles: Partial<Record<Platform, string>>;
  firebasePluginsEnabled: boolean;
  warnings: string[];
}

export function resolveVariant(value: string | undefined): AppVariant {
  if (value === 'development' || value === 'preview') {
    return value;
  }
  return 'production';
}

function isHttpsUrl(value: string | undefined): boolean {
  if (!value?.trim()) {
    return false;
  }
  try {
    return new URL(value.trim()).protocol === 'https:';
  } catch {
    return false;
  }
}

export function resolveBuildSettings(
  env: BuildEnv,
  localFileExists: (name: string) => boolean,
): BuildSettings {
  const variant = resolveVariant(env.APP_VARIANT);
  const targetPlatform: Platform | undefined =
    env.EAS_BUILD_PLATFORM === 'android' || env.EAS_BUILD_PLATFORM === 'ios'
      ? env.EAS_BUILD_PLATFORM
      : undefined;

  const firebaseFiles: Partial<Record<Platform, string>> = {};
  for (const platform of ['android', 'ios'] as const) {
    const { envName, localName } = FIREBASE_FILES[platform];
    const fromEnv = env[envName as keyof BuildEnv];
    if (fromEnv) {
      firebaseFiles[platform] = fromEnv;
    } else if (localFileExists(localName)) {
      firebaseFiles[platform] = `./${localName}`;
    }
  }

  const firebasePluginsEnabled = targetPlatform
    ? Boolean(firebaseFiles[targetPlatform])
    : Boolean(firebaseFiles.android ?? firebaseFiles.ios);

  const problems: string[] = [];
  const warnings: string[] = [];
  if (variant === 'production') {
    const platforms: Platform[] = targetPlatform ? [targetPlatform] : ['android', 'ios'];
    const missingFirebase = platforms
      .filter((platform) => !firebaseFiles[platform])
      .map(
        (platform) =>
          `missing ${FIREBASE_FILES[platform].localName} (${FIREBASE_FILES[platform].envName})`,
      );
    if (env.EAS_BUILD === 'true') {
      problems.push(...missingFirebase);
    } else if (missingFirebase.length > 0) {
      warnings.push(
        `Production config without Firebase outside the EAS builder: ${missingFirebase.join('; ')}.`,
      );
    }
    if (!isHttpsUrl(env.EXPO_PUBLIC_API_URL)) {
      problems.push('EXPO_PUBLIC_API_URL is missing or not https://');
    }
  }

  if (problems.length > 0) {
    if (env.ALLOW_INCOMPLETE_PRODUCTION_BUILD !== '1') {
      throw new Error(
        `[app.config] Incomplete production build: ${problems.join('; ')}. ` +
          'Set APP_VARIANT=development for local work, or ALLOW_INCOMPLETE_PRODUCTION_BUILD=1 ' +
          'to ship without them on purpose (only before the Firebase projects exist).',
      );
    }
    warnings.push(
      `Incomplete production build allowed by ALLOW_INCOMPLETE_PRODUCTION_BUILD: ${problems.join('; ')}.`,
    );
  }
  if (!firebasePluginsEnabled) {
    warnings.push('Firebase config file not found: building without Firebase native setup.');
  }

  return {
    variant,
    diagnosticsEnabled: variant !== 'production',
    firebaseFiles,
    firebasePluginsEnabled,
    warnings,
  };
}

export interface BrandSettings {
  images: string;
  adaptiveIconBackground: string;
  splashBackground: string;
}

const NEUTRAL_BRAND: BrandSettings = {
  images: './assets/images',
  adaptiveIconBackground: '#1B6E2B',
  splashBackground: '#FFFFFF',
};

export function resolveBrand(brand: { json: string | null } | null): BrandSettings {
  if (!brand) return NEUTRAL_BRAND;
  const colors =
    (brand.json ? (JSON.parse(brand.json) as Record<string, unknown> | null) : null) ?? {};
  const color = (key: 'adaptiveIconBackground' | 'splashBackground') => {
    const value = colors[key] ?? NEUTRAL_BRAND[key];
    if (typeof value !== 'string' || !/^#[0-9A-Fa-f]{6}$/.test(value)) {
      throw new Error(`[app.config] brand/brand.json: ${key} must be a #RRGGBB color`);
    }
    return value;
  };
  return {
    images: './brand',
    adaptiveIconBackground: color('adaptiveIconBackground'),
    splashBackground: color('splashBackground'),
  };
}

export function brandFiles(dir = path.join(__dirname, 'brand')): { json: string | null } | null {
  if (!fs.existsSync(path.join(dir, 'index.ts'))) return null;
  const json = path.join(dir, 'brand.json');
  return { json: fs.existsSync(json) ? fs.readFileSync(json, 'utf8') : null };
}

export default ({ config }: ConfigContext): ExpoConfig => {
  const settings = resolveBuildSettings(process.env as BuildEnv, (name) =>
    fs.existsSync(path.join(__dirname, name)),
  );
  const brand = resolveBrand(brandFiles());
  for (const warning of settings.warnings) {
    console.warn(`[app.config] ${warning}`);
  }

  const firebasePlugins: ExpoConfig['plugins'] = settings.firebasePluginsEnabled
    ? [
        '@react-native-firebase/app',
        '@react-native-firebase/auth',
        '@react-native-firebase/messaging',
        '@react-native-google-signin/google-signin',
      ]
    : [];
  const { android: androidFirebaseFile, ios: iosFirebaseFile } = settings.firebaseFiles;

  return {
    ...config,
    name: appNameFor(settings.variant),
    slug: 'subdoc',
    scheme: 'subdoc',
    version: '1.1.0',
    orientation: 'portrait',
    icon: `${brand.images}/icon.png`,
    userInterfaceStyle: 'light',
    backgroundColor: '#F4F7F5',
    ios: {
      bundleIdentifier: appIdFor(settings.variant),
      supportsTablet: false,
      ...(iosFirebaseFile ? { googleServicesFile: iosFirebaseFile } : {}),
      infoPlist: {
        ITSAppUsesNonExemptEncryption: false,
      },
    },
    android: {
      package: appIdFor(settings.variant),
      adaptiveIcon: {
        foregroundImage: `${brand.images}/adaptive-icon-foreground.png`,
        monochromeImage: `${brand.images}/adaptive-icon-monochrome.png`,
        backgroundColor: brand.adaptiveIconBackground,
      },
      predictiveBackGestureEnabled: false,
      allowBackup: false,
      blockedPermissions: ['android.permission.SYSTEM_ALERT_WINDOW'],
      ...(androidFirebaseFile ? { googleServicesFile: androidFirebaseFile } : {}),
    },
    plugins: [
      'expo-router',
      'expo-font',
      [
        'expo-splash-screen',
        {
          image: `${brand.images}/splash-icon.png`,
          imageWidth: 192,
          resizeMode: 'contain',
          backgroundColor: brand.splashBackground,
        },
      ],
      [
        'expo-build-properties',
        {
          ios: { useFrameworks: 'dynamic' },
        },
      ],
      ...firebasePlugins,
      'expo-secure-store',
      './plugins/with-notification-channel',
    ],
    experiments: {
      typedRoutes: true,
    },
    extra: {
      ...config.extra,
      appVariant: settings.variant,
      diagnosticsEnabled: settings.diagnosticsEnabled,
      firebase: {
        android: Boolean(androidFirebaseFile),
        ios: Boolean(iosFirebaseFile),
      },
    },
  };
};
