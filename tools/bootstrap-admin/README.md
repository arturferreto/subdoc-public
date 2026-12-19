# First ADMIN (bootstrap)

Every other user is authorized by an ADMIN in the app, so the first ADMIN of each environment comes from a one-off job. It is the API image started with the `bootstrap` profile: no web server, one transaction, then the process exits.

The job:

- acts only while `system/admin_stats.active_admin_count` is 0, so running it again changes nothing;
- creates `users/{id}` with `role = ADMIN` and `created_by_id = null`, the `teacher_directory/{id}` projection, the `user_authorizations/{email}` index and the counter, in one transaction;
- if the e-mail is already authorized, promotes that user to an active ADMIN instead;
- refuses an e-mail outside the allowed domains, unless it is one of the single addresses the service allows (`ALLOWED_EMAILS`, O-07).

No e-mail is written in the code, the Rules or this repository: it is passed when the job runs.

## Cloud Run (dev and prod)

After the first deploy of the API:

```bash
GCP_PROJECT_ID=<project id> \
ALLOWED_EMAIL_DOMAINS=<the domains the service allows> \
ALLOWED_EMAILS=<the single addresses the service allows, if any> \
BOOTSTRAP_ADMIN_EMAIL=<e-mail of the first ADMIN> \
BOOTSTRAP_ADMIN_NAME="<name>" \
tools/bootstrap-admin/bootstrap-admin.sh
```

The script creates (or updates) the Cloud Run Job `subdoc-bootstrap-admin` with the image the service is running, under the same runtime service account, and runs it once. The log line `Bootstrap: ...` tells what happened. The script then **deletes the job**, whatever the outcome, because its configuration holds the e-mail and name of a person; the execution logs stay in Cloud Logging. If the deletion fails, the script says so: delete it with `gcloud run jobs delete subdoc-bootstrap-admin --region southamerica-east1`.

## Local (emulators)

With the emulators running (`firebase emulators:start --only auth,firestore --project demo-subdoc`, from `firebase/`):

```bash
cd backend
export FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099
export BOOTSTRAP_ADMIN_EMAIL=admin@school.example BOOTSTRAP_ADMIN_NAME="Admin"
./mvnw spring-boot:run -Dspring-boot.run.profiles=local,bootstrap
```

For local development, `tools/emulator-seed/seed-identity.mjs` is quicker: it also creates a TEACHER and an inactive TEACHER.
