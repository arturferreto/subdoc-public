#!/usr/bin/env bash
set -euo pipefail

: "${GCP_PROJECT_ID:?Set GCP_PROJECT_ID to the Firebase/GCP project id}"
: "${ALLOWED_EMAIL_DOMAINS:?Set ALLOWED_EMAIL_DOMAINS to the allowed e-mail domains, comma separated}"
BLOCKED_EMAIL_DOMAINS="${BLOCKED_EMAIL_DOMAINS:-}"
SERVICE_NAME="${SERVICE_NAME:-subdoc-api}"
SERVICE_ACCOUNT="${SERVICE_ACCOUNT:-subdoc-api@${GCP_PROJECT_ID}.iam.gserviceaccount.com}"
BUILD_SERVICE_ACCOUNT="${BUILD_SERVICE_ACCOUNT:-subdoc-build@${GCP_PROJECT_ID}.iam.gserviceaccount.com}"
REGION="southamerica-east1"
MIN_INSTANCES="${MIN_INSTANCES:-0}"
MAX_INSTANCES="${MAX_INSTANCES:-3}"

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

for account in "${SERVICE_ACCOUNT}" "${BUILD_SERVICE_ACCOUNT}"; do
  if ! gcloud iam service-accounts describe "${account}" \
    --project "${GCP_PROJECT_ID}" >/dev/null 2>&1; then
    echo "Service account ${account} not found." >&2
    echo "Create it first: see 'Service accounts' in backend/README.md." >&2
    exit 1
  fi
done

gcloud run deploy "${SERVICE_NAME}" \
  --project "${GCP_PROJECT_ID}" \
  --region "${REGION}" \
  --source "${repo_root}/backend" \
  --service-account "${SERVICE_ACCOUNT}" \
  --build-service-account "projects/${GCP_PROJECT_ID}/serviceAccounts/${BUILD_SERVICE_ACCOUNT}" \
  --min-instances "${MIN_INSTANCES}" \
  --max-instances "${MAX_INSTANCES}" \
  --cpu-boost \
  --memory 512Mi \
  --allow-unauthenticated \
  --update-env-vars "^|^SPRING_PROFILES_ACTIVE=prod|GOOGLE_CLOUD_PROJECT=${GCP_PROJECT_ID}|APP_AUTH_ALLOWED_EMAIL_DOMAINS=${ALLOWED_EMAIL_DOMAINS}|APP_AUTH_BLOCKED_EMAIL_DOMAINS=${BLOCKED_EMAIL_DOMAINS}${ALLOWED_EMAILS+|APP_AUTH_ALLOWED_EMAILS=${ALLOWED_EMAILS}}"

url="$(gcloud run services describe "${SERVICE_NAME}" --project "${GCP_PROJECT_ID}" \
  --region "${REGION}" --format 'value(status.url)')"
echo "Deployed ${SERVICE_NAME}: ${url}"
echo "Smoke test: curl ${url}/v1/health"
