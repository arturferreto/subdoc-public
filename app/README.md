# App

React Native app built with Expo (SDK 57, development build, New Architecture), TypeScript in strict mode and Expo Router.

**Delivery:** an Android APK installed directly on the phone. The app is not published to Google Play or the App Store, and **iOS is not part of the delivery**: the iOS settings in `app.config.ts` are kept only so the project still configures for iOS, and they are not built or tested.

## Prerequisites

- Node 24 LTS and npm
- Android Studio (SDK + emulator) or an Android phone with USB debugging, for local native builds
- `eas-cli` for cloud builds (`npm i -g eas-cli`)

## Getting started

```sh
cd app
npm ci
cp .env.example .env.local      # sets APP_VARIANT=development; edit the values
npm run android                 # builds and installs the dev client (expo run:android)
npm start                       # starts Metro for an installed dev client
```

Expo Go is not supported: the app uses native modules (React Native Firebase, Google Sign-In).

Without `APP_VARIANT` the config resolves to a **production** build, which fails unless Firebase and an https API URL are configured (see [Production build guard](#production-build-guard)). Keep `APP_VARIANT=development` in `.env.local` for local work; the Expo CLI loads it when it evaluates `app.config.ts`.

The app targets phones only (`ios.supportsTablet: false`); tablet layouts are not part of the delivery.

## Scripts

| Script                                    | What it does                                                                                 |
| ----------------------------------------- | -------------------------------------------------------------------------------------------- |
| `npm start`                               | Metro for the development build                                                              |
| `npm run android` / `npm run ios`         | Local native build and run                                                                   |
| `npm run typecheck`                       | `tsc --noEmit`                                                                               |
| `npm run lint`                            | ESLint (Expo flat config + Prettier), no warnings allowed                                    |
| `npm run format` / `npm run format:check` | Prettier                                                                                     |
| `npm test`                                | Jest + React Native Testing Library                                                          |
| `npm run gen:api`                         | Regenerates `src/data/api/schema.gen.ts`, without comments, from `../contracts/openapi.yaml` |
| `npm run doctor`                          | `expo-doctor`                                                                                |

CI (`.github/workflows/app.yml`) runs the type check, lint, format check and tests, and fails if `schema.gen.ts` is out of date with the contract. **Whoever changes `contracts/openapi.yaml` runs `npm run gen:api` and commits the result.**

### Dependency audit

On 2026-10-16, `npm audit` listed 70 findings. All of them are transitive dependencies of the build tools (Metro, Babel, the Expo CLI, Jest and the like) or of the Firebase web SDK (`@grpc/grpc-js` through `@firebase/firestore`), which the app does not load: it uses the native Firestore module. None of that code ships in the app or runs on the phone.

- Do not run `npm audit fix --force`: it moves those tools to versions outside Expo SDK 57 and breaks the build.
- Check a new finding by its path (`npm explain <package>`). If it reaches code that runs on the phone, upgrade through `npx expo install --fix` or the next SDK.

## Configuration

### Environment variables

| Variable                             | Purpose                                                                                              |
| ------------------------------------ | ---------------------------------------------------------------------------------------------------- |
| `EXPO_PUBLIC_API_URL`                | API base URL, no trailing slash                                                                      |
| `EXPO_PUBLIC_ALLOWED_EMAIL_DOMAIN`   | Teachers' e-mail domain, for the login hint, the AUTH-03 texts and the user form. Never hard-coded   |
| `EXPO_PUBLIC_CAMPUS_NAME`            | Campus name shown on the login and in AUTH-03. The repository never names the institution            |
| `EXPO_PUBLIC_INSTITUTION_NAME`       | Who answers for the data in the terms of use. Empty, the terms use a generic text                    |
| `EXPO_PUBLIC_TERMS_CONTACT`          | The channel for data requests in the terms of use. Empty, the terms use a generic text               |
| `EXPO_PUBLIC_FIREBASE_EMULATOR_HOST` | Emulator Suite host for development and preview builds; ignored in production                        |
| `EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID`   | OAuth web client ID of the Firebase project, for the real Google Sign-In                             |
| `EXPO_PUBLIC_APK_DOWNLOAD_URL`       | Page AUTH-06 opens to download a newer APK                                                           |
| `APP_VARIANT`                        | `development`, `preview` or `production`. Set by the EAS build profile; **defaults to `production`** |
| `ALLOW_INCOMPLETE_PRODUCTION_BUILD`  | `1` lets a production build go out without Firebase or an https API URL. Temporary, see below        |
| `GOOGLE_SERVICES_JSON`               | Path to `google-services.json` (EAS file variable)                                                   |
| `GOOGLE_SERVICE_INFO_PLIST`          | Path to `GoogleService-Info.plist` (EAS file variable)                                               |
| `BRAND_ASSETS_ARCHIVE_1`, `_2`…      | Parts of the `.tgz` with the institution's brand files (EAS secret file variables), see below        |
| `BRAND_ASSETS_ARCHIVE`               | The whole `.tgz`, for an archive small enough for one file variable; it wins over the parts          |
| `BRAND_ASSETS_DIR`                   | Local folder with the institution's brand files, for `npm run brand`                                 |

`EXPO_PUBLIC_*` values are inlined into the JavaScript bundle at build time: never put secrets in them. Locally they come from `.env.local`; on EAS, from the environment of the build profile:

```sh
eas env:set --environment development --name EXPO_PUBLIC_API_URL --value https://<dev-api> --visibility plaintext
# repeat the API URL for preview and production
eas env:set --environment production --name EXPO_PUBLIC_ALLOWED_EMAIL_DOMAIN --value <teachers-domain> --visibility plaintext
```

The API alone decides who signs in. The app never filters the Google account picker by domain (no `hostedDomain`), because the production API also allows a few e-mails outside the teachers' domain, one by one (the first ADMIN signs in with one).

`EXPO_PUBLIC_ALLOWED_EMAIL_DOMAIN` stays **unset in the `development` and `preview` environments**, where the API also accepts students: with a value, the login hint would name only that domain, and the user form would refuse any other domain before sending. Unset, the hint is generic and the user form leaves the domain to the API. In `production`, set it to the teachers' domain, so that AUTH-03 tells a student account from any other domain.

### Firebase native config files

`google-services.json` (Android) and `GoogleService-Info.plist` (iOS) are **never committed** (they are in `.gitignore`).

- **EAS builds:** upload each file as a _file_ environment variable with _secret_ visibility, in every environment that builds the app. On the build runner the variable holds the file path, and `app.config.ts` passes it to `android.googleServicesFile` / `ios.googleServicesFile`:

  ```sh
  eas env:set --environment production --name GOOGLE_SERVICES_JSON --type file --value ./google-services.json --visibility secret
  eas env:set --environment production --name GOOGLE_SERVICE_INFO_PLIST --type file --value ./GoogleService-Info.plist --visibility secret
  ```

  The same can be done in the expo.dev dashboard (Project → Environment variables → File).

- **Local builds:** download the files from the Firebase console of the `dev` project and place them in `app/`.
- **Without the files**, `app.config.ts` leaves out the React Native Firebase and Google Sign-In config plugins and logs a warning, so development and preview builds still work. The decision is per platform: on EAS it follows `EAS_BUILD_PLATFORM`, so an Android build only needs `google-services.json`; locally the plugins are applied when any file exists, and an iOS prebuild then also needs the plist. At runtime `appConfig.firebaseEnabled` reflects the current platform. A build without the files cannot sign in: sign-in, the live lists and push all go through Firebase.

Config plugins in use when the files exist: `@react-native-firebase/app`, `@react-native-firebase/auth`, `@react-native-firebase/messaging` and `@react-native-google-signin/google-signin` (it reads the client IDs from the Firebase files). `@react-native-firebase/firestore` ships no config plugin and needs none. On iOS, `expo-build-properties` sets `useFrameworks: "dynamic"`, as React Native Firebase requires.

Each variant has its own Android package (and iOS bundle identifier), so a dev client or a preview build installs **next to** the delivered app instead of replacing it:

| Variant       | Package                           | Launcher name                    |
| ------------- | --------------------------------- | -------------------------------- |
| `development` | `com.arturferreto.subdoc.dev`     | Substituições Docentes (dev)     |
| `preview`     | `com.arturferreto.subdoc.preview` | Substituições Docentes (preview) |
| `production`  | `com.arturferreto.subdoc`         | Substituições Docentes           |

**Firebase:** register one Android app per package. In the `dev` project, register `com.arturferreto.subdoc.dev` and `com.arturferreto.subdoc.preview` (and the production package too, if production builds point at `dev` while testing); in the `prod` project, register `com.arturferreto.subdoc`. The `google-services.json` downloaded after registering lists every app of the project, and the build picks the entry that matches its package. Google Sign-In also needs each package's SHA-1 signing fingerprint in Firebase (`eas credentials` shows it). Do not change the production package after the first APK is delivered: Android would treat it as a different app, and users would have to uninstall the old one.

### Institution brand

The institution's brand (V-07) is **never committed**: this repository is public, so its files stay outside it, and `app/brand/`, where builds get them, is in `.gitignore`. Without them (CI, forks, any build without the variable) the app keeps its own neutral icon, splash and symbol.

- **The files:**
  - `icon.png`, `adaptive-icon-foreground.png`, `adaptive-icon-monochrome.png` and `splash-icon.png`, the same sizes as their neutral twins in `assets/images/`;
  - `logo.png`, the signature for the login, "Verificando acesso" and Perfil, optionally with `logo@2x.png` and `logo@3x.png`;
  - `brand.json`, with `logoLabel` (what a screen reader says for the logo) and, optionally, `adaptiveIconBackground` and `splashBackground` (`#RRGGBB`; missing colors stay neutral).
- **EAS builds:** pack the folder and upload it as _file_ variables with _secret_ visibility, only in the environments that show the brand. EAS caps a secret file at 32 KiB (and a sensitive or plain one at 4 KiB), so the archive goes in parts of 24,000 bytes (32 KiB even if EAS counted them in base64), `BRAND_ASSETS_ARCHIVE_1`, `_2`…, which the script joins in numeric order. A gap fails it naming the missing part; a missing last part fails the extraction. A small archive may also go whole, as `BRAND_ASSETS_ARCHIVE`, which wins when both are set. Make the archive and its parts in a folder **outside the repository** (`*.tgz` and `*.tgz.*` are in `.gitignore` only as a safety net). EAS runs `scripts/brand.js` as `eas-build-pre-install`, so before `npm install` and `expo prebuild`, which reads the icon and the splash from `app.config.ts` (a post-install hook would run after prebuild). It copies the files into `app/brand/`; the build log shows `[brand] institution brand in app/brand/` before the Prebuild step:

  ```sh
  # in a folder outside the repository
  tar -czf brand.tgz -C <brand-folder> .
  split -b 24000 --numeric-suffixes=1 -a 1 brand.tgz brand.tgz.   # brand.tgz.1, brand.tgz.2…
  # then, from app/, one variable per part (_2, _3…)
  eas env:set --environment preview --name BRAND_ASSETS_ARCHIVE_1 --type file --value <that-folder>/brand.tgz.1 --visibility secret
  ```

- **Local builds:** `BRAND_ASSETS_DIR=<brand-folder> npm run brand`, then `npx expo start --clear`. `npm run brand` without the variable removes `app/brand/`. A brand that lacks a file fails the script, naming the file.
- **How the app picks it:** `app.config.ts` takes the icon, the adaptive icon and the splash from `app/brand/` when the script finished there (`app/brand/index.ts`, the last file it writes, exists). The JavaScript imports `@brand`, which `tsconfig.json` resolves to `app/brand/` (the module the script writes) and otherwise to `src/brand/neutral.ts`, the versioned neutral default. Jest always maps `@brand` to the neutral one, so tests do not depend on a local copy.

### Firebase Emulator Suite

Ports used by the repository (see `firebase/firebase.json`): Auth **9099**, Firestore **8085**, Emulator UI **4000**, local API **8080**. The emulators run as the demo project `demo-subdoc`.

The login works end to end against the emulators, without Google OAuth:

1. Copy `firebase-demo/google-services.demo.json` to `app/google-services.json`. It points the native SDK at the `demo-subdoc` project with fake keys (the emulators ignore them). Use the real file once the Firebase projects exist.
2. In `.env.local` (see [`docs/development.md`](../docs/development.md#the-variables-of-envlocal)): `APP_VARIANT=development`, `EXPO_PUBLIC_FIREBASE_EMULATOR_HOST=127.0.0.1` (or the computer's LAN IP on a physical phone), `EXPO_PUBLIC_API_URL` pointing at the local API and `EXPO_PUBLIC_ALLOWED_EMAIL_DOMAIN=school.example`.
3. Start the emulators, seed the test accounts and run the API (from the repository root):

   ```sh
   cd firebase && firebase emulators:start --only auth,firestore --project demo-subdoc
   node tools/emulator-seed/seed-identity.mjs   # admin@, teacher@ and inactive@school.example
   cd backend && FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 ./mvnw spring-boot:run
   ```

4. Build the dev client (`npm run android`) and use **Entrar no emulador** on the login: it signs in with a fake Google ID token that only the Auth emulator accepts, as a `google.com` account with a verified e-mail. Try `x@students.school.example` and `x@gmail.com` for the refused variants.

The emulator sign-in exists only in development and preview builds with `EXPO_PUBLIC_FIREBASE_EMULATOR_HOST` set; production builds never connect to the emulators.

## Builds (EAS)

The project is linked to EAS: its ID is in `app.json` (`expo.extra.eas.projectId`), and `app.config.ts` keeps `config.extra`, so the ID reaches EAS. The ID is not a secret. Run EAS commands with `APP_VARIANT` set (for example `$env:APP_VARIANT='preview'`): without it the config resolves as `production` and the guard below stops the command.

Every profile builds an **APK** with internal distribution: EAS gives a download page and a QR code for each build.

| Profile       | Output                                       | Use                                    |
| ------------- | -------------------------------------------- | -------------------------------------- |
| `development` | APK with the dev client                      | Daily development                      |
| `preview`     | APK, diagnostics on                          | Testers and the advisor before release |
| `production`  | Release APK, version code incremented by EAS | The delivered app                      |

### Building the APK

```sh
$env:APP_VARIANT='preview'; eas build --profile preview --platform android   # PowerShell
APP_VARIANT=preview eas build --profile preview --platform android           # bash
eas build --profile production --platform android
```

The build runs on EAS servers, so this machine needs neither Android Studio nor Docker. When it finishes, the CLI prints the build page; the APK can be downloaded there (or with `eas build:list`). In PowerShell, the eas-cli upgrade notice on stderr can make the command exit with 255 even when the build was created: trust the build link it prints.

**Local builds:** `eas build --local` runs the same build on your machine, but EAS supports it only on macOS and Linux (WSL works without official support) and it needs the Android SDK, the NDK and a JDK. It is not viable on the Windows development machine, so the cloud build is the supported path. With Android Studio installed, `npx expo run:android --variant release` is another local option, **for testing only**: it signs with the debug key of the generated project, not with the EAS keystore, so that APK cannot update the delivered one (or be updated by it) and must never be handed out.

### Installing the APK

1. Open the APK link on the Android phone and download the file. The link is the `https://expo.dev/artifacts/eas/….apk` of the build; the build page and its QR code also work for members of the EAS project. Alternatively, copy the file to the phone, or run `adb install -r <file>.apk` from a computer with USB debugging on: `-r` updates the installed app and keeps its data, and it works when the phone refuses the file from the browser.
2. Allow the browser or file manager to install unknown apps when Android asks (Settings → Apps → Special access → Install unknown apps).
3. Open the APK and install it. A newer build of the same variant installs over the previous one: it is signed with the same EAS-managed key, and its version code is the same (preview) or higher (production, which EAS increments). Uninstalling first would erase the app data.

Signing: EAS keeps one Android keystore per package. The preview one was created by its first build. The production one is created before the first production build with `eas credentials -p android` (profile `production`, set up a new keystore); the CLI reads the production config for that, so set the production `EXPO_PUBLIC_API_URL` first, or `ALLOW_INCOMPLETE_PRODUCTION_BUILD=1` for that one command. Its SHA-1 goes to the Android app of the Firebase `prod` project, for Google Sign-In; `eas credentials` shows the SHA-1 and SHA-256 of each keystore. Do not delete a keystore: an APK signed with a different key cannot update an installed app.

**Back up the keystore** after the first production build: `eas credentials` → Android → production → _Download credentials_ saves the keystore and its passwords. Keep the file and the passwords outside the repository (for example, in a password manager). If the EAS project is lost, this backup is the only way to keep updating the installed app.

### Testing an APK

- **Which APK:** testers and the advisor get the **preview** APK. It uses the dev environment (its own API and data) and installs next to the delivered app. The **production** APK is the delivered app.
- **The link:** the team sends the APK link of the build. EAS expires it after some days; ask for a new one if it no longer opens.
- **Signing in:** **Entrar com Google**, with an account the environment accepts. In preview the API decides (in dev it accepts students and teachers); in production, the teachers' domain and the few e-mails the API allows one by one.
- **Notifications:** after the first sign-in the app asks to allow notifications (Android 13 and later show the system dialog). Push is the only way the app sends notices; there is no e-mail. With notifications off, Início shows "Notificações desativadas…" with **Ativar**, which opens the system settings.
- **Diagnóstico:** in preview, the Login and Profile screens open **Diagnóstico**, with the API and Firestore status and the server time. Check it first when nothing loads.
- **Without a connection:** the lists keep what was read last, and the actions that write stay disabled until the connection comes back.
- **Reporting a problem:** say the screen, what you did, what you expected and what happened, with a screenshot if you can.
  - **When a screen cannot load,** its error state usually shows a support code: `ERR-503-HEALTH` and the like when the app cannot start, `ERR-WEEK-…` on Início, `ERR-SUBSTITUTION-…` on a substitution, and `ERR-COURSES-…`, `ERR-USERS-…` and the like on the registers. Include the code.
  - **The other errors** show only a message: a failed action (saving, answering, cancelling), and the error states of Histórico, Notificações, the dashboard, export and import. Copy the message, and in preview open **Diagnóstico** to see whether the API and the database answer.

### Production build guard

A `production` build **fails** while evaluating `app.config.ts` when the Firebase config file of the platform being built is missing or `EXPO_PUBLIC_API_URL` is missing or not `https://`. This keeps an APK without login or API from reaching users.

- The API URL check applies everywhere.
- The Firebase check applies only on the EAS builder (`EAS_BUILD=true`). Secret file variables and `EAS_BUILD_PLATFORM` exist only there, so when the EAS CLI resolves the config on your machine, a missing Firebase file is just a warning.

The only exception is a production APK built before the Firebase projects exist. Allow it explicitly in the EAS `production` environment and remove the variable as soon as Firebase is configured:

```sh
eas env:set --environment production --name ALLOW_INCOMPLETE_PRODUCTION_BUILD --value 1 --visibility plaintext
# after GOOGLE_SERVICES_JSON and an https EXPO_PUBLIC_API_URL are set:
eas env:delete production --variable-name ALLOW_INCOMPLETE_PRODUCTION_BUILD
```

## Diagnostics screen

In `development` and `preview` builds, the Login and Profile screens open **Diagnóstico** (`/diagnostics`). It calls `GET {EXPO_PUBLIC_API_URL}/v1/health` and shows the API status, the Firestore status, the API version and the server time, with loading and error states. The route does not exist in `production` builds.

## Structure

Layers (see [`docs/architecture.md`](../docs/architecture.md)): `presentation → domain ← data`; `data` uses `services` and `firebase`.

```text
src/
├── app/            Expo Router routes (thin files that render presentation screens)
├── presentation/   screens, components, hooks (view-models), navigation guards, theme, i18n (pt-BR)
├── domain/         enums, models, time (Monday-to-Sunday week in America/Sao_Paulo), validation
├── data/           API client generated from the contract, Firestore schemas, repositories
├── services/       configuration, session, push, connectivity, files (share, pick) and local data
└── firebase/       the only place that imports @react-native-firebase/*
```

ESLint enforces the layers on the resolved file and on the import text, for aliases and relative paths alike: only `src/firebase` imports the Firebase SDKs, only `data/` and `services/` import `src/firebase`, and `src/domain` imports no React, Expo, Firebase or outer layer. `src/__tests__/eslint-layers.test.ts` lints probe imports through `scripts/lint-probe.cjs` so the rules cannot regress.

### Theme

`src/presentation/theme/tokens.ts` holds the design tokens: colors, spacing, text styles in Open Sans and elevations (`theme.color.text.primary`, `theme.space[4]`...). Components receive roles, never hex values.

### Assets

Icon, adaptive icon and splash were designed for the app (neutral brand, no institution brand); builds with the institution's brand files replace them (see "Institution brand"). Light theme only in v1.
