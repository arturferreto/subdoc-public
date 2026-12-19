# Decisions

**English** | [Português](pt-BR/decisions.md)

## The main choices, and why

| Choice | Why |
| --- | --- |
| The app reads Firestore directly and writes through the API | Screens update in real time and still work when the connection drops, while the rules stay in one place that can be tested |
| Transactions with lock documents per person and day | Firestore has no unique constraints, and two people may ask for the same teacher at once |
| Conflicts by time interval, not by time slot | Courses have different time slots, which overlap |
| Names and times copied into each substitution | The history must show what was true at the time |
| The justification in a separate document | It may hold personal matters, and Security Rules cannot hide one field |
| One contract, with generated types for the app | App and API cannot drift apart without a test failing |
| Push only, without e-mail | One channel was enough, with less to operate |
| An APK installed directly, without app stores | The app serves one campus, and the project had a deadline |
| A 15-minute job instead of exact timers | Simple, safe to repeat and nearly free. The cost is a delay of up to 15 minutes |
| Cloud Run with no instance always on | The cost fell to nearly zero. The cost is a slow first request after an idle time |
| Integration tests on the emulators, without Docker | The same command works on Windows and in CI |
| No institution brand, domain or name in the repository | They belong to the institution. They enter by configuration, at build and deploy time |

## Known limits

- The API does not enforce a minimum app version yet. The contract and the app are ready for it.
- The limit of 60 writes a minute is counted per instance, not in total.
- App Check is not used. An APK outside Google Play does not fit Play Integrity well.
- The period of an absence cannot be changed after it is recorded.
- The emulator does not reproduce how the real Firestore handles contention, so the races were also tested on the dev project (`DevProbe`, in [`backend/README.md`](../backend/README.md#probes-on-dev)).
- Phones only, with a light theme only. The iOS settings were never built or tested.

## Codes used in the contract and in messages

The project was designed in private documents, in Portuguese, where every rule got a code. The contract, some error messages, some test names and the READMEs still cite them, so that a rule can be traced. This is what they mean. A code written as `§19` is a section of the original scope, and you do not need it to understand the text around it.

### Rules approved by the product owner

| Code | Rule |
| --- | --- |
| M-01 | No record for a past date; old ones come only from the import |
| M-02 | The justification is restricted to the participants and the ADMINs |
| M-03 | A swap is only between teachers of the same class |
| M-04 | A cancelled substitution can be reopened |
| M-05 | A decline needs a reason, the substitute may withdraw, and an ADMIN may answer for them |
| M-06 | A completed one that an ADMIN edits asks for a new acceptance |
| M-07 | Who can be a substitute |
| M-08 | A lesson must come from the requester's timetable; the requester and the e-mails cannot be changed |
| M-09 | Academic calendar and terms kept by the ADMIN |
| M-10 | CSV import |
| M-11 | No overlap in the timetable |
| M-12 | "Review required" when the timetable changes |
| M-13 | What happens when a user is deactivated |
| P18, P19 | The import is all or nothing; old substitutions are only completed or cancelled |
| P31 | Withdrawing is possible until the first time slot starts |
| P33 | The review badge clears by itself and does not block the completion |
| P34 | Holidays and recesses block; a school Saturday follows a chosen weekday |
| P35 | Who reads each reason |
| P36 | The requester's timetable also limits an ADMIN acting for them |
| P37 | The swap lesson must be in the swap teacher's timetable |
| P38 | Reopening leaves out a substitute who is no longer available |
| P39 | A deactivation does not touch lessons that have started |
| P40 | Deactivating a record flags the substitutions that use it |
| P41 | A swap that others depend on cannot be undone |
| P42, P43 | A swap releases the lesson that was moved, and adds the one received |
| P44 | A deactivation is never blocked; who depended on the swap is flagged |
| R-01, R-05, R-06 | A swap counts time slots, not minutes; a past one can be edited keeping its date; the swap window is 4 weeks |
| N-02, N-03, N-04 | The reminder is at 06:30; nobody is told of their own action; notices are kept for 12 months |
| DB-01 | How the dashboard counts |
| E-02 | Push only |
| T-01 | Limits of the texts: 255 characters for the justification, 1,000 for the reasons |

One code has two meanings: next to a calendar event, `R-01` is about the years accepted (2000 to 2100) and an event ending at most in the next year.

### Later versions

| Code | What |
| --- | --- |
| V-01 | The timetable alone says who teaches each class; a separate register was removed |
| V-03 | Achievements |
| V-04, V-06 | Multi-day absence, and its entry screen |
| V-07 | Institution brand, only at build time |
| V-09 | Terms of use and privacy |
| V-10 | "Posso substituir" |
| V-11 | Reminder one hour before |

### Technical codes

| Code | What |
| --- | --- |
| C-01 to C-42 | Changes of the contract, in order. The text next to each one says what it is |
| D1 to D8 | Details of the multi-day absence. For example, D4: a lesson whose substitute fails is recorded without one; D5: a swap cannot give back a lesson inside the absence |
| M5-1 to M8-8 | Details settled during the development of swaps (M5), history (M6), notifications (M7) and import (M8) |
| M0 to M9 | The milestones of the development |
| O-02, O-07, O-13 | Login domains of dev; single addresses allowed in production; the app does not filter the Google account picker |
| O-04 | Instances always on in production: first 1, then 0 |
| O-14 | Measurements of the import |
| ADR-011, ADR-015 | The app chooses the text by the error `code`; rule errors use 422 with their own code |
| ARQ-02 | The import is confirmed within a single request |
| ARQ-04 | The emulator does not reproduce the real contention |
| ARQ-07 | The only write the app makes to Firestore is marking a notification as read |
| ARQ-11 | Repeating a command that already worked returns the current state |
| ARQ-13 | A push may arrive twice, so the app drops a repeated one |
| ARQ-16 | In a swap, the swap teacher is the substitute |
| R2-ARQ-05, R2-ARQ-07, R3-ARQ-03, R3-ARQ-08 | Review findings on the same subjects as the text around them |
| S-12, S-14, S-15, S-22, S-27 | A swap starts with its teacher; that teacher accepts; it shows in both weeks; a time slot in use gets a new version; the domain check is exact |
| P-10, D-03, T-04, T-05 | First end-to-end delivery; cold start; code quality tools; tests without Docker |

### Screens

| Code | Screen |
| --- | --- |
| AUTH-01 to AUTH-06 | Session check, login, access denied, access disabled, notification permission, update required |
| SUB-01 to SUB-08 | Week, detail, form, cancel, accept or decline, withdraw, reopen, blocked by a dependent |
| HIS-01, HIS-02 | History, filters |
| NOT-01, PER-01 | Notifications, profile |
| TER-01, TER-02 | Accepting and reading the terms |
| ADM-00 to ADM-13 | Management hub, dashboard, users, courses, classes, subjects, time slots, timetable, import, export, terms, calendar |
