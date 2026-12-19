import { after, before, beforeEach, describe, test } from 'node:test';
import { readFileSync } from 'node:fs';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  query,
  setDoc,
  setLogLevel,
  updateDoc,
  where,
} from 'firebase/firestore';

setLogLevel('silent');

const USERS = {
  ana: { email: 'ana@school.example', uid: 'uid-ana', role: 'TEACHER', is_active: true },
  adm: { email: 'adm@school.example', uid: 'uid-adm', role: 'ADMIN', is_active: true },
  off: { email: 'off@school.example', uid: 'uid-off', role: 'TEACHER', is_active: false },
};

const RECORDS = {
  'courses/c1': { name: 'Informática', acronym: 'INF', is_active: true, version: 1 },
  'courses/c2': { name: 'Turismo', acronym: 'TUR', is_active: false, version: 2 },
  'classes/k1': {
    course_id: 'c1',
    course_name: 'Informática',
    name: '1º Ano',
    year: 2026,
    semester: null,
    is_active: true,
    version: 1,
  },
  'subjects/s1': { name: 'Física', is_active: true, version: 1 },
  'subject_offerings/k1__s1': {
    class_id: 'k1',
    subject_id: 's1',
    course_id: 'c1',
    class_name: '1º Ano',
    subject_name: 'Física',
    is_active: true,
    version: 1,
  },
  'teacher_assignments/ana__k1__s1': {
    teacher_id: 'ana',
    subject_offering_id: 'k1__s1',
    course_id: 'c1',
    class_id: 'k1',
    subject_id: 's1',
    is_active: true,
    version: 1,
  },
  'time_slots/t1': {
    name: '1º período',
    shift: 'MORNING',
    start_time: '07:30',
    end_time: '08:20',
    order: 1,
    is_active: true,
    version: 1,
  },
  'academic_terms/2026_2': {
    year: 2026,
    semester: 2,
    start_date: '2026-07-27',
    end_date: '2026-12-18',
    is_active: true,
    version: 1,
  },
  'calendar_events/e1': {
    type: 'HOLIDAY',
    start_date: '2026-11-02',
    end_date: '2026-11-02',
    description: 'Feriado',
    follows_weekday: null,
    is_active: true,
    version: 1,
  },
  'teaching_schedules/l1': {
    teacher_id: 'ana',
    subject_offering_id: 'k1__s1',
    time_slot_id: 't1',
    weekday: 'MONDAY',
    valid_from: null,
    valid_until: null,
    class_id: 'k1',
    course_id: 'c1',
    subject_id: 's1',
    start_time: '07:30',
    end_time: '08:20',
    is_active: true,
    version: 1,
  },
  'grid_locks/teacher_ana_MONDAY': { entries: [] },
  'unique_keys/course_acronym__x': { kind: 'course_acronym', value: 'inf', owner_id: 'c1' },
};

const READABLE = [
  'courses',
  'classes',
  'subjects',
  'subject_offerings',
  'time_slots',
  'academic_terms',
  'calendar_events',
  'teaching_schedules',
];

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: 'demo-subdoc',
    firestore: {
      rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8'),
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    for (const [id, user] of Object.entries(USERS)) {
      await setDoc(doc(db, `users/${id}`), {
        name: id,
        email: user.email,
        role: user.role,
        is_active: user.is_active,
        firebase_uid: user.uid,
        version: 1,
      });
    }
    for (const [path, data] of Object.entries(RECORDS)) {
      await setDoc(doc(db, path), data);
    }
  });
});

after(async () => {
  await testEnv?.cleanup();
});

function signedIn(id) {
  const user = USERS[id];
  return testEnv
    .authenticatedContext(user.uid, {
      email: user.email,
      email_verified: true,
      app_user_id: id,
      firebase: { sign_in_provider: 'google.com' },
    })
    .firestore();
}

