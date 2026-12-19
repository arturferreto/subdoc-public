# Business rules

**English** | [Português](pt-BR/business-rules.md)

The rules the API enforces. Codes in parentheses, such as (M-07), are the ids of the original decisions; they also appear in the contract and in some error messages, and [decisions.md](decisions.md) explains them.

All dates and times are in `America/Sao_Paulo`, from the server's clock and never from the phone's.

## Access

- Only a verified Google account signs in, with an e-mail of an allowed domain (exact match after the last `@`) or of the short list of single addresses (O-07).
- Only people an ADMIN authorized get in. The e-mail is unique and cannot be edited (M-08). A wrong one is solved by deactivating the user and registering another.
- There is always at least one active ADMIN: the last one cannot be deactivated or demoted.
- An ADMIN cannot reset their own access.
- The app asks each user to accept the terms of use and privacy before anything else, and again for a new version (V-09). The API records the acceptance but does not block the other routes without it.

## Who sees what

| Information | Who can see it |
| --- | --- |
| Substitutions, people, lessons, dates, status | Every valid user |
| Justification | Requester, current substitute and ADMINs (M-02) |
| Reason of a decline or withdrawal | Requester, its author and ADMINs (P35) |
| Reason of a cancellation | Every valid user (P35) |
| Achievements | Only their owner (V-03) |
| Dashboard, export, import, management | ADMINs |

## Creating a substitution

- A TEACHER records only their own lessons. An ADMIN may record for any eligible teacher, and then writes the justification and makes the declaration (M-08).
- The date is today or later. Today is always allowed, even after the lesson (M-01). Older ones come only from the import.
- The date must be a school day: not a holiday, a recess or a Sunday, and a Saturday only when it is a registered school Saturday (M-09, P34).
- The lesson must be in the requester's **effective schedule** on that date, for an ADMIN's record too (M-08, P36).
- It has 1 to 12 time slots, without repetition.
- The justification is required, up to 255 characters. The other reasons have up to 1,000.
- An `ACTIVITY_APPLICATION` needs the activity declaration, made again on every edit.
- A `CLASS_SWAP` must be created with its swap side. Only an `ACTIVITY_APPLICATION` may start without a substitute.

### Effective schedule

What a teacher really teaches on a date, computed in this order:

1. On a holiday or a recess there are no lessons.
2. A school Saturday uses the lessons of the weekday it follows.
3. Any other day uses the active lessons of that weekday whose validity covers the date.
4. A lesson the teacher **moved** through a confirmed swap leaves the schedule (P42).
5. A lesson the teacher **received** through a confirmed swap enters it (P43).

The absent teacher is not free at the time of their own absence: only the swap side releases time (P42).

## Who can substitute

- Every active TEACHER, with or without lessons in the timetable, and the active ADMINs who have lessons valid on that date (M-07).
- Never the requester.
- For a swap, only those who teach the same class, according to the timetable (M-03, V-01).
- Whoever declined before can be asked again.

The list shows the free ones first, then the busy ones with the reason. It is only a hint: the write checks again.

## Conflicts

Checked inside the transaction, by overlapping time intervals:

| # | Rule | Code |
| --- | --- | --- |
| 1 | The requester and the substitute are different people | `REQUESTER_IS_SUBSTITUTE` |
| 2 | The requester is in no other substitution at that time | `REQUESTER_SCHEDULE_CONFLICT` |
| 3 | The substitute is in no other substitution at that time | `SUBSTITUTE_SCHEDULE_CONFLICT` |
| 4 | The substitute has no regular lesson at that time, in the effective schedule | `SUBSTITUTE_REGULAR_CLASS_CONFLICT` |
| 5 | The class is in no other teacher's substitution at that time | `CLASS_SCHEDULE_CONFLICT` |
| 6 | The same requester has no other one for the class at that time | `DUPLICATE_SUBSTITUTION` |
| 7 | In a swap, the rules above hold for the swap side too, with the requester in the role of who teaches | Same codes, with `side = SWAP` |

A designated substitute already has the time reserved, before answering.

## Class swap

