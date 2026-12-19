import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

import appConfig, {
  appIdFor,
  appNameFor,
  brandFiles,
  resolveBrand,
  resolveBuildSettings,
  resolveVariant,
  type BuildEnv,
} from '../../app.config';

const noLocalFiles = () => false;

const completeProduction: BuildEnv = {
  APP_VARIANT: 'production',
  EXPO_PUBLIC_API_URL: 'https://api.example.test',
  GOOGLE_SERVICES_JSON: '/runner/google-services.json',
  GOOGLE_SERVICE_INFO_PLIST: '/runner/GoogleService-Info.plist',
};

describe('resolveVariant', () => {
  it('defaults to production when APP_VARIANT is missing or unknown', () => {
    expect(resolveVariant(undefined)).toBe('production');
    expect(resolveVariant('staging')).toBe('production');
  });

  it('keeps development and preview', () => {
    expect(resolveVariant('development')).toBe('development');
    expect(resolveVariant('preview')).toBe('preview');
  });
});

describe('resolveBuildSettings', () => {
  it('turns diagnostics off in production and on in development and preview', () => {
    expect(resolveBuildSettings(completeProduction, noLocalFiles).diagnosticsEnabled).toBe(false);
    expect(
      resolveBuildSettings({ APP_VARIANT: 'development' }, noLocalFiles).diagnosticsEnabled,
    ).toBe(true);
    expect(resolveBuildSettings({ APP_VARIANT: 'preview' }, noLocalFiles).diagnosticsEnabled).toBe(
      true,
    );
  });

  it('accepts a complete production build', () => {
    const settings = resolveBuildSettings(completeProduction, noLocalFiles);

    expect(settings.firebasePluginsEnabled).toBe(true);
    expect(settings.warnings).toEqual([]);
  });

  it('fails a production build on the EAS builder without the Firebase file of its platform', () => {
    expect(() =>
      resolveBuildSettings(
        {
          ...completeProduction,
          GOOGLE_SERVICES_JSON: undefined,
          EAS_BUILD: 'true',
          EAS_BUILD_PLATFORM: 'android',
        },
        noLocalFiles,
      ),
    ).toThrow(/google-services\.json/);
  });

  it('only warns about Firebase when the config is resolved outside the EAS builder', () => {
    const settings = resolveBuildSettings(
      { APP_VARIANT: 'production', EXPO_PUBLIC_API_URL: 'https://api.example.test' },
      noLocalFiles,
    );

    expect(settings.variant).toBe('production');
    expect(settings.firebasePluginsEnabled).toBe(false);
    expect(settings.warnings.join(' ')).toMatch(/outside the EAS builder/);
  });

  it('still requires an https API URL outside the EAS builder', () => {
    expect(() =>
      resolveBuildSettings(
        { APP_VARIANT: 'production', EXPO_PUBLIC_API_URL: 'http://api.example.test' },
        noLocalFiles,
      ),
    ).toThrow(/EXPO_PUBLIC_API_URL/);
  });

  it('only checks the platform being built on EAS', () => {
    const settings = resolveBuildSettings(
      {
        ...completeProduction,
        GOOGLE_SERVICE_INFO_PLIST: undefined,
        EAS_BUILD: 'true',
        EAS_BUILD_PLATFORM: 'android',
      },
      noLocalFiles,
    );

    expect(settings.firebasePluginsEnabled).toBe(true);
    expect(settings.firebaseFiles).toEqual({ android: '/runner/google-services.json' });
  });

  it('fails a production build without an https API URL', () => {
    expect(() =>
      resolveBuildSettings({ ...completeProduction, EXPO_PUBLIC_API_URL: undefined }, noLocalFiles),
    ).toThrow(/EXPO_PUBLIC_API_URL/);
    expect(() =>
      resolveBuildSettings(
        { ...completeProduction, EAS_BUILD: 'true', EXPO_PUBLIC_API_URL: undefined },
        noLocalFiles,
      ),
    ).toThrow(/EXPO_PUBLIC_API_URL/);
    expect(() =>
      resolveBuildSettings(
        { ...completeProduction, EXPO_PUBLIC_API_URL: 'http://api.example.test' },
        noLocalFiles,
      ),
    ).toThrow(/EXPO_PUBLIC_API_URL/);
  });

  it('fails when APP_VARIANT is missing and nothing is configured', () => {
    expect(() => resolveBuildSettings({}, noLocalFiles)).toThrow(/Incomplete production build/);
  });

  it('allows an incomplete production build only with the explicit release flag', () => {
    const settings = resolveBuildSettings(
      { APP_VARIANT: 'production', ALLOW_INCOMPLETE_PRODUCTION_BUILD: '1' },
      noLocalFiles,
    );

    expect(settings.variant).toBe('production');
    expect(settings.diagnosticsEnabled).toBe(false);
    expect(settings.firebasePluginsEnabled).toBe(false);
    expect(settings.warnings.join(' ')).toMatch(/ALLOW_INCOMPLETE_PRODUCTION_BUILD/);

    expect(() =>
      resolveBuildSettings(
        { APP_VARIANT: 'production', ALLOW_INCOMPLETE_PRODUCTION_BUILD: 'true' },
        noLocalFiles,
      ),
    ).toThrow();
  });

  it('enables the Firebase plugins per platform', () => {
    const androidOnly = { APP_VARIANT: 'development', GOOGLE_SERVICES_JSON: '/g.json' };

    expect(
      resolveBuildSettings({ ...androidOnly, EAS_BUILD_PLATFORM: 'android' }, noLocalFiles)
        .firebasePluginsEnabled,
    ).toBe(true);
    expect(
      resolveBuildSettings({ ...androidOnly, EAS_BUILD_PLATFORM: 'ios' }, noLocalFiles)
        .firebasePluginsEnabled,
    ).toBe(false);
  });

  it('uses the local Firebase files when no EAS variable is set', () => {
    const settings = resolveBuildSettings(
      { APP_VARIANT: 'development' },
      (name) => name === 'google-services.json',
    );

    expect(settings.firebaseFiles).toEqual({ android: './google-services.json' });
    expect(settings.firebasePluginsEnabled).toBe(true);
  });
});

