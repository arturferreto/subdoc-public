# subdoc-api

Spring Boot 4 / Java 21 API for the teacher substitutions app. It runs on Cloud Run and talks to Firestore and Firebase Authentication through the Firebase Admin SDK.

| | Version |
|---|---|
| Spring Boot | 4.0.8 |
| Java | 21 (Temurin) |
| Maven (wrapper) | 3.10.0 |
| Firebase Admin SDK | 9.11.0 |
| Spotless / google-java-format | 3.10.4 / 1.36.0 |
| JaCoCo | 0.8.15 |

## Layout

Code is organized by business module and is hexagonal inside each module (see [`docs/architecture.md`](../docs/architecture.md)). The root package is `com.arturferreto.subdoc`.

```text
shared/        DomainException, ProblemCode and other shared kernel types
identity/      users, authorization, sessions, terms acceptance, first ADMIN bootstrap
academic/      courses, classes, schedules, calendar
substitution/  the Substitution aggregate, swaps, absences, achievements, jobs
notification/  outbox, push, devices
reporting/     dashboard, CSV export
importing/     CSV import pipeline
maintenance/   revalidation and deactivation cascade
platform/      configuration, security, problem details, logging, Firebase, health
```

## Prerequisites

- JDK 21 with `JAVA_HOME` pointing to it.
- Node 24 and the Firebase CLI (`npm install --global firebase-tools`). The emulators also need Java.
- Docker is **not** needed: the integration tests use `firebase emulators:exec` (decision T-05), and Cloud Build builds the image.

## Running the tests

Unit tests only (no emulators):

```bash
./mvnw test                # Windows: .\mvnw.cmd test
```

Everything (Spotless check, unit tests, integration tests, JaCoCo) against the Auth and Firestore emulators. Run it from the `firebase/` folder, where `firebase.json` lives:

```bash
cd firebase
firebase emulators:exec --only auth,firestore --project demo-subdoc "cd ../backend && ./mvnw -B verify"
```

On Windows (`cmd` runs the script):

```bat
cd firebase
firebase emulators:exec --only auth,firestore --project demo-subdoc "cd ..\backend && .\mvnw.cmd -B verify"
```

`demo-subdoc` is an emulator-only project id: nothing reaches a real Firebase project. Integration tests (`*IT.java`) fail on purpose when `FIRESTORE_EMULATOR_HOST` is missing, so they never pass silently. To skip them, use `-DskipITs`.

Reports: `target/site/jacoco/index.html` (coverage, unit and integration merged), `target/surefire-reports` and `target/failsafe-reports`. The coverage gate (80% of lines) applies only to `*.domain` packages (T-04).

### Probes on dev