- Both lessons are of the **same class**; the subjects may differ (M-03).
- The swap lesson must be in the other teacher's effective schedule (P37).
- The swap date is the original date or up to 27 days later (R-06). On the same day, the two lessons cannot overlap.
- The swap side has at most as many time slots as the original. What counts is the number, not the duration (R-01).
- The swap teacher is the one who accepts.
- A decline, a withdrawal or a removal undoes the whole swap side. The substitution goes back to `PENDING_SUBSTITUTE` until the requester picks another teacher **and** lesson.
- It appears in the week of each date, and it is completed after the later of the two lessons.

## What each person can do

"ADMIN" below includes an ADMIN who is also the requester.

| Action | Who | In which status | Result |
| --- | --- | --- | --- |
| Set or change the substitute | Requester, ADMIN | Any but `CANCELLED`; `COMPLETED` only by an ADMIN | `WAITING_CONFIRMATION` |
| Remove the substitute | Requester, ADMIN | Same as above | `PENDING_SUBSTITUTE` |
| Edit lesson, date, time slots, kind or swap | Requester, ADMIN | Same as above | `WAITING_CONFIRMATION` with a substitute, `PENDING_SUBSTITUTE` without one |
| Edit the justification | Only the requester | Any but `COMPLETED` and `CANCELLED` | Same status |
| Accept | Designated substitute, or an ADMIN for them | `WAITING_CONFIRMATION` | `CONFIRMED` |
| Decline, with a reason | Same as above | `WAITING_CONFIRMATION` | `PENDING_SUBSTITUTE` |
| Withdraw, with a reason | Only the substitute, before the first time slot starts (P31) | `CONFIRMED` | `PENDING_SUBSTITUTE` |
| Volunteer | A free TEACHER who is not the requester, before the first time slot starts | `PENDING_SUBSTITUTE`, not a swap | `CONFIRMED` |
| Cancel, with a reason | Requester, ADMIN | Any but `CANCELLED`; `COMPLETED` only by an ADMIN | `CANCELLED` |
| Reopen | Requester, ADMIN | `CANCELLED`, dated today or later | `WAITING_CONFIRMATION` or `PENDING_SUBSTITUTE` |
| Change the requester | Nobody (M-08) | — | — |
| Complete | Only the job | `CONFIRMED`, after its last lesson | `COMPLETED` |

Details:

- Accepting and declining remain possible after the date. A late acceptance is completed by the next run of the job.
- Editing a past substitution keeps its date; a new date must be today or later (R-05).
- Any relevant edit of a confirmed substitution asks for a new acceptance. So does an ADMIN's correction of a completed one (M-06).
- Reopening checks every rule again. If only the substitute, or the swap side, no longer fits, it reopens without them and says so (`substitute_dropped`) (M-04, P38).

## Dependencies between substitutions

A confirmed swap moves lessons, so another substitution may be possible only because of it. For example, Maria moved her Friday lesson in a swap, and then, free on Friday, accepted to substitute João. João's substitution **depends** on the swap.

While such a dependent exists, the swap cannot be undone: changing it, withdrawing from it and cancelling it answer 409 `DEPENDENT_SUBSTITUTION_EXISTS`, with the list of dependents (P41). This holds for ADMINs too, and a completed dependent still counts. The dependent must be solved first. Accepting, editing the justification and the automatic completion are never blocked.

The one exception is the deactivation of a user, which is never blocked (P44). The substitutions left without their swap get the review badge.

## Review required

A future substitution is checked again after the change of a lesson, a calendar event or a time slot, and after a record it uses is deactivated or reactivated (M-12, P40). If it no longer passes:

- it keeps its status and gets the "Revisão necessária" badge, with the reason;
- the requester, the substitute and the ADMINs are told;
- the badge clears by itself when the substitution is edited or passes again, and also on completion;
- it blocks nothing: the substitution is still completed (P33).

## Deactivating a user

Their access ends at once, their sessions are revoked and their devices are removed. Then, for each open substitution that has not started (M-13, P39):

- if they are the requester, it is cancelled with the reason `REQUESTER_DEACTIVATED`;
- if they are the substitute, they leave it and it goes back to `PENDING_SUBSTITUTE`.

Before confirming, the ADMIN sees how many will be affected.

## Multi-day absence