describe('resolveBrand (V-07)', () => {
  it('keeps the neutral icon and splash without the brand folder', () => {
    expect(resolveBrand(null)).toEqual({
      images: './assets/images',
      adaptiveIconBackground: '#1B6E2B',
      splashBackground: '#FFFFFF',
    });
  });

  it("takes the brand's images, with the neutral colors when brand.json sets none", () => {
    expect(resolveBrand({ json: null })).toEqual({
      images: './brand',
      adaptiveIconBackground: '#1B6E2B',
      splashBackground: '#FFFFFF',
    });
  });

  it("takes the colors of the brand's brand.json", () => {
    const json = JSON.stringify({ adaptiveIconBackground: '#FFFFFF', splashBackground: '#F4F7F5' });

    expect(resolveBrand({ json })).toEqual({
      images: './brand',
      adaptiveIconBackground: '#FFFFFF',
      splashBackground: '#F4F7F5',
    });
  });

  it('keeps the neutral colors when brand.json holds null', () => {
    expect(resolveBrand({ json: 'null' }).adaptiveIconBackground).toBe('#1B6E2B');
  });

  it('stays neutral until the script has written brand/index.ts, its last file', () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'brand-config-'));
    fs.writeFileSync(path.join(dir, 'brand.json'), '{"logoLabel":"Campus Teste"}');

    expect(brandFiles(dir)).toBeNull();

    fs.writeFileSync(path.join(dir, 'index.ts'), '');
    expect(brandFiles(dir)).toEqual({ json: '{"logoLabel":"Campus Teste"}' });
  });

  it('refuses a color that is not #RRGGBB, naming it', () => {
    expect(() => resolveBrand({ json: JSON.stringify({ splashBackground: 'green' }) })).toThrow(
      /splashBackground must be a #RRGGBB color/,
    );
  });
});

describe('appIdFor and appNameFor', () => {
  it('keeps the delivered package and name for production', () => {
    expect(appIdFor('production')).toBe('com.arturferreto.subdoc');
    expect(appNameFor('production')).toBe('Substituições Docentes');
  });

  it('gives dev and preview their own package so they install side by side', () => {
    expect(appIdFor('development')).toBe('com.arturferreto.subdoc.dev');
    expect(appIdFor('preview')).toBe('com.arturferreto.subdoc.preview');
    expect(appNameFor('development')).toBe('Substituições Docentes (dev)');
    expect(appNameFor('preview')).toBe('Substituições Docentes (preview)');
  });
});

describe('the Expo config', () => {
  const previous = process.env.APP_VARIANT;
  afterEach(() => {
    if (previous === undefined) delete process.env.APP_VARIANT;
    else process.env.APP_VARIANT = previous;
  });

  it('keeps the app data out of the automatic Android backup (S-1)', () => {
    process.env.APP_VARIANT = 'development';

    const config = appConfig({ config: {} } as Parameters<typeof appConfig>[0]);

    expect(config.android?.allowBackup).toBe(false);
  });

  it('removes the overlay permission of the Expo template from the manifest (V-09)', () => {
    process.env.APP_VARIANT = 'development';

    const config = appConfig({ config: {} } as Parameters<typeof appConfig>[0]);

    expect(config.android?.blockedPermissions).toEqual(['android.permission.SYSTEM_ALERT_WINDOW']);
  });
});
