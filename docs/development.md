# Running in development

**English** | [Português](pt-BR/development.md)

Everything runs on your machine against the Firebase Emulator Suite. No Google Cloud account is needed, and nothing reaches a real project.

## Requirements

| Tool | Version | For |
| --- | --- | --- |
| Node | 24 LTS | App, emulators, scripts |
| JDK | 21, with `JAVA_HOME` pointing to it | API and emulators |
| Firebase CLI | `npm install --global firebase-tools` | Emulators (CI uses 15.33.0) |
| Android Studio, or a phone with USB debugging | Recent Android SDK | App |
| Git Bash, on Windows | — | The `.sh` scripts |

Maven is not needed (the repository has its wrapper), and neither is Docker.

With the Android emulator, the Firebase emulators, the API and Gradle open together, 16 GB of RAM is tight. A phone over USB saves about 3 GB.

## Ports

| Service | Port |
| --- | --- |
| API | 8080 |
| Firestore emulator | 8085 |
| Auth emulator | 9099 |
| Emulator UI | 4000 |

## First run

Use one terminal for each long-running process. Each step starts at the root of the repository.

### 1. Emulators

```bash
cd firebase
firebase emulators:start --only auth,firestore --project demo-subdoc
```

Any project id that starts with `demo-` exists only in the emulator.

### 2. Test data

From the repository root:

```bash
node tools/emulator-seed/seed-identity.mjs
node tools/emulator-seed/seed-academic.mjs
```

| User | Role |
| --- | --- |
| `admin@school.example` | ADMIN, with lessons |
| `teacher@school.example`, `teacher2@school.example` | TEACHER |
| `inactive@school.example` | Deactivated TEACHER |

The second script adds courses, classes, subjects, time slots, the timetable, the terms and the calendar. Its dates are in 2026. If you are past them, register new terms and calendar events in the app, as an ADMIN.

### 3. API

Git Bash, Linux or macOS:

```bash
cd backend
export FIRESTORE_EMULATOR_HOST=127.0.0.1:8085
export FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099
./mvnw spring-boot:run
```

PowerShell:

```powershell
cd backend
$env:FIRESTORE_EMULATOR_HOST = "127.0.0.1:8085"
$env:FIREBASE_AUTH_EMULATOR_HOST = "127.0.0.1:9099"
.\mvnw.cmd spring-boot:run
```

Check it with `curl -i http://localhost:8080/v1/health`, which answers 200 with `"firestore":"UP"`.

The default profile, `local`, accepts e-mails of `school.example`, refuses `students.school.example`, and only logs the pushes, since there is no emulator for them.

### 4. App

```bash
cd app
npm ci
cp .env.example .env.local
cp firebase-demo/google-services.demo.json google-services.json
npm run android
```

The demo `google-services.json` has fake keys and points to the emulator project. Git ignores both copied files.

`npm run android` builds and installs the development client, and takes several minutes the first time. After that, `npm start` is enough. Expo Go does not work, because the app uses native modules.

On the login, tap **Entrar no emulador** and use one of the e-mails above. It skips the Google screen, and exists only in development and preview builds that point to an emulator.

### The variables of `.env.local`

| Variable | Local value |
| --- | --- |
| `APP_VARIANT` | `development`. Without it, the build is a production one and stops for want of configuration |
| `EXPO_PUBLIC_API_URL` | `http://10.0.2.2:8080` on the Android emulator; the computer's LAN address, or `http://127.0.0.1:8080` with `adb reverse`, on a phone |
| `EXPO_PUBLIC_FIREBASE_EMULATOR_HOST` | `127.0.0.1` on the Android emulator; the computer's LAN address on a phone |
| `EXPO_PUBLIC_ALLOWED_EMAIL_DOMAIN` | `school.example` |
| `EXPO_PUBLIC_CAMPUS_NAME` | Any name, or empty to hide the line |
| `EXPO_PUBLIC_INSTITUTION_NAME`, `EXPO_PUBLIC_TERMS_CONTACT` | Empty: the terms use a generic text |
| `EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID` | Empty: only the real Google login needs it |
| `EXPO_PUBLIC_APK_DOWNLOAD_URL` | Empty |

`EXPO_PUBLIC_*` values end up inside the app, so they must never hold a secret. The complete list, with the build variables, is in [`app/README.md`](../app/README.md#environment-variables).

### On a phone over USB

```bash
adb reverse tcp:8080 tcp:8080
adb reverse tcp:8085 tcp:8085
adb reverse tcp:9099 tcp:9099
```

With it, the phone reaches the computer as `127.0.0.1`. React Native Firebase swaps `127.0.0.1` for `10.0.2.2`, which exists only on the Android emulator, so create `app/firebase.json` **before** building (git ignores it):

```json
{ "react-native": { "android_bypass_emulator_url_remap": true } }
```

## Tests

| What | Where | Command |
| --- | --- | --- |
| API, unit | `backend/` | `./mvnw test` |
| API, complete (format, unit, integration, coverage) | `firebase/` | `firebase emulators:exec --only auth,firestore --project demo-subdoc "cd ../backend && ./mvnw -B verify"` |
| Security Rules | `firebase/` | `npm ci --prefix rules-tests`, then `firebase emulators:exec --only firestore --project demo-subdoc "npm --prefix rules-tests test"` |
| App | `app/` | `npm run typecheck`, `npm run lint`, `npm run format:check`, `npm test` |
| Contract | root | `npx --yes @redocly/cli@1.34.5 lint contracts/openapi.yaml` |
| End to end (Maestro, on a device) | `app/` | `node e2e/run.mjs`; see [`app/e2e/README.md`](../app/e2e/README.md) |

On Windows, the complete API command is:

```bat
firebase emulators:exec --only auth,firestore --project demo-subdoc "cd ..\backend && .\mvnw.cmd -B verify"
```

`emulators:exec` starts its own emulators, so stop the ones you have running, since the ports are the same. The integration tests fail on purpose without the emulators, so that they never pass without running.

CI (`.github/workflows`) runs the same checks, except the end-to-end ones, for each folder that changed.

## Code style

- **API:** google-java-format. The build fails on unformatted code, and `./mvnw spotless:apply` fixes it.
- **App:** ESLint without warnings, and Prettier (`npm run format`). ESLint also enforces the layers.
- **No comments in the code.** Names, types and tests explain it, and the reasons live in these documents.
- The code, the commits and the contract are in English. The texts the user reads are in pt-BR, in `app/src/presentation/i18n` and in `backend/src/main/resources/i18n`.
- The documents of this folder exist in English (`docs/`) and in Portuguese (`docs/pt-BR/`). When you change one, change the other.
- Commits follow [Conventional Commits](https://www.conventionalcommits.org/).

## Common problems

| Symptom | Cause |
| --- | --- |
| The app build says the production configuration is missing | `APP_VARIANT=development` is not in `.env.local` |
| `npm audit fix --force` broke the app | It moves the build tools out of the Expo SDK. Restore `package-lock.json` and run `npm ci` |
| A query works locally and fails in the cloud | The emulator does not require indexes. Add it to `firestore.indexes.json` and publish it |
| The local release APK has no API URL | The bundle came from an old cache. Do not set `CI=1` in a local build |
| The API stops at startup for want of credentials | The two emulator variables are missing in that terminal |
| On Windows, the native build fails on long paths | Clone near the root of the disk; see also the CMake note in `app/e2e/README.md` |
