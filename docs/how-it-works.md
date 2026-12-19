# How it works

**English** | [Português](pt-BR/how-it-works.md)

SubDoc organizes the lessons a teacher cannot give. A teacher asks for a substitute on the phone, the app shows who is free at that time, the colleague accepts, and everyone concerned follows the result in real time.

## Who uses it

| Role | What they do |
| --- | --- |
| **TEACHER** | Asks for substitutions of their own lessons, answers the requests they receive, volunteers for lessons without a substitute, and follows the week and the history |
| **ADMIN** | Everything a teacher does, plus: acts on behalf of teachers, keeps the records (users, courses, classes, subjects, timetable, calendar), imports and exports spreadsheets, and reads the dashboard |

Nobody signs up on their own. An ADMIN authorizes each person by e-mail, and the person signs in with their institutional Google account. The first ADMIN of an environment is created by a one-off job (see [production.md](production.md)).

## The two ways to cover a lesson

- **Activity application** (`ACTIVITY_APPLICATION`): a free colleague applies the activities the absent teacher left. Whoever records it declares that the activities exist. It may start without a substitute, to be found later.
- **Class swap** (`CLASS_SWAP`): two teachers of the **same class** trade lessons. Each gives their own subject in the other's time slot, on two dates at most 27 days apart. It always starts with the other teacher and their lesson already chosen.

## The life of a substitution

```mermaid
stateDiagram-v2
  [*] --> PENDING_SUBSTITUTE: created without a substitute
  [*] --> WAITING_CONFIRMATION: created with a substitute
  PENDING_SUBSTITUTE --> WAITING_CONFIRMATION: a substitute is set
  PENDING_SUBSTITUTE --> CONFIRMED: a free teacher volunteers
  WAITING_CONFIRMATION --> CONFIRMED: accepted
  WAITING_CONFIRMATION --> PENDING_SUBSTITUTE: declined, or substitute removed
  CONFIRMED --> PENDING_SUBSTITUTE: withdrawn, or substitute removed
  CONFIRMED --> WAITING_CONFIRMATION: edited, or substitute changed
  CONFIRMED --> COMPLETED: the last lesson ended (automatic)
  COMPLETED --> WAITING_CONFIRMATION: edited by an ADMIN
  COMPLETED --> PENDING_SUBSTITUTE: substitute removed by an ADMIN
  PENDING_SUBSTITUTE --> CANCELLED: cancelled
  WAITING_CONFIRMATION --> CANCELLED: cancelled
  CONFIRMED --> CANCELLED: cancelled
  COMPLETED --> CANCELLED: cancelled by an ADMIN
  CANCELLED --> WAITING_CONFIRMATION: reopened with the substitute
  CANCELLED --> PENDING_SUBSTITUTE: reopened without one
```

| Status | In the app |
| --- | --- |
| `PENDING_SUBSTITUTE` | Aguardando substituto |
| `WAITING_CONFIRMATION` | Aguardando confirmação |
| `CONFIRMED` | Confirmada |
| `COMPLETED` | Concluída |
| `CANCELLED` | Cancelada |

Nobody marks a substitution as done: a job that runs every 15 minutes completes it after its last lesson ends. A substitution is never deleted, only cancelled. The exact conditions are in [business-rules.md](business-rules.md).

## A typical request, step by step

1. Ana opens **Nova substituição** and picks a date. The app asks the API for her real lessons on that day, with the calendar and the confirmed swaps applied.
2. She chooses the lesson and the time slots, writes the justification and confirms the activity declaration.
3. The app asks the API for the candidates. The free ones come first, and the busy ones say why.
4. She picks Bia and records it. In one transaction the API checks every rule again, writes the substitution, reserves the time of Ana, of Bia and of the class, and writes the notifications.
5. Right after the commit, Bia's phone gets the push. She opens the detail and accepts.
6. Ana gets the push of the acceptance, and her screen, which listens to Firestore, changes to "Confirmada" by itself.
7. On the day, both get a reminder at 06:30, and Bia gets another one up to one hour before the lesson.
8. After the lesson, the job completes the substitution and updates the achievements of the people in it.

## Other things the app does

- **Multi-day absence:** one form for up to 30 days. The app finds every lesson of the period, the teacher decides each one, and each person notified gets one grouped notice. Every lesson is still an ordinary substitution.
- **"Posso substituir":** when a lesson is left without a substitute, the teachers who are free at that time are told, and the first one to take it gets it.
- **Review required:** when a change of the timetable, the calendar or a record breaks a future substitution, it gets a badge and the people involved are told.
- **Achievements:** 14 private achievements and four levels for those who substitute. There is no ranking, and nobody sees a colleague's.
- **Dashboard, CSV export and CSV import** for the ADMINs.
- **Terms of use and privacy:** each user accepts them before using the app, and again when they change.

## The screens

| Area | Screens |
| --- | --- |
| Access | Session check, login, access denied, access disabled, notification permission, terms acceptance, update required |
| Main tabs | Início (the week), Histórico (search and filters), Gestão (ADMIN), Notificações, Perfil |
| Substitution | Detail, new and edit (4 steps), choice of teacher, choice of swap lesson, and the sheets to accept, decline, withdraw, cancel, reopen and volunteer |
| Absence | Wizard (period, justification, lessons, summary), detail, cancel |
| Profile | Account, notifications, achievements, terms of use |
| Management | Dashboard, users, courses, classes and their subjects, subjects, time slots, timetable, academic terms, calendar, import, export |

The app is in Brazilian Portuguese, and the code and the API are in English.
