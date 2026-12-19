# Data model (Firestore)

**English** | [Português](pt-BR/data-model.md)

Firestore Standard, Native mode, database `(default)`, in `southamerica-east1`.

## Principles

- Only the API writes. The single exception is marking one's own notification as read.
- Business records are never deleted: they are deactivated (`is_active = false`), and substitutions are cancelled. Only technical documents expire or are removed.
- A substitution keeps a **snapshot** of names and times. Renaming a course does not rewrite the past.
- Calendar dates are text (`YYYY-MM-DD`), times of day are text (`HH:mm`), and only instants are `Timestamp`.
- Business uniqueness comes from deterministic ids or from `unique_keys`, since Firestore has no unique constraint.
- Field names are in `snake_case`, as in the API.

## Collections

| Path | Id | Contents | Read directly by the app |
| --- | --- | --- | --- |
| `users/{id}` | random | Name, e-mail, role, active flag, linked Firebase account, last terms acceptance | The user themselves and ADMINs |
| `users/{id}/terms_acceptances/{id}` | per acceptance | History of the versions accepted | No |
| `teacher_directory/{user_id}` | same as the user | Public projection of the user, for the pickers: `name`, `email`, `photo_url`, `is_active`, `can_substitute`, `has_schedule` | Every valid user |
| `user_authorizations/{email}` | normalized e-mail | The user of that e-mail. Makes the e-mail unique and resolves the login | No |
| `devices/{installation_id}` | installation | `user_id`, `fcm_token`, `platform`, `app_version` | No |
| `courses/{id}` | random | `name`, `acronym` | Every valid user |
| `classes/{id}` | random | `course_id`, `course_name`, `name`, `year`, `semester` | Every valid user |
| `subjects/{id}` | random | `name` | Every valid user |
| `subject_offerings/{class}__{subject}` | deterministic | A subject taught to a class | Every valid user |
| `time_slots/{id}` | random | `name`, `shift`, `start_time`, `end_time`, `order` | Every valid user |
| `teaching_schedules/{id}` | random | One weekly lesson: teacher, offering, weekday, time slot, `valid_from`, `valid_until` | Every valid user |
| `academic_terms/{year}_{semester}` | deterministic | `start_date`, `end_date` | Every valid user |
| `calendar_events/{id}` | random | `type`, dates, `description`, `follows_weekday` | Every valid user |
| `substitutions/{id}` | random | The central document, below | Every valid user |
| `substitutions/{id}/private/details` | fixed | `justification` and its `reader_ids` | Participants and ADMINs |
| `substitutions/{id}/releases/{id}` | random | Each decline or withdrawal, with its reason | Requester, author and ADMINs |
| `substitutions/{id}/events/{id}` | random | Audit trail | No |
| `notifications/{id}` | random, or fixed for reminders | The user's notices and their push delivery | The recipient |
| `achievements/{user_id}` | same as the user | Unlocked achievements, and which were celebrated | No (through the API) |
| `achievement_releases/v1` | fixed | Control of the first evaluation, over the existing history | No |
| `schedule_locks/teacher_{id}_{date}`, `class_{id}_{date}` | deterministic | Occupied intervals of a day | No |
| `grid_locks/teacher_{id}_{weekday}`, `class_{id}_{weekday}` | deterministic | Serializes changes of the weekly timetable | No |
| `unique_keys/{key}` | deterministic | Natural keys of courses, subjects, classes and time slots | No |
| `idempotency_keys/{user}_{key}` | deterministic | Result of a creation, kept for 24 hours | No |
| `maintenance_tasks/{id}` | random | Work left for after the commit | No |
| `substitute_needed_tasks/{id}` | random | Lessons whose free teachers must be told | No |
| `import_jobs/{id}` and `import_jobs/{id}/rows/{n}` | random / line | An import and each line of its file | No |
| `system/admin_stats` | fixed | `active_admin_count`, which protects the last ADMIN | No |
| `system/health` | fixed | Read by the health check | No |