- A period of up to 30 days, starting today or later, with at most 200 lessons (V-04).
- The lessons come from the effective schedule of the period. Days without lessons are skipped, and school Saturdays count.
- One justification and one activity declaration cover them all.
- Every lesson needs a decision: a substitute, a swap, or "Definir depois". A swap cannot give back a lesson inside the same period.
- Each lesson is an ordinary substitution, recorded in its own transaction. One that fails does not stop the others:
  - a conflict of the requester or of the class leaves that lesson out;
  - a substitute who can no longer take it is left out, and the lesson is recorded without one;
  - a swap that cannot be made becomes an activity application without a substitute.
- Accepting, cancelling and changing the justification can be done for the whole group, with one result per lesson. Accepting as a group is only for the substitute, and changing the justification only for the requester.
- Cancelling the group skips the lessons already completed or cancelled.
- The period cannot be changed afterwards.

## "Posso substituir"

Every time a lesson is left without a substitute (created without one, declined, withdrawn, removed, reopened without one, or the substitute deactivated), the API tells the teachers who are free at that time (V-10):

- only for an activity application that has not started, on a school day;
- not to the requester, to whoever did the action, to whoever just left that lesson, nor to ADMINs, who have their own notice;
- only to teachers with a device on app version 1.1.0 or newer;
- grouped in one notice for an absence.

The first to take it gets it, **already confirmed**. The others who try see that it is taken. The whole feature is off until `APP_VOLUNTEER_BROADCAST_ENABLED=true`.

## Achievements

- They count completed substitutions recorded in the app, on either side of a swap. Imported ones do not count (V-03).
- Levels count time slots, not substitutions.
- They are evaluated by the job, after each completion. A level or an achievement already reached is never lost.
- `PLANNER` is for the requester who recorded their own request. The others are for those who take lessons.
- What the existing history already gave when the feature was released was unlocked without a notification.

## Notifications

Push only, plus the list inside the app. Nobody is notified of their own action (N-03), and inactive users get nothing. A person who is both participant and ADMIN gets a single notice per event.

| Event | Who is told | Type |
| --- | --- | --- |
| Created with a substitute | Substitute | `SUBSTITUTE_REQUESTED` |
| | ADMINs | `ADMIN_NEW_SUBSTITUTION` |
| Created without one | ADMINs | `ADMIN_PENDING_SUBSTITUTE` |
| Created by an ADMIN for a teacher | Requester | `SUBSTITUTION_CREATED_FOR_YOU` |
| Substitute set or changed | New substitute | `SUBSTITUTE_REQUESTED` |
| | Previous substitute | `SUBSTITUTE_REMOVED` |
| | Requester, if an ADMIN did it | `SUBSTITUTION_UPDATED` |
| Substitute removed | The one removed, and the requester if an ADMIN did it | `SUBSTITUTE_REMOVED` |
| | ADMINs | `ADMIN_PENDING_SUBSTITUTE` |
| Edited | Substitute, and the requester if an ADMIN did it | `SUBSTITUTION_UPDATED` |
| Accepted | Requester | `SUBSTITUTE_ACCEPTED` |
| Declined | Requester | `SUBSTITUTE_DECLINED` |
| | ADMINs | `ADMIN_PENDING_SUBSTITUTE` |
| Accepted or declined by an ADMIN for the substitute | Substitute | `ACTED_ON_YOUR_BEHALF` |
| Withdrawn | Requester and ADMINs | `SUBSTITUTE_WITHDRAWN` |
| Cancelled | Requester and substitute, and the ADMINs if it had no substitute | `SUBSTITUTION_CANCELLED` |
| Reopened with the substitute | Substitute | `SUBSTITUTE_REQUESTED` |
| Reopened without one | ADMINs | `ADMIN_PENDING_SUBSTITUTE` |
| Reopened by an ADMIN | Requester | `SUBSTITUTION_REOPENED` |
| Review required | Requester, substitute and ADMINs | `REVIEW_REQUIRED` |
| Requester deactivated | Substitute | `SUBSTITUTION_AUTO_CANCELLED` |
| Substitute deactivated | Requester | `SUBSTITUTE_REMOVED` |
| | ADMINs | `ADMIN_PENDING_SUBSTITUTE` |
| Left without a substitute | Free teachers | `SUBSTITUTE_NEEDED` |
| Taken by a volunteer | Requester and ADMINs | `SUBSTITUTE_VOLUNTEERED` |
| 06:30 of the day, if confirmed | Requester and substitute | `DAILY_REMINDER` |
| Up to 1 hour before, if confirmed | Whoever will teach | `SUBSTITUTION_STARTING_SOON` |
| Something unlocked | The person | `ACHIEVEMENT_UNLOCKED`, or `LEVEL_UP` when only the level is new |