for (const id of ['ana', 'adm']) {
  describe(`a valid ${USERS[id].role}`, () => {
    test('reads and lists every academic record collection', async () => {
      const db = signedIn(id);
      for (const name of READABLE) {
        await assertSucceeds(getDocs(collection(db, name)));
      }
      await assertSucceeds(getDoc(doc(db, 'courses/c1')));
      await assertSucceeds(getDoc(doc(db, 'classes/k1')));
      await assertSucceeds(getDoc(doc(db, 'subjects/s1')));
      await assertSucceeds(getDoc(doc(db, 'subject_offerings/k1__s1')));
      await assertFails(getDoc(doc(db, 'teacher_assignments/ana__k1__s1')));
      await assertSucceeds(getDoc(doc(db, 'time_slots/t1')));
      await assertSucceeds(getDoc(doc(db, 'academic_terms/2026_2')));
      await assertSucceeds(getDoc(doc(db, 'calendar_events/e1')));
      await assertSucceeds(getDoc(doc(db, 'teaching_schedules/l1')));
    });

    test('reads inactive records too', async () => {
      await assertSucceeds(getDoc(doc(signedIn(id), 'courses/c2')));
    });

    test('runs the class picker query of a course', async () => {
      const db = signedIn(id);
      const picker = query(
        collection(db, 'classes'),
        where('course_id', '==', 'c1'),
        where('is_active', '==', true),
      );
      const result = await assertSucceeds(getDocs(picker));
      if (result.size !== 1) throw new Error(`expected 1 class, got ${result.size}`);
    });

    test('runs the subject picker query of a class', async () => {
      const db = signedIn(id);
      const subjectsOfClass = query(
        collection(db, 'subject_offerings'),
        where('class_id', '==', 'k1'),
        where('is_active', '==', true),
      );
      const result = await assertSucceeds(getDocs(subjectsOfClass));
      if (result.size !== 1) throw new Error(`expected 1 offering, got ${result.size}`);
    });

    test('runs the calendar query of a year', async () => {
      const db = signedIn(id);
      const year = query(
        collection(db, 'calendar_events'),
        where('start_date', '>=', '2026-01-01'),
        where('start_date', '<=', '2026-12-31'),
      );
      const result = await assertSucceeds(getDocs(year));
      if (result.size !== 1) throw new Error(`expected 1 event, got ${result.size}`);
    });

    test('cannot write any academic record', async () => {
      const db = signedIn(id);
      await assertFails(setDoc(doc(db, 'courses/new'), { name: 'X', acronym: 'X' }));
      await assertFails(updateDoc(doc(db, 'courses/c1'), { name: 'Y' }));
      await assertFails(deleteDoc(doc(db, 'classes/k1')));
      await assertFails(updateDoc(doc(db, 'subjects/s1'), { is_active: false }));
      await assertFails(setDoc(doc(db, 'subject_offerings/k1__s2'), { class_id: 'k1' }));
      await assertFails(updateDoc(doc(db, 'time_slots/t1'), { start_time: '07:00' }));
      await assertFails(setDoc(doc(db, 'academic_terms/2027_1'), { year: 2027, semester: 1 }));
      await assertFails(updateDoc(doc(db, 'calendar_events/e1'), { is_active: false }));
      await assertFails(updateDoc(doc(db, 'teaching_schedules/l1'), { weekday: 'FRIDAY' }));
    });

    test('runs the timetable queries of a class and of a teacher', async () => {
      const db = signedIn(id);
      const ofClass = query(
        collection(db, 'teaching_schedules'),
        where('class_id', '==', 'k1'),
        where('is_active', '==', true),
      );
      const ofTeacher = query(
        collection(db, 'teaching_schedules'),
        where('teacher_id', '==', 'ana'),
        where('weekday', '==', 'MONDAY'),
        where('is_active', '==', true),
      );
      for (const lessons of [ofClass, ofTeacher]) {
        const result = await assertSucceeds(getDocs(lessons));
        if (result.size !== 1) throw new Error(`expected 1 lesson, got ${result.size}`);
      }
    });

    test('cannot read or write the grid locks', async () => {
      const db = signedIn(id);
      await assertFails(getDoc(doc(db, 'grid_locks/teacher_ana_MONDAY')));
      await assertFails(getDocs(collection(db, 'grid_locks')));
      await assertFails(setDoc(doc(db, 'grid_locks/class_k1_MONDAY'), { entries: [] }));
    });

    test('cannot read or write the unique keys', async () => {
      const db = signedIn(id);
      await assertFails(getDoc(doc(db, 'unique_keys/course_acronym__x')));
      await assertFails(getDocs(collection(db, 'unique_keys')));
      await assertFails(setDoc(doc(db, 'unique_keys/subject_name__y'), { owner_id: 's9' }));
    });
  });
}

describe('an invalid user cannot read academic records', () => {
  const cases = {
    'an inactive user': () => signedIn('off'),
    'an unauthenticated client': () => testEnv.unauthenticatedContext().firestore(),
    'another domain': () =>
      testEnv
        .authenticatedContext('uid-ana', {
          email: 'ana@gmail.com',
          email_verified: true,
          app_user_id: 'ana',
          firebase: { sign_in_provider: 'google.com' },
        })
        .firestore(),
  };

  for (const [name, db] of Object.entries(cases)) {
    test(name, async () => {
      for (const collectionName of READABLE) {
        await assertFails(getDocs(collection(db(), collectionName)));
      }
      await assertFails(getDoc(doc(db(), 'courses/c1')));
    });
  }
});
