# Domain types

**English** | [Português](pt-BR/domain-types.md)

Every enumerated value of the system, with its meaning. The contract (`contracts/openapi.yaml`) is the source of truth for the values the API exposes.

## People

### Role

| Value | Meaning |
| --- | --- |
| `TEACHER` | Acts on their own lessons |
| `ADMIN` | Manages the records and acts on behalf of teachers |

### The parts people play

- **Requester:** whose lesson is being covered. Never changes after the creation.
- **Substitute:** who covers it. In a swap, it is the swap teacher.
- **Creator:** who recorded it. Differs from the requester when an ADMIN records it on their behalf.
- **Participants:** the requester and the substitute. They can read the justification.
- **`can_substitute`:** an active TEACHER, or an active ADMIN with lessons in the timetable.

## Academic records

| Type | Meaning | Natural key |
| --- | --- | --- |
| Course | Course of the campus | Acronym |
| Class | Group of students of a course | Course + name + year |
| Subject | Subject | Name |
| Subject offering | A subject taught to a class | Class + subject |
| Time slot | A period of the day | Shift + start + end |
| Teaching schedule | A weekly lesson of a teacher | Teacher + offering + weekday + time slot + `valid_from` (in the import) |
| Academic term | One of the two semesters of a year | Year + semester |
| Calendar event | Holiday, recess or school Saturday | Type + dates (in the import) |

### Shift

`MORNING`, `AFTERNOON`, `EVENING`.

### CalendarEventType

| Value | Effect on lessons |
| --- | --- |
| `HOLIDAY` | No lessons on those dates |
| `RECESS` | No lessons on those dates |
| `SCHOOL_SATURDAY` | That Saturday follows the timetable of the weekday in `follows_weekday` |

### RecordKind

The records whose deactivation may affect substitutions: `COURSE`, `SCHOOL_CLASS`, `SUBJECT`, `SUBJECT_OFFERING`, `TIME_SLOT`, `TEACHING_SCHEDULE`.

## Substitutions

### SubstitutionType

| Value | Meaning |
| --- | --- |
| `ACTIVITY_APPLICATION` | The substitute applies the activities left by the requester |
| `CLASS_SWAP` | Two teachers of the same class trade lessons |

### SubstitutionStatus

| Value | In the app | Meaning |
| --- | --- | --- |
| `PENDING_SUBSTITUTE` | Aguardando substituto | Nobody is designated |
| `WAITING_CONFIRMATION` | Aguardando confirmação | Somebody is designated and has not answered |
| `CONFIRMED` | Confirmada | Accepted |
| `COMPLETED` | Concluída | The last lesson ended |
| `CANCELLED` | Cancelada | Cancelled. Can be reopened |

### SubstitutionEventType

The audit trail in `substitutions/{id}/events`:

| Value | When |
| --- | --- |
| `CREATED` | Recorded |
| `UPDATED` | Lesson, date, time slots, kind or swap changed |
| `SUBSTITUTE_CHANGED` | Substitute set, changed or removed |
| `SUBSTITUTE_ACCEPTED`, `SUBSTITUTE_DECLINED` | Answer, by the person or by an ADMIN for them |
| `SUBSTITUTE_WITHDRAWN` | Gave up after accepting |
| `SUBSTITUTE_VOLUNTEERED` | Took it through "Posso substituir" |
| `RECONFIRMATION_REQUIRED` | A confirmed one changed and needs a new acceptance |
| `JUSTIFICATION_UPDATED` | Justification changed |
| `CANCELLED`, `REOPENED`, `COMPLETED` | State changes |
| `REVIEW_REQUIRED`, `REVIEW_RESOLVED` | Review badge set or cleared |

### ScheduleSide

`MAIN` is the original lesson, and `SWAP` is the lesson given back in a swap.

### LockRole

| Value | Whose time, and why |
| --- | --- |
| `REQUESTER` | The requester, absent from their lesson |
| `SUBSTITUTE` | The substitute, covering it |
| `SWAP_REQUESTER` | The requester, giving their lesson on the swap date |
| `SWAP_ABSENT` | The swap teacher, released from the lesson they moved |
| `CLASS` | The class |

### Release.Kind

Why a substitute left: `DECLINED` (before accepting) or `WITHDRAWN` (after accepting).

### ConflictCode