- An edit of the justification and the automatic completion notify nobody.
- The one-hour reminder is written by the 15-minute job, so it normally arrives 60 to 45 minutes before. It is not sent for lessons that start at 07:45 or earlier, because the 06:30 one is close enough, and it waits until 15 minutes after the confirmation.
- A push that fails is tried again by the job, up to 5 attempts in all. The wait starts at 15 minutes and doubles each time.
- A group action on an absence sends one notice per person, not one per lesson.

## Timetable and calendar

- A teacher cannot be in two lessons at once, nor can a class have two teachers at once, considering the weekday, the time interval and the validity period (M-11).
- Regular lessons are Monday to Friday. Saturday lessons exist only through a school Saturday.
- There are at most two terms a year. They do not overlap, and the first ends before the second starts.
- A school Saturday is a single day, must fall on a Saturday, and cannot coincide with a holiday or a recess.
- Changing the times of a time slot already in use creates a new version and deactivates the old one, so the past keeps its times.
- Courses (acronym), subjects (name), classes (course + name + year) and time slots (shift + times) are unique. Case and extra spaces do not matter, and inactive ones count.

## History

- Every valid user can search it, by teacher, course, class, subject, status, kind and date range. The week view also comes from the same data.
- It is ordered from the newest to the oldest, and it filters by the original date.
- Searching by teacher finds the current participants, not those who declined or left.
- Names are the ones of the time.

## Dashboard

- The reference is the original date. A swap counts as one, and cancelled ones do not count.
- Week, month and year compare with the previous period. A semester uses the registered terms and compares with the previous one. A custom range compares with the same length right before it.
- Without any registered term, the semester view answers `ACADEMIC_TERM_NOT_CONFIGURED`.

## CSV export

UTF-8 with BOM and `;` as separator, so that Excel in Portuguese opens it directly. Oldest first, with Portuguese headers and labels. It includes the justification, because only ADMINs can export, and the cancelled ones unless the filter leaves them out.

## CSV import

1. The ADMIN picks the type, downloads the template and sends the file (up to 10 MB and 5,000 lines).
2. The API checks every line, against the database and against the lines above it, and writes nothing.
3. The app shows the count and the errors by line and column.
4. The ADMIN confirms. If any line is invalid, nothing is written. If the writing stops midway, confirming again continues without duplicating (P18).

| Type | Columns |
| --- | --- |
| `USERS` | `name`, `email`, `role` |
| `COURSES` | `name`, `acronym` |
| `SUBJECTS` | `name` |
| `TIME_SLOTS` | `name`, `shift`, `start_time`, `end_time`, `order` |
| `ACADEMIC_CALENDAR` | `record_type`, `year`, `semester`, `start_date`, `end_date`, `description`, `follows_weekday` |
| `CLASSES` | `course_acronym`, `name`, `year`, `semester` |
| `SUBJECT_OFFERINGS` | `course_acronym`, `class_name`, `class_year`, `subject_name` |
| `TEACHING_SCHEDULES` | `teacher_email`, `course_acronym`, `class_name`, `class_year`, `subject_name`, `weekday`, `shift`, `start_time`, `end_time`, `valid_from`, `valid_until` |
| `LEGACY_SUBSTITUTIONS` | `requester_email`, `course_acronym`, `class_name`, `class_year`, `subject_name`, `date`, `shift`, `time_slots`, `substitution_type`, `substitute_email`, `swap_subject_name`, `swap_date`, `swap_time_slots`, `status`, `justification`, `cancellation_reason` |

- A line whose key exists updates only the descriptive fields. An import never deactivates nor reactivates a record.
- Old substitutions are dated before today and are only `COMPLETED` or `CANCELLED`. They are not checked for conflicts, reserve nothing and notify nobody (P19).