Records that an ADMIN can edit also have `is_active`, `version`, `created_at` and `updated_at`, and who created and updated them.

## `substitutions/{id}`

| Group | Fields |
| --- | --- |
| People | `requester_id`, `requester_name`, `substitute_teacher_id`, `substitute_teacher_name`, `created_by_id`, `created_by_name`, `updated_by_id` |
| Lesson (snapshot) | `subject_offering_id`, `course_id`, `course_name`, `course_acronym`, `class_id`, `class_name`, `class_year`, `class_semester`, `subject_id`, `subject_name` |
| When | `substitution_date`, `time_slots[]` (id, name, shift, times, order), `start_time`, `end_time` |
| Kind and state | `substitution_type`, `status`, `version` |
| Declaration | `has_activity_declaration`, `activity_declared_by_id`, `activity_declared_at` |
| Confirmation | `confirmed_by_id`, `confirmed_by_name`, `confirmed_at` |
| Swap | `class_swap`: `swap_teacher_*`, `swap_subject_offering_id`, `swap_course_*`, `swap_class_*`, `swap_subject_*`, `swap_date`, `swap_time_slots[]`, `swap_start_time`, `swap_end_time`. Null when there is no swap side |
| Absence | `leave`: `id`, `start_date`, `end_date`. Null for a single lesson |
| Review | `review_required`, `review_reason_code`, `review_side`, `review_flagged_at` |
| Dependencies | `dependents[]` and `has_dependents` (on the swap), `relies_on_ids[]` (on whoever depends on it) |
| Cancelling and reopening | `cancelled_at`, `cancelled_by_*`, `cancellation_reason`, `cancellation_reason_code`, `reopened_at`, `reopened_by_*` |
| Origin | `origin` (`APP` or `IMPORT`), `import_job_id` |
| Derived, for the queries | `participant_ids` (search by teacher), `week_starts` (the Mondays of the weeks where it shows, two when a swap spans two weeks), `completes_at` (the instant from which the job completes it) |

The justification is **not** in this document: every valid user can read it, and Security Rules cannot hide a single field.

## `schedule_locks`

Each entry says who is busy, when and why: `substitution_id`, `side`, `role`, `teacher_id`, `requester_id`, `class_id`, `start_time`, `end_time`, `time_slot_id`, `time_slot_name`, `substitution_type`, `subject_offering_id`, `confirmed` and `relies_on_id`. The roles are in [domain-types.md](domain-types.md#lockrole).

What each status reserves:

| Status | Requester | Class | Substitute | Swap side |
| --- | --- | --- | --- | --- |
| `PENDING_SUBSTITUTE` | Yes | Yes | — | — |
| `WAITING_CONFIRMATION` | Yes | Yes | Yes | Yes |
| `CONFIRMED`, `COMPLETED` | Yes, confirmed | Yes, confirmed | Yes, confirmed | Yes, confirmed |
| `CANCELLED` | — | — | — | — |

## Retention (TTL)

Firestore deletes a document some time after its `expires_at`:

| Collection | Kept for |
| --- | --- |
| `notifications` | 12 months |
| `import_jobs` and their `rows` | 30 days |
| `idempotency_keys` | 24 hours |
| `maintenance_tasks` | 12 months after creation, once done |

Substitutions, records and events are kept.

## Indexes

`firebase/firestore.indexes.json` has the 15 composite indexes (most of them for the history filters), the 5 TTL policies and 7 index exemptions, for long texts and nested lists nobody searches. A new query that needs an index fails in the cloud until the index is published, but **works in the emulator**. Publish the indexes before the code that uses them.

## Security Rules

`firebase/firestore.rules` starts from "deny everything". A *valid user* has a verified Google account, the `app_user_id` claim, an active document in `users`, and the same Firebase account and e-mail that this document has. The tests are in `firebase/rules-tests`.
