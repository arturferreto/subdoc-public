# SubDoc

**English** | [Português](README.pt-BR.md)

An Android app for teachers to organize lesson substitutions at a school campus: ask for a substitute, see who is free, accept or decline, swap lessons with a colleague, record an absence of several days, and follow everything in real time.

It was created by Artur Ferreto as a final-year project (TCC) for a real campus. The app is in Brazilian Portuguese; the code is in English. The documentation exists in both languages.

## What it does

- Substitutions with a free colleague, or class swaps between two teachers of the same class
- Candidates computed from the real timetable, the academic calendar and what is already booked
- Conflict checks that hold even when two people ask for the same teacher at the same moment
- Push notifications, reminders, and an offer to the free teachers when a lesson has no substitute
- Management for the administration: users, timetable, calendar, dashboard, CSV import and export

## Stack

| Layer | Technology |
| --- | --- |
| App | React Native 0.86, Expo SDK 57, TypeScript (strict), Expo Router |
| API | Spring Boot 4.0, Java 21, hexagonal architecture, on Cloud Run |
| Data | Cloud Firestore, Firebase Authentication (Google Sign-In), Firebase Cloud Messaging |
| Jobs | Cloud Scheduler |
| Builds | EAS Build: an APK installed directly, with no app store |

## Documentation

| Document | Read it to |
| --- | --- |
| [How it works](docs/how-it-works.md) | Understand the product, the roles and the life of a substitution |
| [Business rules](docs/business-rules.md) | Know the rules, the permissions and the notifications |
| [Architecture](docs/architecture.md) | Find your way in the code, and understand login, concurrency and jobs |
| [Domain types](docs/domain-types.md) | Look up a type, a status or an error code |
| [Data model](docs/data-model.md) | See the Firestore collections, indexes and retention |
| [API](docs/api.md) | See the routes and conventions. The full contract is [`contracts/openapi.yaml`](contracts/openapi.yaml) |
| [Development](docs/development.md) | **Run it on your machine** and run the tests |
| [Production](docs/production.md) | **Deploy it**, update it and roll it back, as it was really done |
| [Decisions](docs/decisions.md) | Understand the main choices, and the codes such as M-07 in the contract |

Some folders also have their own README: [`app`](app/README.md), [`backend`](backend/README.md), [`app/e2e`](app/e2e/README.md), [`tools/bootstrap-admin`](tools/bootstrap-admin/README.md) and [`tools/emulator-seed`](tools/emulator-seed/README.md).

## Repository layout

```text
app/          Android app (React Native + Expo)
backend/      API (Spring Boot)
firebase/     Security Rules, indexes, emulator configuration and the tests of the Rules
contracts/    OpenAPI contract, the source of truth between app and API
tools/        Deploy script, first ADMIN, test data
docs/         Documentation
.github/      CI
```

## Quick start

You need Node 24, JDK 21, the Firebase CLI and an Android device or emulator. No cloud account is needed. Each block runs in its own terminal, from the root of the repository.

Emulators:

```bash
cd firebase
firebase emulators:start --only auth,firestore --project demo-subdoc
```

Test data, then the API:

```bash
node tools/emulator-seed/seed-identity.mjs
node tools/emulator-seed/seed-academic.mjs
cd backend
FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 ./mvnw spring-boot:run
```

App:

```bash
cd app
npm ci
cp .env.example .env.local
cp firebase-demo/google-services.demo.json google-services.json
npm run android
```

Then tap **Entrar no emulador** and use `admin@school.example`. The details, with the Windows commands, are in [Development](docs/development.md).

## Security

To report a vulnerability, see [SECURITY.md](SECURITY.md).

## License

Copyright (c) 2026 Artur Ferreto. The source code is licensed under the **PolyForm Strict License 1.0.0** (see [LICENSE.md](LICENSE.md)): it can be read and used for noncommercial purposes, including by educational institutions, but changing it, redistributing it or using it commercially requires the written permission of the author.

Third-party dependencies and bundled files, such as the Maven wrapper, keep their own licenses. This license does not cover the trademarks, logos or data of any institution.
