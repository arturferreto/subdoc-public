# Architecture

**English** | [Português](pt-BR/architecture.md)

## Overview

```mermaid
flowchart LR
  subgraph Phone
    APP["App<br/>React Native + Expo"]
  end
  subgraph Firebase
    AUTH["Firebase Authentication<br/>Google Sign-In"]
    FS[("Cloud Firestore")]
    FCM["Cloud Messaging"]
  end
  subgraph GCP["Google Cloud"]
    API["API<br/>Spring Boot on Cloud Run"]
    SCH["Cloud Scheduler"]
  end
  APP -- "sign in" --> AUTH
  APP -- "live reads (Security Rules)" --> FS
  APP -- "every write, and the queries with rules" --> API
  API -- "Admin SDK, transactions" --> FS
  API -- "claims, revocation" --> AUTH
  API -- "push" --> FCM
  FCM --> APP
  SCH -- "OIDC token" --> API
```

Two decisions shape everything else:

1. **Simple reads are direct, writes go through the API.** The app listens to Firestore, so the screens update by themselves and still show what was read last when there is no connection. Security Rules allow only reads, with one exception: a user may mark their own notification as read.
2. **The API is the only authority for the business rules.** The app hides the actions a user cannot take, but only as a hint. The API decides again, inside the transaction that writes.

## Repository

| Folder | What it is |
| --- | --- |
| `app/` | The Android app: React Native 0.86, Expo SDK 57, TypeScript (strict), Expo Router, TanStack Query, Zod |
| `backend/` | The API: Spring Boot 4.0, Java 21 (records, virtual threads), Maven, Firebase Admin SDK |
| `firebase/` | Security Rules, indexes and TTL policies, emulator configuration, and the tests of the Rules |
| `contracts/` | The OpenAPI 3.1 contract, the source of truth between app and API, and the fixtures both sides test against |
| `tools/` | Deploy script, first ADMIN job, emulator seeds |
| `docs/` | This documentation |

## Backend

The code is split by business module, and each module is hexagonal:

```text
<module>/
├── domain/        pure rules: records, enums and policies, with no Spring and no Firebase
├── application/   use cases, and the ports they need (application/port)
└── adapter/       web (controllers), firestore, fcm, config
```

| Module | Responsibility |
| --- | --- |
| `shared` | `DomainException`, `ProblemCode` and other types every module uses |
| `identity` | Users, authorization by e-mail, sessions, terms acceptance, first ADMIN |
| `academic` | Courses, classes, subjects, offerings, time slots, timetable, terms, calendar, and the effective schedule |
| `substitution` | The substitution aggregate, swaps, absences, conflicts, dependencies, achievements, and most steps of the jobs |
| `notification` | The outbox, push delivery, devices |
| `reporting` | Dashboard and CSV export |
| `importing` | CSV import |
| `maintenance` | The tasks left for after the commit: revalidation and deactivation cascade |
| `platform` | Configuration, security, error responses, limits, logging, Firebase, health |

The classes worth reading first:

| Class | Why |
| --- | --- |
| `substitution/domain/Substitution` | Every transition of the state machine |
| `substitution/domain/ConflictDetector` | The schedule conflicts |
| `substitution/domain/SwapShapePolicy` | The shape of a class swap |
| `substitution/domain/AvailabilityReleasePolicy` | Which lessons a confirmed swap moves |
| `academic/domain/EffectiveScheduleService` | Which lessons really happen on a date |
| `substitution/domain/NotificationPolicy` | Who is told of what |
| `substitution/domain/AchievementRules` | How achievements are unlocked |
| `platform/web/problem/ProblemStatuses` | Which HTTP status each error code has |

## App

Layers point inward: `presentation → domain ← data`, and ESLint fails on an import that breaks this.

```text
app/src/
├── app/            routes of Expo Router (thin files)
├── presentation/   screens, components, hooks, theme, pt-BR texts
├── domain/         models, enums, policies, dates and validation, with no React and no Firebase
├── data/           API client, Firestore schemas, repositories
├── services/       session, configuration, push, connectivity, files
└── firebase/       the only folder that imports the Firebase SDKs
```

- The API types (`src/data/api/schema.gen.ts`) are generated from the contract with `npm run gen:api`. CI fails if they are out of date.
- Documents read from Firestore are checked before they reach the screens; one that does not fit is left out.
- Live data comes from Firestore listeners, and API responses go through TanStack Query.
- Signing out clears the local data of the device.