| Value | Meaning |
| --- | --- |
| `REQUESTER_IS_SUBSTITUTE` | The two are the same person |
| `REQUESTER_SCHEDULE_CONFLICT` | The requester is in another substitution at that time |
| `SUBSTITUTE_SCHEDULE_CONFLICT` | The substitute is in another substitution at that time |
| `SUBSTITUTE_REGULAR_CLASS_CONFLICT` | Whoever would teach has a regular lesson at that time |
| `CLASS_SCHEDULE_CONFLICT` | The class is in another teacher's substitution at that time |
| `DUPLICATE_SUBSTITUTION` | The same requester already has one for that class and time |
| `DEPENDENT_SUBSTITUTION` | Another substitution depends on this swap |

### ReviewReasonCode

The first six codes above, plus:

| Value | Meaning |
| --- | --- |
| `LESSON_NOT_IN_REQUESTER_SCHEDULE` | The lesson left the requester's timetable |
| `SWAP_LESSON_NOT_IN_SCHEDULE` | The swap lesson left the swap teacher's timetable |
| `NON_SCHOOL_DAY` | The date became a day without lessons |
| `INACTIVE_REFERENCE` | A record it uses, such as a course or a time slot, was deactivated |
| `DEPENDENCY_LOST` | The swap it depended on was undone by a deactivation |
| `PARTICIPANT_DEACTIVATED` | A participant of a swap was deactivated after the first lesson |

## Absences (leaves)

A leave is not a document of its own: it is the `leave` (id and period) that its substitutions share.

| Type | Values | Meaning |
| --- | --- | --- |
| `LeaveLessonOutcome` | `DONE`, `SKIPPED`, `FAILED` | Result of each lesson in a group command |
| `LeaveLessonDrop` | `SUBSTITUTE`, `SWAP` | What was left out so that the lesson could still be recorded |

## Notifications

