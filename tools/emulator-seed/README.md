# Emulator seed

Fictitious data for local development against the Firebase Emulator Suite. The scripts only talk to the emulator and refuse any project id that does not start with `demo-`.

| Script | Creates |
|---|---|
| `seed-identity.mjs` | `admin@school.example` (ADMIN), `teacher@school.example` and `teacher2@school.example` (TEACHERs) and `inactive@school.example` (inactive TEACHER), with `teacher_directory`, `user_authorizations` and `system/admin_stats` |
| `seed-academic.mjs` | 4 courses, 8 classes, 12 subjects, 16 subject offerings, 14 time slots in 3 shifts (one an old inactive version), the two 2026 terms, and 6 calendar events (recess, holidays and school Saturdays), and a timetable of 13 lessons with its `grid_locks` and the lesson counters of `users` and `teacher_directory` (the ADMIN teaches, so it can substitute), some of them inactive, with the `unique_keys` the API keeps for the natural keys (course acronym, subject name, class course + name + year, time slot shift + start + end). Run it after `seed-identity.mjs`, whose users author and teach them |

```bash
# from firebase/, in one terminal
firebase emulators:start --only auth,firestore --project demo-subdoc

# from the repository root, in another one
node tools/emulator-seed/seed-identity.mjs
node tools/emulator-seed/seed-academic.mjs
```

`school.example` is the allowed domain of the API's `local` profile, and `students.school.example` the blocked one. Sign in on the Auth emulator with any of the seeded e-mails as a Google account; `x@students.school.example` and `x@gmail.com` show the refused-domain cases. Running a seed again resets the documents it wrote, including the link of the seeded users to a Firebase account; records created through the app are kept.

The seeded records use the same natural keys as the API, so creating a course `inf` or a subject ` física ` through the app answers `409 DUPLICATE_RESOURCE`. `emulator.mjs` holds the helpers shared by the scripts.

Variables: `FIRESTORE_EMULATOR_HOST` (default `127.0.0.1:8085`), `SEED_PROJECT_ID` (default `demo-subdoc`) and `SEED_EMAIL_DOMAIN` (default `school.example`).
