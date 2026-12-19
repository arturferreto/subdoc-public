# API

**English** | [Português](pt-BR/api.md)

The full contract, with every field and response, is [`contracts/openapi.yaml`](../contracts/openapi.yaml) (OpenAPI 3.1). This page is the summary.

## Conventions

- JSON in `snake_case`. Dates as `YYYY-MM-DD`, times of day as `HH:mm`, instants in RFC 3339.
- `Authorization: Bearer <Firebase ID token>` on every `/v1` route but the health check. `POST /v1/session` takes the token of someone who has not started a session yet; the others need an active user.
- `If-Match: "<version>"` on every command over an existing record, except the group commands of an absence: the group acceptance, for example, sends the version of each lesson in the body. Without it: 428. With an old version: 412.
- `Idempotency-Key: <uuid>` on `POST /v1/substitutions` and on the confirmation of an import (optional), and on `POST /v1/leaves` (required). The same key with another body answers 422.
- `PATCH` uses JSON Merge Patch. An unknown field is refused.
- `PATCH` and the commands return the new state of the record.

## Errors

Every error is `application/problem+json` (RFC 9457):

```json
{
  "type": "urn:subdoc:problem:schedule-conflict",
  "title": "Conflito de horário",
  "status": 409,
  "code": "SCHEDULE_CONFLICT",
  "detail": "technical text in English",
  "trace_id": "..."
}
```

- Clients decide by `code`, never by the text. The catalog is in [domain-types.md](domain-types.md#errors).
- `VALIDATION_ERROR` and the rule errors may bring `errors[]`, with `field`, `code` and `message`.
- `SCHEDULE_CONFLICT` and `DEPENDENT_SUBSTITUTION_EXISTS` bring `conflicts[]`, with what conflicts, when and with whom.

`APP_VERSION_UNSUPPORTED` (426) is in the contract, and the app has the "update required" screen for it. The app sends `X-App-Version`, but the API does not check a minimum version yet, so it never answers it.

## Routes

### Platform and session

| Route | Who | What it does |
| --- | --- | --- |
| `GET /v1/health` | Public | API and Firestore state, and the build version |
| `POST /v1/session` | Firebase token | Starts the session: the access checks and the link of the account |
| `GET /v1/me` | User | The current user |
| `POST /v1/me/terms-acceptance` | User | Records the version of the terms accepted |
| `PUT`, `DELETE /v1/me/devices/{installation_id}` | User | Registers or removes the phone for push |
| `GET /v1/me/achievements` | User | Own achievements, level and progress |
| `POST /v1/me/achievements/celebrated` | User | Marks achievements as already shown |
| `POST /v1/notifications/read-all` | User | Marks every notification as read |

### Substitutions

| Route | What it does |
| --- | --- |
| `GET /v1/substitutions` | History, search and filters, paged by cursor |
| `POST /v1/substitutions` | Creates |
| `POST /v1/substitutions/validate` | Checks a draft and writes nothing |
| `POST /v1/substitutions/candidates` | Who could substitute, or swap, and who is busy |
| `GET /v1/substitutions/{id}` | Detail |
| `PATCH /v1/substitutions/{id}` | Edits |
| `PUT`, `DELETE /v1/substitutions/{id}/substitute` | Sets, changes or removes the substitute |
| `PUT /v1/substitutions/{id}/justification` | Edits the justification |
| `POST /v1/substitutions/{id}/accept`, `/decline`, `/withdraw`, `/volunteer`, `/cancel`, `/reopen` | Commands |
| `GET /v1/teachers/{id}/schedule-occurrences` | The teacher's real lessons in a period of up to 30 days |

Every active user can call them. Who may do what on each substitution is in [business-rules.md](business-rules.md#what-each-person-can-do).

### Absences

| Route | What it does |
| --- | --- |
| `POST /v1/leaves` | Records the lessons of a period |
| `POST /v1/leaves/{id}/accept` | Accepts several lessons |
| `POST /v1/leaves/{id}/cancel` | Cancels the open lessons |
| `PUT /v1/leaves/{id}/justification` | Edits the justification of the open lessons |

### Management (ADMIN)

| Route | What it does |
| --- | --- |
| `POST /v1/users`, `PATCH /v1/users/{id}` | Authorizes and edits users |
| `GET /v1/users/{id}/deactivation-impact` | What deactivating them would do |
| `POST /v1/users/{id}/reset-access` | Unlinks the Firebase account |
| `POST`, `PATCH` on `/v1/courses`, `/classes`, `/subjects`, `/subject-offerings`, `/time-slots`, `/teaching-schedules`, `/academic-terms`, `/calendar-events` | Records. The app reads them from Firestore |
| `GET /v1/{record}/{id}/deactivation-impact` | How many substitutions use the record (all but terms and events) |
| `GET /v1/dashboard`, `/v1/dashboard/pending` | Indicators and pending items |
| `GET /v1/exports/substitutions/summary`, `/substitutions.csv` | Count and CSV |
| `POST /v1/imports`, `GET /v1/imports/{id}`, `GET .../rows`, `POST .../confirm` | CSV import |
| `GET /v1/import-templates/{type}` | CSV template |

### Jobs (Cloud Scheduler)

`POST /internal/jobs/tick` and `POST /internal/jobs/daily-reminder`. See [architecture.md](architecture.md#scheduled-jobs).

## Changing the contract

1. Edit `contracts/openapi.yaml`.
2. Run `npm run gen:api` in `app/` and commit the result.
3. Change the backend. For a new error code, update `ProblemCode` or `FieldErrorCode` and its title in `messages.properties`. The tests fail if they differ from the contract.
4. Deploy the API before the app that needs it.

Installed APKs do not update by themselves, so a change must not break the older ones: add optional fields, and do not remove or rename. The app ignores a notification type it does not know.
