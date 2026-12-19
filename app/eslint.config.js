const { defineConfig, globalIgnores } = require('eslint/config');
const expoConfig = require('eslint-config-expo/flat');
const eslintPluginPrettierRecommended = require('eslint-plugin-prettier/recommended');
const globals = require('globals');

const firebaseSdkMessage = 'Only src/firebase may import the Firebase SDKs.';

const firebaseSdkPaths = [{ name: 'firebase', message: firebaseSdkMessage }];

const nativeFirebase = {
  group: ['@react-native-firebase/*', 'firebase/*'],
  message: firebaseSdkMessage,
};

const firebaseLayer = {
  group: ['@/firebase', '@/firebase/**', '**/firebase', '**/firebase/**'],
  message: 'Only data/ and services/ may use src/firebase.',
};

const outerLayers = {
  group: [
    '@/app',
    '@/app/**',
    '@/presentation',
    '@/presentation/**',
    '@/data',
    '@/data/**',
    '@/services',
    '@/services/**',
    '**/app',
    '**/presentation',
    '**/presentation/**',
    '**/data',
    '**/data/**',
    '**/services',
    '**/services/**',
  ],
  message: 'domain/ must not depend on outer layers.',
};

const frameworks = {
  group: ['react', 'react/**', 'react-native', 'react-native/**', 'expo', 'expo-*', 'expo/**'],
  message: 'domain/ must not depend on React or Expo.',
};

module.exports = defineConfig([
  globalIgnores([
    'dist/*',
    'coverage/*',
    'android/*',
    'ios/*',
    'src/data/api/schema.gen.ts',
    'brand/*',
  ]),
  expoConfig,
  eslintPluginPrettierRecommended,
  {
    settings: {
      'import/resolver': {
        typescript: { project: './tsconfig.json' },
        node: true,
      },
    },
    rules: {
      '@typescript-eslint/no-redeclare': 'off',
      'no-restricted-imports': ['error', { paths: firebaseSdkPaths, patterns: [nativeFirebase] }],
      'import/no-restricted-paths': [
        'error',
        {
          zones: [
            {
              target: './src/domain',
              from: [
                './src/app',
                './src/presentation',
                './src/data',
                './src/services',
                './src/firebase',
              ],
              message: 'domain/ must not depend on outer layers.',
            },
            {
              target: ['./src/app', './src/presentation'],
              from: './src/firebase',
              message: 'Only data/ and services/ may use src/firebase.',
            },
          ],
        },
      ],
    },
  },
  {
    files: ['src/app/**', 'src/presentation/**'],
    rules: {
      'no-restricted-imports': [
        'error',
        { paths: firebaseSdkPaths, patterns: [nativeFirebase, firebaseLayer] },
      ],
    },
  },
  {
    files: ['src/domain/**'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          paths: firebaseSdkPaths,
          patterns: [nativeFirebase, firebaseLayer, outerLayers, frameworks],
        },
      ],
    },
  },
  {
    files: ['src/firebase/**'],
    rules: { 'no-restricted-imports': 'off' },
  },
  {
    files: ['src/__tests__/brand.test.ts'],
    rules: { '@typescript-eslint/no-require-imports': 'off' },
  },
  {
    files: ['src/presentation/screens/timetable/timetable-routes.tsx'],
    rules: { 'react-hooks/exhaustive-deps': 'off' },
  },
  {
    files: ['*.config.js', 'jest.setup.ts'],
    languageOptions: { globals: globals.node },
  },
]);
