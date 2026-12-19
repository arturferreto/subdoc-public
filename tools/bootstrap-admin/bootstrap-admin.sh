#!/usr/bin/env bash
set -euo pipefail

: "${GCP_PROJECT_ID:?Set GCP_PROJECT_ID}"
: "${ALLOWED_EMAIL_DOMAINS:?Set ALLOWED_EMAIL_DOMAINS to the domains the service allows, comma separated}"
: "${BOOTSTRAP_ADMIN_EMAIL:?Set BOOTSTRAP_ADMIN_EMAIL to the e-mail of the first ADMIN}"
: "${BOOTSTRAP_ADMIN_NAME:?Set BOOTSTRAP_ADMIN_NAME to the name of the first ADMIN}"
SERVICE_NAME="${SERVICE_NAME:-subdoc-api}"
SERVICE_ACCOUNT="${SERVICE_ACCOUNT:-subdoc-api@${GCP_PROJECT_ID}.iam.gserviceaccount.com}"
JOB_NAME="${JOB_NAME:-subdoc-bootstrap-admin}"
REGION="southamerica-east1"

image="$(gcloud run services describe "${SERVICE_NAME}" --project "${GCP_PROJECT_ID}" \
  --region "${REGION}" --format 'value(spec.template.spec.containers[0].image)')"
if [[ -z "${image}" ]]; then
  echo "Service ${SERVICE_NAME} not found: deploy the API first (tools/scripts/deploy.sh)." >&2
  exit 1
fi

delete_job() {
  gcloud run jobs delete "${JOB_NAME}" --project "${GCP_PROJECT_ID}" --region "${REGION}" \
    --quiet || echo "Could not delete the job: run 'gcloud run jobs delete ${JOB_NAME}'." >&2
}
trap delete_job EXIT

gcloud run jobs deploy "${JOB_NAME}" \
  --project "${GCP_PROJECT_ID}" \
  --region "${REGION}" \
  --image "${image}" \
  --service-account "${SERVICE_ACCOUNT}" \
  --max-retries 0 \
  --task-timeout 5m \
  --memory 512Mi \
  --set-env-vars "^|^SPRING_PROFILES_ACTIVE=prod,bootstrap|GOOGLE_CLOUD_PROJECT=${GCP_PROJECT_ID}|APP_AUTH_ALLOWED_EMAIL_DOMAINS=${ALLOWED_EMAIL_DOMAINS}|APP_AUTH_ALLOWED_EMAILS=${ALLOWED_EMAILS:-}|BOOTSTRAP_ADMIN_EMAIL=${BOOTSTRAP_ADMIN_EMAIL}|BOOTSTRAP_ADMIN_NAME=${BOOTSTRAP_ADMIN_NAME}"

gcloud run jobs execute "${JOB_NAME}" --project "${GCP_PROJECT_ID}" --region "${REGION}" --wait
echo "Done. Check the job logs for 'Bootstrap:' (created, promoted or nothing changed)."