`DevProbe` runs, through the use cases and against the real Firestore of a `*-dev` project, the races that the emulator does not reproduce (ARQ-04), a light load (30 teachers at once), the import of 5,000 lines of each type and the CSV of 10,000 old substitutions. It is not part of the build and never targets production: it runs only when `SUBDOC_DEV_PROBE` names a project ending in `-dev`. It uses the gcloud login (`gcloud config config-helper`, which gives the token's real expiry), writes only synthetic records (e-mails of `probe.invalid`, lessons in 2099, old substitutions in 2001 and 2002), and deletes them at the end. The numbers go to `target/dev-probe-report.txt`.

```powershell
$env:SUBDOC_DEV_PROBE = "<dev project id>"
$env:GCLOUD = "<path to gcloud.cmd>"   # Windows; elsewhere `gcloud` on the PATH is enough
# The probe reads the real users too, so it needs the dev project's login domains.
$env:PROBE_ALLOWED_DOMAINS = "probe.invalid,<the dev project's APP_AUTH_ALLOWED_EMAIL_DOMAINS>"
.\mvnw.cmd -B test "-Dtest=DevProbe"   # -Dprobe.lines=500 for a shorter run
# -Dprobe.schedulesOnly=true imports only the lessons (probe.lines of them), with a fifth as many
# teachers, classes and offerings, each teacher teaching on every weekday
```

While it runs, its synthetic records show up in the dev app, and its new requests reach the notifications of the dev project's ADMINs (with no push: the probe pins `app.push.sender=log`, whatever the shell sets). The cleanup deletes those notifications too, then compares the count of every collection it touched with the count before the run.

A run that stopped before its cleanup is cleaned up alone with `PROBE_CLEANUP_RUN=<run>` and `PROBE_CLEANUP_SINCE=<the instant it started, such as 2026-10-16T13:15:00Z>`, together with the variables above. The probe then finds the run's users by their e-mails, runs the same cleanup with the same checks, and gives the ADMIN counter back what the run's active ADMINs added.

Measured on 2026-10-16 from a workstation in Brazil, where one Firestore round trip takes 28 ms; on Cloud Run, next to Firestore, the same work takes several times less. Confirming an import took, per line: users 86 ms, courses 85, subjects 84, classes 116, subject offerings 140, lessons 311 and old substitutions 80. A later run of only the lessons (O-14) stopped when the workstation ran out of memory, with times two to three times slower, so these stand. A confirmation longer than a request (300 s) goes on when it is confirmed again, without duplicating (C-24).

## Formatting

The build fails on unformatted code. To fix it:

```bash
./mvnw spotless:apply
```

## Running the API locally

Local ports (fixed, the app depends on them):

| Service | Port |
|---|---|
| API | 8080 (same as Cloud Run) |
| Firestore emulator | 8085 |
| Auth emulator | 9099 |
| Emulator UI | 4000 |

1. Start the emulators (Emulator UI at http://localhost:4000):

   ```bash
   cd firebase
   firebase emulators:start --only auth,firestore --project demo-subdoc
   ```

2. In another terminal, point the Admin SDK at the emulators and start the API with the `local` profile (the default):

   ```bash
   # Git Bash / Linux / macOS
   export FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099
   ./mvnw spring-boot:run
   ```

   ```powershell
   # PowerShell
   $env:FIRESTORE_EMULATOR_HOST = "127.0.0.1:8085"; $env:FIREBASE_AUTH_EMULATOR_HOST = "127.0.0.1:9099"
   .\mvnw.cmd spring-boot:run
   ```

3. Optionally seed three users (ADMIN, TEACHER, inactive TEACHER) from the repository root: `node tools/emulator-seed/seed-identity.mjs` (see `tools/emulator-seed/README.md`).

4. Check it:

   ```bash
   curl -i http://localhost:8080/v1/health          # 200 {"status":"UP",...,"firestore":"UP"}
   curl -i http://localhost:8080/actuator/health    # 200 {"status":"UP"}
   curl -i http://localhost:8080/v1/me              # 401 application/problem+json, code UNAUTHENTICATED
   ```

With the emulator variables set, the Admin SDK uses fake credentials and never contacts Google. Without them it uses Application Default Credentials; the `prod` profile refuses to start if emulator variables are present.

## Configuration

| Property | Default | Notes |
|---|---|---|
| `spring.profiles.active` | `local` | `prod` on Cloud Run (both the dev and prod projects): JSON logs for Cloud Logging |
| `app.firebase.project-id` | `GOOGLE_CLOUD_PROJECT`, then `GCLOUD_PROJECT`; `demo-subdoc` in `local` | Required on Cloud Run |
| `app.auth.allowed-email-domains` | none; `school.example` in `local` | **Required.** Only addresses whose domain after the last `@` is exactly one of these may sign in (`APP_AUTH_ALLOWED_EMAIL_DOMAINS`, comma separated). Production: the teachers' domain only. Dev: the teachers' and the students' domains, with nothing blocked (O-02) |
| `app.auth.blocked-email-domains` | empty; `students.school.example` in `local` | Domains refused explicitly, such as the students one (`APP_AUTH_BLOCKED_EMAIL_DOMAINS`, comma separated) |
| `app.auth.allowed-emails` | empty | Single addresses allowed whatever their domain, even a blocked one (`APP_AUTH_ALLOWED_EMAILS`, comma separated). They pass every e-mail check: sign-in, the first ADMIN, registration and import. Production: the first ADMIN, who had no address of the teachers' domain (O-07). Only in the environment, never in the repository |
| `app.time-zone` | `America/Sao_Paulo` | Zone of the injected `Clock` |
| `app.volunteer-broadcast.enabled` | `false` | V-10: SUBSTITUTE_NEEDED to the teachers free when a lesson is left without a substitute (`APP_VOLUNTEER_BROADCAST_ENABLED`). Read when the task would be written, so turning it on never announces older lessons. On in dev only after the 1.1.0 APK |
| `app.push.sender` | `fcm`; `log` in `local` | `fcm` sends the push through FCM; `log` only logs it, since the emulators have no FCM |
| `app.jobs.audience` | empty | The service URL, the audience of Cloud Scheduler's OIDC token (`APP_JOBS_AUDIENCE`); empty refuses every job call |
| `app.jobs.invoker-email` | empty | The `scheduler-invoker` account, the only one that runs the jobs (`APP_JOBS_INVOKER_EMAIL`) |
| `app.health.firestore-timeout` | `3s` | Timeout of the read done by `GET /v1/health` |
| `app.health.cache-ttl` | `15s` | `GET /v1/health` reads Firestore at most once per interval |
| `PORT` | `8080` | Set by Cloud Run |

No key file is ever used or committed. On Cloud Run the API runs as the service account of the service. No institution is named in the repository: the real login domains are passed by `tools/scripts/deploy.sh`.

## Endpoints

The routes are in [`docs/api.md`](../docs/api.md), and the full contract in [`contracts/openapi.yaml`](../contracts/openapi.yaml). How each kind of route is protected:

| Route | Access |
|---|---|
| `GET /v1/health` | Public: build version and a read of `system/health`; 503 when Firestore is down |
| `GET /actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` | Public: do not depend on Firestore |
| `POST /v1/session` | Firebase ID token. Verified Google account, exact allowed domain, registered and active user. Refused domains and unregistered users have their Firebase account deleted. The first login links `firebase_uid` and sets the `app_user_id` claim |
| Management, reports, export and import | ADMIN |
| Any other `/v1` route | Active user. The caller is read from `users` on every request (`403 USER_INACTIVE`, `403 USER_NOT_AUTHORIZED`, `401` for an account that is not the linked one, `409 ACCOUNT_LINK_CONFLICT` when the linked Google account now has another e-mail). These are the checks of the Firestore Rules, so the API and the direct reads agree |
| `/internal/jobs/**` | OIDC token of the Cloud Scheduler account |
| Everything else | Denied (401) |

**Google account renamed after the link.** The API and the Rules require the token e-mail to be the registered one. An open session gets `409 ACCOUNT_LINK_CONFLICT`. A new login looks up the new address, which is not registered, so it is refused with `403 USER_NOT_AUTHORIZED` and **the Firebase account, still linked to the old user, is deleted**. If the old address comes back, its new Firebase account gets `409 ACCOUNT_LINK_CONFLICT` until an ADMIN uses "Reset access" (`POST /v1/users/{id}/reset-access`). If the new address is permanent, an ADMIN deactivates the old user and registers the new address, because the e-mail cannot be edited (M-08).

Every error is `application/problem+json` (RFC 9457) with a stable `code`, a `type` of the form `urn:subdoc:problem:<code-in-kebab-case>` and the request's `trace_id` (taken from `traceparent` or `X-Cloud-Trace-Context`). The `title` is pt-BR text from `src/main/resources/i18n/messages.properties`.

### Error conventions

- **Business errors are thrown only as `DomainException(ProblemCode, message)`.** The code decides the status, from the catalog in `ProblemStatuses`. Never use `ResponseStatusException` or a bare status for a business rule: a 409 or 422 without a code can only be answered as 400 `VALIDATION_ERROR`, and it is logged as a warning so the mistake shows up early.
- Every response status is the catalog status of its `code`. Framework statuses without a code of their own are normalized: 405 is answered as 404 `NOT_FOUND` (without the `Allow` header) and 406/415 as 400 `VALIDATION_ERROR`.
- Every `VALIDATION_ERROR` has an `errors[]` array (possibly empty) of `{field, code, message}`. Throw `DomainException.invalid(...)` with the field name as it appears in the JSON and a `FieldErrorCode`; unreadable bodies are mapped automatically (`UNKNOWN_FIELD`, `INVALID_VALUE`, `INVALID_FORMAT`).
- `detail` and `errors[].message` are technical English text; the app picks the message from `code` only.
- A user writes at most 60 times a minute (`WriteRateLimit`); the next write of that minute is a 429 `RATE_LIMITED` with `Retry-After`. Reads are not counted, and the count is in memory, per instance.
- New codes go to the contract first (`ProblemCode` and `FieldError.code` in `contracts/openapi.yaml`), then to the Java enums and to `messages.properties`. Tests fail if the enums drift from the contract or if a code has no title.
- User e-mails are `InstitutionalEmail`, which only `EmailDomainPolicy` creates, so no write path can store another domain (the Firestore Rules rely on it). A stored user with another domain fails to load.

## First ADMIN

The `bootstrap` profile creates the first ADMIN of an environment and exits. See `tools/bootstrap-admin/README.md`.

## Container and deploy

`Dockerfile` builds the jar, extracts it and runs a CDS training run (Class Data Sharing) with the `prod` configuration and the same JVM options as the service, which cuts local startup from about 4.8 s to 2.9 s. The training run adds a `cds` profile that lets placeholder emulator variables stand in for Google credentials during the build. It only works together with the system property `-Dspring.context.exit=onRefresh` (read through `SpringProperties`, like Spring itself), so the process exits before serving any request; `prod` with `cds` alone, or with `SPRING_CONTEXT_EXIT` as an environment variable, still refuses the emulator variables. Cloud Build builds the image remotely:

```bash
GCP_PROJECT_ID=<dev project id> ALLOWED_EMAIL_DOMAINS=<teachers domain>,<students domain> \
  tools/scripts/deploy.sh
```

The script runs `gcloud run deploy --source backend` in `southamerica-east1` with `min-instances=0`, `max-instances=3` (override with `MAX_INSTANCES`), startup CPU boost and the two dedicated service accounts below. It stops if either does not exist, so the service is never built or run as the default compute service account, which has Editor on the whole project.

**Production:** follow [`docs/production.md`](../docs/production.md). It allows only the teachers' domain and blocks the students' one, except the addresses of `ALLOWED_EMAILS` (O-07). With no instance always on, the first request after an idle period waits for a cold start (measured in dev: 9.6 s end to end).

### Service accounts

`subdoc-api` runs the API (the roles below). `subdoc-build` only builds the image, with `roles/run.builder` (Cloud Build, Artifact Registry and the source bucket):

```bash
PROJECT=<project id>
gcloud iam service-accounts create subdoc-build --project "${PROJECT}" \
  --display-name "subdoc API build (Cloud Build)"
gcloud projects add-iam-policy-binding "${PROJECT}" \
  --member "serviceAccount:subdoc-build@${PROJECT}.iam.gserviceaccount.com" \
  --role roles/run.builder --condition None
```

#### Runtime service account

Create it once per project (dev and prod), with these roles:

| Role | Why |
|---|---|
| `roles/datastore.user` | Read and write Firestore |
| `roles/firebaseauth.admin` | Custom claims, token revocation and account deletion |
| `roles/firebasecloudmessaging.admin` | Send push notifications |

```bash
PROJECT=<project id>
SA=subdoc-api@${PROJECT}.iam.gserviceaccount.com

gcloud iam service-accounts create subdoc-api --project "${PROJECT}" \
  --display-name "subdoc API (Cloud Run runtime)"
gcloud projects add-iam-policy-binding "${PROJECT}" \
  --member "serviceAccount:${SA}" --role roles/datastore.user --condition None
gcloud projects add-iam-policy-binding "${PROJECT}" \
  --member "serviceAccount:${SA}" --role roles/firebaseauth.admin --condition None
gcloud projects add-iam-policy-binding "${PROJECT}" \
  --member "serviceAccount:${SA}" --role roles/firebasecloudmessaging.admin --condition None
```

No key is ever created for this account: Cloud Run hands its credentials to the API through the metadata server. Whoever runs the deploy needs `roles/iam.serviceAccountUser` on both accounts (project owners already have it).

#### Jobs

Cloud Scheduler calls `POST /internal/jobs/tick` every 15 minutes and `POST /internal/jobs/daily-reminder` at 06:30, both in `America/Sao_Paulo`. Each call carries an OIDC token of the `scheduler-invoker` account, and the API checks it itself: the token must be signed by Google, its audience must be the service URL, and the account must be the configured one. Until `APP_JOBS_AUDIENCE` and `APP_JOBS_INVOKER_EMAIL` are set, every job call is refused. The account needs no project role, because the service is public and the API checks the token.

A job answers 503 when it did not finish: the daily reminder after 120 s, or when a reminder failed. The Scheduler then retries it up to 3 times, at least a minute apart, and each reminder has a fixed id, so the retry sends only the rest (C-28). The tick gets the same retries, which is safe: each of its steps is a transaction on the current state.

```bash
PROJECT=<project id>
REGION=southamerica-east1
URL=$(gcloud run services describe subdoc-api --region "${REGION}" --project "${PROJECT}" --format 'value(status.url)')
INVOKER=scheduler-invoker@${PROJECT}.iam.gserviceaccount.com

gcloud services enable cloudscheduler.googleapis.com --project "${PROJECT}"
gcloud iam service-accounts create scheduler-invoker --project "${PROJECT}" \
  --display-name "subdoc jobs (Cloud Scheduler)"
gcloud run services update subdoc-api --region "${REGION}" --project "${PROJECT}" \
  --update-env-vars "APP_JOBS_AUDIENCE=${URL},APP_JOBS_INVOKER_EMAIL=${INVOKER}"

for job in "tick|*/15 * * * *" "daily-reminder|30 6 * * *"; do
  gcloud scheduler jobs create http "subdoc-${job%%|*}" --project "${PROJECT}" --location "${REGION}" \
    --schedule "${job#*|}" --time-zone America/Sao_Paulo --attempt-deadline 180s \
    --max-retry-attempts 3 --min-backoff 60s \
    --uri "${URL}/internal/jobs/${job%%|*}" --http-method POST \
    --oidc-service-account-email "${INVOKER}" --oidc-token-audience "${URL}"
done
```

### Rollback limits

A revision reads the enums it was built with (`NotificationType`, `SubstitutionEventType`) by name, and an unknown name fails the read. After a deploy that adds values, roll forward only, or first delete the documents that carry the new values. V-10 (C-41) added `SUBSTITUTE_VOLUNTEERED` (notification and event) and `SUBSTITUTE_NEEDED` (notification); V-11 (C-42) added `SUBSTITUTION_STARTING_SOON` (notification). Below it, a single PENDING notification of a new type makes the whole push resend of the tick fail (`NotificationDispatcher.resendDue`), and a new event makes the achievements evaluation of that substitution's participants fail. The substitute-needed tasks live in their own collection, `substitute_needed_tasks`, so an older tick never reads them; an older revision just leaves them there.