## Authentication and authorization

```mermaid
sequenceDiagram
  participant App
  participant Google
  participant Auth as Firebase Auth
  participant API
  App->>Google: choose account
  Google-->>App: Google ID token
  App->>Auth: sign in
  Auth-->>App: Firebase ID token
  App->>API: POST /v1/session
  Note over API: verified Google account? allowed domain?<br/>authorized e-mail? active user?
  API->>Auth: set the app_user_id claim (first login)
  API-->>App: the user
  App->>Auth: refresh the token
  App->>API: next calls, with the Firebase ID token
```

1. The token must come from a **verified Google account**.
2. The **domain** after the last `@` must be exactly one of the allowed ones, or the address must be in the short list of single addresses.
3. The e-mail must have been **authorized** by an ADMIN.
4. The user must be **active**.

An account refused by check 2 or 3 is deleted from Firebase Authentication. From then on the API reads the user from Firestore **on every request**, so a deactivation takes effect at once, even with a valid token. The Security Rules make equivalent checks for the direct reads. A user is linked to the first Firebase account that signs in, and an ADMIN can undo this link ("reset access").

The routes `/internal/jobs/**` have their own security chain. They accept only a Google-signed OIDC token whose audience is the service URL and whose account is the configured invoker. Without that configuration they refuse every call.

## Concurrency

Two people can ask for the same teacher at the same moment. Firestore has no unique constraints, so the API reserves time explicitly:

- `schedule_locks` has one document **per teacher per day** and one **per class per day**, with the occupied intervals.
- A command that takes or frees time reads and writes the locks it touches in the same transaction as the substitution. If two transactions touch the same lock, Firestore lets one commit and repeats the other, which then sees the conflict and answers 409.
- Conflicts compare **time intervals**, never time slot ids, because courses may have overlapping time slots.
- `grid_locks` does the same for the weekly timetable.

Two more protections:

- **`If-Match`** with the `version` of the record on every edit: someone else's change answers 412, and a missing header answers 428.
- **`Idempotency-Key`** when creating: a repeated tap or a retry returns the first result instead of a duplicate.

## Work after the commit

Slower work is written as a pending document in the same commit and done right after it. If the process stops midway, the next `tick` finishes it.

| Work | Where it waits |
| --- | --- |
| Push notifications | `notifications`, with `delivery.push_status = PENDING` |
| Revalidating substitutions after a timetable, calendar or record change | `maintenance_tasks`, type `REVALIDATE` |
| Undoing the substitutions of a deactivated user | `maintenance_tasks`, type `DEACTIVATION_CASCADE` |
| Telling the free teachers of a lesson without a substitute | `substitute_needed_tasks` |

## Scheduled jobs

| Job | When (America/Sao_Paulo) | What it does, in order |
| --- | --- | --- |
| `POST /internal/jobs/tick` | Every 15 minutes | Completes the confirmed substitutions that ended; resumes the maintenance tasks; cleans the dependency index; writes the one-hour reminders; resumes the "substitute needed" tasks; evaluates achievements; resends pending pushes |
| `POST /internal/jobs/daily-reminder` | 06:30 | Writes the reminders of the day's confirmed substitutions. It does nothing on a day without lessons |

Every step has a time budget and continues on the next run. Every write is a transaction on the current state, and reminders have fixed ids, so running a job twice does no harm.

## Security summary

- No key file exists for the API: Cloud Run uses its service account. The app's `google-services.json` is never committed.
- The justification lives in its own document, because the Rules cannot hide one field. Only the participants and the ADMINs can read it.
- A push never carries a justification or a reason.
- Limits: 60 writes a minute per user (counted per instance), 1 MB per request body, and 10 MB and 5,000 lines per import file.
- Exported CSV cells that start with `=`, `+`, `-`, `@`, TAB or CR are prefixed, so a spreadsheet does not run them as formulas.
- Android backup is off.
- The Docker images and the GitHub Actions are pinned by digest.
- `backend/pom.xml` overrides the Tomcat, Jackson and httpcore versions of Spring Boot 4.0.8 with patched ones, because of security advisories. Remove an override when Spring Boot brings that version or a newer one.