`NotificationType` has 20 values. Who receives each one, and when, is in [business-rules.md](business-rules.md#notifications).

| Group | Values |
| --- | --- |
| Asking and answering | `SUBSTITUTE_REQUESTED`, `SUBSTITUTE_ACCEPTED`, `SUBSTITUTE_DECLINED`, `SUBSTITUTE_WITHDRAWN`, `SUBSTITUTE_REMOVED`, `ACTED_ON_YOUR_BEHALF` |
| Changes | `SUBSTITUTION_CREATED_FOR_YOU`, `SUBSTITUTION_UPDATED`, `SUBSTITUTION_CANCELLED`, `SUBSTITUTION_AUTO_CANCELLED`, `SUBSTITUTION_REOPENED`, `REVIEW_REQUIRED` |
| For the ADMINs | `ADMIN_NEW_SUBSTITUTION`, `ADMIN_PENDING_SUBSTITUTE` |
| "Posso substituir" | `SUBSTITUTE_NEEDED`, `SUBSTITUTE_VOLUNTEERED` |
| Reminders | `DAILY_REMINDER`, `SUBSTITUTION_STARTING_SOON` |
| Achievements | `ACHIEVEMENT_UNLOCKED`, `LEVEL_UP` |

`PushStatus`: `PENDING` (to send, or to try again), `SENT`, `FAILED` (gave up), `SKIPPED` (nowhere to send it).

## Achievements

### AchievementLevel

By the number of time slots (periods) taken: `BRONZE` 5, `SILVER` 10, `GOLD` 25, `DIAMOND` 50.

### AchievementCode

| Value | Unlocked by |
| --- | --- |
| `FIRST_SUBSTITUTION` | The first lesson taken |
| `FIRST_SWAP` | The first swap completed |
| `LEVEL_BRONZE`, `LEVEL_SILVER`, `LEVEL_GOLD`, `LEVEL_DIAMOND` | Reaching the level |
| `LIFESAVER` | Taking a lesson that had no substitute |
| `LAST_MINUTE` | Accepting on the very day of the lesson |
| `QUICK_RESPONSE` | Accepting less than 1 hour after being asked |
| `SUPPORT_NETWORK` | Substituting 5 different colleagues |
| `MULTI_COURSE` | Substituting in 3 different courses |
| `ALL_SHIFTS` | Substituting in the three shifts |
| `SATURDAY_CLASS` | Substituting on a school Saturday |
| `PLANNER` | Asking for a substitute 7 or more days ahead |

## Imports

### ImportType

`USERS`, `COURSES`, `SUBJECTS`, `TIME_SLOTS`, `ACADEMIC_CALENDAR`, `CLASSES`, `SUBJECT_OFFERINGS`, `TEACHING_SCHEDULES`, `LEGACY_SUBSTITUTIONS`. This is also a safe order to import them, since the later ones refer to the earlier ones.

### ImportJob.Status

| Value | Meaning |
| --- | --- |
| `VALIDATED` | Every line was checked, and nothing was written |
| `CONFIRMED` | Being written |
| `COMPLETED` | Written |
| `FAILED` | Stopped midway. Confirming again continues from there |

Each line has an action: `CREATE`, `UPDATE` or `SKIP`.

## Background work

| Type | Values |
| --- | --- |
| `MaintenanceTask` type | `REVALIDATE`, `DEACTIVATION_CASCADE` |
| `MaintenanceTask` status | `PENDING`, `DONE` |

## Errors

### ProblemCode

| HTTP | Codes |
| --- | --- |
| 400 | `VALIDATION_ERROR` |
| 401 | `UNAUTHENTICATED` |
| 403 | `EMAIL_DOMAIN_NOT_ALLOWED`, `USER_NOT_AUTHORIZED`, `USER_INACTIVE`, `FORBIDDEN`, `FORBIDDEN_REQUESTER`, `JUSTIFICATION_OWNER_ONLY`, `SUBSTITUTION_COMPLETED`, `NOT_DESIGNATED_SUBSTITUTE` |
| 404 | `NOT_FOUND` |
| 409 | `SCHEDULE_CONFLICT`, `INVALID_STATUS_TRANSITION`, `LAST_ADMIN`, `EMAIL_ALREADY_AUTHORIZED`, `ACCOUNT_LINK_CONFLICT`, `DUPLICATE_RESOURCE`, `INACTIVE_REFERENCE`, `TEACHING_SCHEDULE_CONFLICT`, `ACADEMIC_TERM_CONFLICT`, `IMPORT_HAS_ERRORS`, `DEPENDENT_SUBSTITUTION_EXISTS` |
| 412 | `VERSION_MISMATCH` |
| 413 | `PAYLOAD_TOO_LARGE` |
| 422 | `IDEMPOTENCY_KEY_REUSED`, `DATE_IN_PAST`, `NON_SCHOOL_DAY`, `LESSON_NOT_IN_REQUESTER_SCHEDULE`, `REQUESTER_NOT_ELIGIBLE`, `SUBSTITUTE_NOT_ELIGIBLE`, `SWAP_RULE_VIOLATION`, `ACADEMIC_TERM_NOT_CONFIGURED`, `WITHDRAWAL_DEADLINE_PASSED` |
| 426 | `APP_VERSION_UNSUPPORTED` |
| 428 | `PRECONDITION_REQUIRED` |
| 429 | `RATE_LIMITED` |
| 500 | `INTERNAL_ERROR` |
| 503 | `SERVICE_UNAVAILABLE` |

### FieldErrorCode

Codes of `errors[]`, where each item points to a field: `REQUIRED`, `MAX_LENGTH`, `INVALID_FORMAT`, `INVALID_VALUE`, `UNKNOWN_FIELD`, `DUPLICATE_TIME_SLOT`, `ACTIVITY_DECLARATION_REQUIRED`, `INVALID_EMAIL_DOMAIN`, `START_NOT_BEFORE_END`, `DATE_IN_PAST`, `NON_SCHOOL_DAY`, `LESSON_NOT_IN_REQUESTER_SCHEDULE`, `REQUESTER_NOT_ELIGIBLE`, `SUBSTITUTE_NOT_ELIGIBLE`, `SWAP_DIFFERENT_CLASS`, `SWAP_LESSON_NOT_IN_SCHEDULE`, `SWAP_DATE_TOO_FAR`, `SWAP_TOO_MANY_TIME_SLOTS`, `SWAP_DATE_BEFORE_ORIGINAL`, `SWAP_OVERLAPS_ORIGINAL`, `SCHOOL_SATURDAY_NOT_SATURDAY`, `TERM_DATES_INVALID`.

## App types

`SubstitutionAction`, in `app/src/domain/policies/substitution.ts`, decides which buttons show: `CANCEL`, `REOPEN`, `VIEW_JUSTIFICATION`, `EDIT`, `EDIT_JUSTIFICATION`, `CHANGE_SUBSTITUTE`, `REMOVE_SUBSTITUTE`, `ACCEPT`, `DECLINE`, `WITHDRAW`, `VOLUNTEER`. The same fixtures (`contracts/fixtures/allowed-actions.json`) test this policy and the API.

`SessionState`, in `app/src/services/session/types.ts`, decides which group of screens opens: `checking`, `checkFailed`, `offline`, `signedOut`, `denied`, `disabled`, `updateRequired`, `signedIn`.
