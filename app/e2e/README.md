# E2E (Maestro)

The critical paths of the app, driven by [Maestro](https://maestro.mobile.dev) on an Android phone over USB or an Android emulator, against the Firebase Emulator Suite and the local API. Each flow starts from its own seed, so the flows run in any order and never depend on one another.

## Status

Flows 00 to 06 passed, in two runs of `run.mjs`, on 2026-11-24 on a Galaxy S23+ (SM-S916B, Android 17, API 37) over USB, with Maestro 2.11.0 and a release build of the `development` variant (arm64, version 1.1.0). The second run had the flows as they are now; in the first, the end of flow 05 checked less. Both runs were on that one device.

On the Android emulator, only `00-login` has run (and passed): flows 01 to 06 did not fit in the 16 GB of the development machine next to the emulators and the API.

## Flows

| Flow                        | What it checks                                                                                                                                                                                                | Seeded requests             |
| --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------- |
| `00-login`                  | The emulator sign-in opens the app, and an ADMIN sees the Gestão tab. A student account is refused.                                                                                                           | none                        |
| `01-create-with-substitute` | Ana asks for a substitute on the next weekday and designates Bia. The detail shows "Aguardando confirmação".                                                                                                  | none                        |
| `02-accept-on-behalf`       | The ADMIN opens the request from Notificações and accepts it for Bia. It becomes "Confirmada".                                                                                                                | Ana's request, with Bia     |
| `03-decline`                | Bia opens her designation from Notificações and declines it with a reason. The request goes back to "Aguardando substituto".                                                                                  | Ana's request, with Bia     |
| `04-class-swap`             | Ana proposes a swap with Caio's 08:20 lesson in the same class, and Caio accepts it from Notificações. It becomes "Confirmada".                                                                               | none                        |
| `05-history-filter`         | The ADMIN extends the history period to the next weekday and filters it by Ana. Caio's request leaves the list.                                                                                               | Ana's (with Bia) and Caio's |
| `06-deactivate-cascade`     | The ADMIN deactivates Bia, and the preview names the cascade. The other ADMIN gets "Substituição sem substituto" (whoever acts is never notified, N-03) and sees the request back in "Aguardando substituto". | Ana's request, with Bia     |

`seed.mjs` prepares each flow. It refuses any project that is not a `demo-*` emulator project, and any emulator or API address that is not this machine (loopback).

1. It wipes the Firestore and Auth emulators.
2. It writes five people with fixed ids, which the flows tap by id (`candidate-e2e-bia`, `option-e2e-ana`, `user-e2e-bia`):
   - Dora Diretora (`admin@school.example`, ADMIN);
   - Davi Diretor (`admin2@school.example`, ADMIN), who is told of what Dora does;
   - Ana Lima, Bia Reis and Caio Souza (`ana@`, `bia@` and `caio@school.example`, TEACHERs).
3. Through the local API, signed in with emulator tokens as the app's login is, it creates the campus: one course, one class, Física and Matemática, two time slots, and the lessons. Ana teaches Física at 07:30 and Caio teaches Matemática at 08:20, every weekday. Bia teaches nothing, so she is free to substitute.
4. It creates the requests of the flow, on the weekday after today.

The flows pick the same date in the app (`scripts/next-weekday.js`). Both compute it in America/Sao_Paulo, as the app and the API do, so the time zone of the machine does not matter.

## Requirements

- Node 24, JDK 21 and `firebase-tools`, as for the rest of the repository.
- The Maestro CLI, 1.38 or later, whose scripts run on GraalJS. See the [installation guide](https://docs.maestro.dev/getting-started/installing-maestro).
- The Android SDK platform tools (`adb`), and one device: an Android phone with USB debugging, or an x86_64 Android emulator.
- Memory: the Android emulator, the Firebase emulators, the API and Gradle together take most of a 16 GB machine. With a phone there is no Android emulator. Run the E2E only when nothing else heavy is running.

## The APK under test

Use a release build of the `development` variant (package `com.arturferreto.subdoc.dev`). It needs no Metro server, and it talks to the emulators.

1. Copy `firebase-demo/google-services.demo.json` to `app/google-services.json`.
2. Write these lines in `app/.env.local`:

   ```sh
   APP_VARIANT=development
   EXPO_PUBLIC_FIREBASE_EMULATOR_HOST=127.0.0.1
   EXPO_PUBLIC_API_URL=http://10.0.2.2:8080
   EXPO_PUBLIC_ALLOWED_EMAIL_DOMAIN=school.example
   ```

   On a phone, use `EXPO_PUBLIC_API_URL=http://127.0.0.1:8080`.

3. On a phone, do step 1 of [Physical phone over USB](#physical-phone-over-usb) first. Run `npx expo prebuild --platform android`. In `android/app/src/main/AndroidManifest.xml`, add `android:usesCleartextTraffic="true"` to `<application>`; a release build otherwise refuses the plain HTTP of the local API. That change belongs only to this local `android/` folder, which git ignores: never to an EAS or production build.
4. On Windows, set `cmake.dir` in `android/local.properties` (with forward slashes) to a CMake 3.31, because the bundled ninja fails on paths over 260 characters.
5. Build and install, with `APP_VARIANT=development` and `ANDROID_HOME` set. On a phone, use `-PreactNativeArchitectures=arm64-v8a`. Do not set `CI=1`: with it, `expo export:embed` skips the reset of the Metro cache, and the APK may come out without the URL of the API.

   ```sh
   cd android
   ./gradlew assembleRelease -PreactNativeArchitectures=x86_64
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

### Physical phone over USB

The phone reaches the emulators and the API of the computer through `adb reverse`, so every address is `127.0.0.1`.

1. Before the prebuild, create `app/firebase.json`. Without it, React Native Firebase replaces `127.0.0.1` with `10.0.2.2`, which exists only on an Android emulator. The file is only local (git ignores it): delete it after the build.

   ```json
   { "react-native": { "android_bypass_emulator_url_remap": true } }
   ```

2. Build and install as above, with the API URL and the architecture of the phone.
3. Before the flows, and again if the cable is disconnected, forward the three ports:

   ```sh
   adb reverse tcp:8080 tcp:8080
   adb reverse tcp:8085 tcp:8085
   adb reverse tcp:9099 tcp:9099
   ```

## Running

1. Start the emulators, from `firebase/`:

   ```sh
   firebase emulators:start --only auth,firestore --project demo-subdoc
   ```

2. Start the API against them, from `backend/`:

   ```sh
   FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 ./mvnw spring-boot:run
   ```

3. Run the flows from `app/`:

   ```sh
   node e2e/run.mjs                               # every flow
   node e2e/run.mjs e2e/flows/03-decline.yaml     # one flow
   ```

The runner seeds, then runs `maestro test`, for each flow. At the end it lists the flows that failed and exits with 1 if there was any. Maestro keeps the screenshots and the log of a failure in `~/.maestro/tests`. `APP_ID` chooses another package, such as `com.arturferreto.subdoc.preview`.

## Afterwards

Stop everything that ran:

- the Android emulator, or the port forwarding of the phone (`adb reverse --remove-all`);
- the Firebase emulators;
- the API;
- `./gradlew --stop`, because the Gradle and Kotlin daemons keep about 1 GB.

## Notes

- Typed text is ASCII. Maestro's `inputText` on Android does not type accented characters, while tapping and asserting on them works.
- The emulator sign-in ("Entrar no emulador") exists only in development and preview builds that have `EXPO_PUBLIC_FIREBASE_EMULATOR_HOST` set. Each flow signs in from a clean app (`clearState`).
- A selector tapped by text matches the whole text, so "Desativar" does not match "Desativar usuário".
