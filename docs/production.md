# Deploying to production

**English** | [Português](pt-BR/production.md)

This is how the real production environment was set up, updated and tested. Values in `<...>` depend on each installation: no domain, e-mail, project number or key is written in this repository.

## What production is

| Piece | Where |
| --- | --- |
| API | One Cloud Run service, `subdoc-api`, in `southamerica-east1` |
| Data | Firestore Standard, Native mode, in `southamerica-east1` |
| Login | Firebase Authentication, with Google only |
| Push | Firebase Cloud Messaging |
| Jobs | Two Cloud Scheduler jobs |
| App | A signed APK, built on EAS and installed directly. It is in no store, and there is no iOS version |

There are two separate Google Cloud projects, **dev** and **prod**, with the same setup. Every step was done on dev first. Dev keeps only fictitious data.

The deploys are manual, from the owner's machine. CI tests but deploys nothing, so no cloud credential exists on GitHub.

### Requirements

- A Google Cloud account with billing, a project owner, and preferably the Google Workspace organization of the institution, so that the login consent screen can be internal.
- `gcloud` and `firebase` signed in as the owner, an [Expo](https://expo.dev) account, and `npm i -g eas-cli`.
- Git Bash on Windows, for the `.sh` scripts.

The commands below use:

```bash
PROJECT=<production project id>
REGION=southamerica-east1
```

## First deploy

Each step needs the ones before it. Each block of commands starts at the root of the repository.

### 1. Project, billing and APIs

```bash
gcloud projects create "${PROJECT}" --organization <organization id>
gcloud billing projects link "${PROJECT}" --billing-account <billing account id>
gcloud services enable firestore.googleapis.com run.googleapis.com cloudbuild.googleapis.com \
  artifactregistry.googleapis.com cloudscheduler.googleapis.com iam.googleapis.com \
  fcm.googleapis.com billingbudgets.googleapis.com --project "${PROJECT}"
```

Then create a budget with alerts at 50%, 90% and 100% (console: Billing, Budgets & alerts). An alert warns, but does not stop the spending.

### 2. Firestore

```bash
gcloud firestore databases create --project "${PROJECT}" --location "${REGION}" --delete-protection
```

**The location can never be changed.**

### 3. Service accounts

| Account | Used for | Roles |
| --- | --- | --- |
| `subdoc-api` | Runs the API | `roles/datastore.user`, `roles/firebaseauth.admin`, `roles/firebasecloudmessaging.admin` |
| `subdoc-build` | Builds the image | `roles/run.builder` |
| `scheduler-invoker` | Signs the job calls | None |

```bash
for account in subdoc-api subdoc-build scheduler-invoker; do
  gcloud iam service-accounts create "${account}" --project "${PROJECT}"
done

grant() {
  gcloud projects add-iam-policy-binding "${PROJECT}" --condition None \
    --member "serviceAccount:$1@${PROJECT}.iam.gserviceaccount.com" --role "$2"
}
grant subdoc-api roles/datastore.user
grant subdoc-api roles/firebaseauth.admin
grant subdoc-api roles/firebasecloudmessaging.admin
grant subdoc-build roles/run.builder
```

No key is created for any of them. We also removed the Editor role that Google gives the default Compute Engine account, because nothing here uses that account.

### 4. Signing key of the app

Google login needs the fingerprint of the key that signs the APK, so the key comes before Firebase:

```bash
cd app
eas credentials -p android
```

Choose the `production` profile and "Set up a new keystore". The menu shows the SHA-1 and the SHA-256. If it stops because the production configuration is incomplete, see the [app README](../app/README.md#production-build-guard).

### 5. Firebase

In the [Firebase console](https://console.firebase.google.com):

1. Add Firebase to the project.
2. Authentication → Sign-in method → turn on **Google** only.
3. Register the Android app `com.arturferreto.subdoc` with the SHA-1 and the SHA-256 of step 4.
4. Download `google-services.json`. It never goes into git.
5. Copy the **web** client id of the Google provider, for step 10.

### 6. Rules, indexes and TTL

```bash
cd firebase
firebase deploy --only firestore:rules,firestore:indexes --project "${PROJECT}"
gcloud firestore indexes composite list --project "${PROJECT}"
gcloud firestore fields ttls list --project "${PROJECT}"
```

Wait until every index is `READY`. It takes a few minutes.

### 7. API

```bash
GCP_PROJECT_ID="${PROJECT}" MIN_INSTANCES=1 \
ALLOWED_EMAIL_DOMAINS=<teachers' domain> \
BLOCKED_EMAIL_DOMAINS=<students' domain> \
ALLOWED_EMAILS=<single address>[,<single address>] \
tools/scripts/deploy.sh
```

The script sends the source to Cloud Build, which builds the image of `backend/Dockerfile`, and publishes it on Cloud Run with 512 MiB, at most 3 instances and CPU boost at startup. The service is public because the API checks every token itself.

`ALLOWED_EMAILS` exists because the first ADMIN did not have an address of the teachers' domain. Leave it out if you do not need it. A later deploy without it keeps the list the service already has.

```bash
URL=$(gcloud run services describe subdoc-api --region "${REGION}" --project "${PROJECT}" \
  --format 'value(status.url)')
curl -i "${URL}/v1/health"
curl -i "${URL}/v1/me"
```

The first must answer 200, and the second 401.

### 8. Jobs

```bash
INVOKER=scheduler-invoker@${PROJECT}.iam.gserviceaccount.com

gcloud run services update subdoc-api --region "${REGION}" --project "${PROJECT}" \
  --update-env-vars "APP_JOBS_AUDIENCE=${URL},APP_JOBS_INVOKER_EMAIL=${INVOKER}"

for job in "tick|*/15 * * * *" "daily-reminder|30 6 * * *"; do
  gcloud scheduler jobs create http "subdoc-${job%%|*}" --project "${PROJECT}" --location "${REGION}" \
    --schedule "${job#*|}" --time-zone America/Sao_Paulo --attempt-deadline 180s \
    --max-retry-attempts 3 --min-backoff 60s \
    --uri "${URL}/internal/jobs/${job%%|*}" --http-method POST \
    --oidc-service-account-email "${INVOKER}" --oidc-token-audience "${URL}"
done

gcloud scheduler jobs run subdoc-tick --location "${REGION}" --project "${PROJECT}"
```

Then check that the tick answered 200. Without the two variables every call is refused, with no other sign:

```bash
gcloud logging read 'resource.type="cloud_run_revision" AND httpRequest.requestUrl:"/internal/jobs/tick"' \
  --project "${PROJECT}" --limit 1 --format 'value(timestamp, httpRequest.status)'
```

### 9. First ADMIN

```bash
GCP_PROJECT_ID="${PROJECT}" \
ALLOWED_EMAIL_DOMAINS=<teachers' domain> \
ALLOWED_EMAILS=<the same list as the service> \
BOOTSTRAP_ADMIN_EMAIL=<e-mail> BOOTSTRAP_ADMIN_NAME="<name>" \
tools/bootstrap-admin/bootstrap-admin.sh
```

It runs once, as a temporary Cloud Run job that is deleted at the end, and does nothing if there is already an active ADMIN. That person authorizes everyone else in the app.

### 10. App

Set the EAS `production` environment, from `app/`:

```bash
eas env:set --environment production --name EXPO_PUBLIC_API_URL --value "${URL}" --visibility plaintext
eas env:set --environment production --name GOOGLE_SERVICES_JSON --type file --value <path>/google-services.json --visibility secret
eas env:set --environment production --name EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID --value <web client id> --visibility plaintext
eas env:set --environment production --name EXPO_PUBLIC_ALLOWED_EMAIL_DOMAIN --value <teachers' domain> --visibility plaintext
eas env:set --environment production --name EXPO_PUBLIC_CAMPUS_NAME --value "<campus>" --visibility plaintext
eas env:set --environment production --name EXPO_PUBLIC_INSTITUTION_NAME --value "<institution>" --visibility plaintext
eas env:set --environment production --name EXPO_PUBLIC_TERMS_CONTACT --value "<contact>" --visibility plaintext
```

Then build:

```bash
eas build --profile production --platform android
```

EAS builds and signs the APK, and raises the version code by itself. The link of the build expires after some days, so keep a copy of the file.

- **Back up the keystore:** `eas credentials` → Android → production → Download. Without it, nobody can update the installed app.
- **Institution brand (optional):** the app has a neutral look. The logo and the icons of an institution, when it authorizes them, enter only at build time, from secret EAS files, and are never in this repository. EAS limits a secret file to 32 KiB, so our package went in parts of 24,000 bytes. See [Institution brand](../app/README.md#institution-brand).
- **A fork** must use its own package name and its own EAS project id (`app/app.json`). Check first what the [license](../LICENSE.md) allows.

### 11. Data

The campus data was imported by CSV in the app (Gestão → Importar), in the order of [ImportType](domain-types.md#importtype). Spreadsheet templates come from the app itself, and files with real names never go into git.

Before that we did a test import in production, with a copy of every document saved before it, and afterwards restored that state.

### 12. Smoke test

1. The ADMIN signs in, accepts the terms and registers a course.
2. A teacher signs in and asks for a substitution.
3. The substitute receives the push and accepts.
4. After the lesson, the next tick completes it.

## Updating

We used a private script for the updates, always on dev first and then on prod. It is specific to our machine and projects, so it is not here, but these are its steps. Run them one at a time, and stop on any doubt.

Set `PROJECT` on purpose at each session. Our script has **no default project**, because a wrong default once published the Rules to the wrong environment.

1. **Look.** Write down what is running, for the rollback, and the state of the variables:

   ```bash
   gcloud run services describe subdoc-api --region "${REGION}" --project "${PROJECT}" \
     --format 'yaml(status.traffic, spec.template.spec.containers[0].env)'
   ```

   Save a copy of the published Rules too (Firebase console → Firestore → Rules, which also keeps the history).

2. **Indexes first**, and wait for `READY`. New code without its index fails:

   ```bash
   cd firebase && firebase deploy --only firestore:indexes --project "${PROJECT}"
   ```

   If it offers to delete an index that exists only in the cloud, answer no, unless you are sure. Turning on a new TTL policy deletes for good every document already past its date, so check them before.

3. **Rules**, if they changed:

   ```bash
   firebase deploy --only firestore:rules --project "${PROJECT}"
   ```

4. **API**, from a clean checkout of the exact commit tested on dev. This form changes only the image: the variables, the accounts and the scaling stay as they are.

   ```bash
   gcloud run deploy subdoc-api --source backend --region "${REGION}" --project "${PROJECT}" \
     --service-account "subdoc-api@${PROJECT}.iam.gserviceaccount.com" \
     --build-service-account "projects/${PROJECT}/serviceAccounts/subdoc-build@${PROJECT}.iam.gserviceaccount.com"
   ```

   `deploy.sh` also works, but it sets the domains and `MIN_INSTANCES` again, so pass the same values as before.

5. **Check:**

   | Check | Expected |
   | --- | --- |
   | `GET /v1/health` | 200 |
   | `GET /v1/me` without a token | 401 |
   | `POST /internal/jobs/tick` without a token | 401 |
   | Variables, service account and scaling | Same as before |
   | Indexes and TTL | All ready |
   | Both Scheduler jobs | Enabled |
   | Next tick, in the log of step 8 above | 200 |

6. **App**, only after the API: new features in the app need the API that serves them. Build the APK and hand it out.

7. **Feature flags** last. "Posso substituir" was turned on only when the 1.1.0 APK was out:

   ```bash
   gcloud run services update subdoc-api --region "${REGION}" --project "${PROJECT}" \
     --update-env-vars APP_VOLUNTEER_BROADCAST_ENABLED=true
   ```

## Rolling back

```bash
gcloud run services update-traffic subdoc-api --region "${REGION}" --project "${PROJECT}" \
  --to-revisions <previous revision>=100
```

Later, after the fix is deployed, send the traffic back to the newest with `--to-latest`. Publish the old Rules again only if they changed. Indexes can stay.

Before rolling back, know its limits. A revision reads enumerated values by name, and fails on one it does not know:

- Look for `notifications` with `delivery.push_status = PENDING` of a type the older revision does not have. One of them is enough to break its tick. Wait for the next tick to send them.
- Do not go back to a revision from before the terms acceptance: the current app cannot get past that screen without it.

An APK cannot be rolled back over a newer one. Build a new one, with the fix and a higher version code.

## Costs

- With one instance always on (`min-instances=1`), we estimated US$ 10 to 16 a month, nearly all of it the instance.
- With `min-instances=0`, the estimate is under US$ 1 a month for one campus. The price is the cold start: the first request after an idle time took about 10 seconds. Screens that read from Firestore are not affected.

We started with the first and changed to the second:

```bash
gcloud run services update subdoc-api --region "${REGION}" --project "${PROJECT}" --min-instances 0
```

Every deploy leaves an image behind. A cleanup policy in Artifact Registry keeps the 5 newest and deletes the ones older than 7 days:

```json
[
  { "name": "keep-newest", "action": { "type": "Keep" }, "mostRecentVersions": { "keepCount": 5 } },
  { "name": "delete-old", "action": { "type": "Delete" }, "condition": { "olderThan": "7d" } }
]
```

```bash
gcloud artifacts repositories set-cleanup-policies cloud-run-source-deploy \
  --location "${REGION}" --project "${PROJECT}" --policy <file>.json --no-dry-run
```

## API variables in production

| Variable | Value |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `GOOGLE_CLOUD_PROJECT` | The project id |
| `APP_AUTH_ALLOWED_EMAIL_DOMAINS` | Domains that may sign in. Required |
| `APP_AUTH_BLOCKED_EMAIL_DOMAINS` | Domains refused explicitly |
| `APP_AUTH_ALLOWED_EMAILS` | Single addresses allowed whatever their domain |
| `APP_JOBS_AUDIENCE` | The service URL |
| `APP_JOBS_INVOKER_EMAIL` | The `scheduler-invoker` account |
| `APP_VOLUNTEER_BROADCAST_ENABLED` | `true` to turn on "Posso substituir". Default `false` |

None of them is a secret, but the e-mails are personal data: keep them out of the repository.
