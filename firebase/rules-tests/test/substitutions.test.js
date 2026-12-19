import { after, before, beforeEach, describe, test } from 'node:test';
import { readFileSync } from 'node:fs';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  collection,
  doc,
  getDoc,
  getDocs,
  query,
  setDoc,
  setLogLevel,
  where,
} from 'firebase/firestore';

setLogLevel('silent');

const USERS = {
  ana: { email: 'ana@school.example', uid: 'uid-ana', role: 'TEACHER', is_active: true },
  bia: { email: 'bia@school.example', uid: 'uid-bia', role: 'TEACHER', is_active: true },
  cid: { email: 'cid@school.example', uid: 'uid-cid', role: 'TEACHER', is_active: true },
  old: { email: 'old@school.example', uid: 'uid-old', role: 'TEACHER', is_active: true },
  adm: { email: 'adm@school.example', uid: 'uid-adm', role: 'ADMIN', is_active: true },
  off: { email: 'off@school.example', uid: 'uid-off', role: 'TEACHER', is_active: false },
};

const SUBSTITUTION = {
  requester_id: 'ana',
  substitute_teacher_id: 'bia',
  participant_ids: ['ana', 'bia'],
  week_starts: ['2026-10-12'],
  status: 'WAITING_CONFIRMATION',
  substitution_date: '2026-10-14',
};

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
    await setDoc(doc(db, 'substitutions/s1'), SUBSTITUTION);
    await setDoc(doc(db, 'substitutions/s1/private/details'), {
      justification: 'Consulta médica',
      reader_ids: ['ana', 'bia'],
    });
    await setDoc(doc(db, 'substitutions/s1/events/e1'), { event_type: 'CREATED' });
    await setDoc(doc(db, 'substitutions/s1/releases/r1'), {
      kind: 'DECLINED',
      teacher_id: 'old',
      reason: 'Tenho reunião',
      reader_ids: ['ana', 'old'],
    });
    await setDoc(doc(db, 'schedule_locks/teacher_ana_2026-10-14'), { entries: [] });
    await setDoc(doc(db, 'idempotency_keys/ana_k'), { substitution_id: 's1' });
    await setDoc(doc(db, 'maintenance_tasks/t1'), { type: 'REVALIDATE', status: 'DONE' });
    await setDoc(doc(db, 'achievements/ana'), { user_id: 'ana', unlocked: {}, stale: false });
    await setDoc(doc(db, 'achievement_releases/v1'), { users: 3 });
    await setDoc(doc(db, 'import_jobs/j1'), { import_type: 'COURSES', status: 'VALIDATED' });
    await setDoc(doc(db, 'import_jobs/j1/rows/00000002'), { row_number: 2, has_errors: false });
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

describe('substitutions', () => {
  test('every valid user reads the card, which has no justification', async () => {
    for (const id of ['ana', 'cid', 'adm']) {
      const card = await assertSucceeds(getDoc(doc(signedIn(id), 'substitutions/s1')));
      if ('justification' in card.data()) throw new Error('the card has the justification');
    }
  });

  test('the week view query is allowed', async () => {
    const week = query(
      collection(signedIn('cid'), 'substitutions'),
      where('week_starts', 'array-contains', '2026-10-12'),
      where('status', 'in', ['PENDING_SUBSTITUTE', 'WAITING_CONFIRMATION', 'CONFIRMED', 'COMPLETED']),
    );
    await assertSucceeds(getDocs(week));
  });

  test('an inactive user reads nothing', async () => {
    await assertFails(getDoc(doc(signedIn('off'), 'substitutions/s1')));
  });

  test('no client writes a substitution', async () => {
    await assertFails(setDoc(doc(signedIn('adm'), 'substitutions/s2'), SUBSTITUTION));
    await assertFails(setDoc(doc(signedIn('ana'), 'substitutions/s1'), { status: 'CANCELLED' }));
  });
});

describe('the justification in private/details (M-02)', () => {
  test('the requester, the substitute and an ADMIN read it', async () => {
    for (const id of ['ana', 'bia', 'adm']) {
      await assertSucceeds(getDoc(doc(signedIn(id), 'substitutions/s1/private/details')));
    }
  });

  test('another teacher and a removed substitute do not', async () => {
    for (const id of ['cid', 'old', 'off']) {
      await assertFails(getDoc(doc(signedIn(id), 'substitutions/s1/private/details')));
    }
  });

  test('nobody lists it or writes it', async () => {
    await assertFails(getDocs(collection(signedIn('adm'), 'substitutions/s1/private')));
    await assertFails(
      setDoc(doc(signedIn('ana'), 'substitutions/s1/private/details'), {
        justification: 'x',
        reader_ids: ['ana', 'cid'],
      }),
    );
  });
});

describe('the reason of a decline or withdrawal in releases (P35)', () => {
  test('the requester, its author and an ADMIN read it', async () => {
    for (const id of ['ana', 'old', 'adm']) {
      await assertSucceeds(getDoc(doc(signedIn(id), 'substitutions/s1/releases/r1')));
    }
    await assertSucceeds(
      getDocs(
        query(
          collection(signedIn('ana'), 'substitutions/s1/releases'),
          where('reader_ids', 'array-contains', 'ana'),
        ),
      ),
    );
    await assertSucceeds(getDocs(collection(signedIn('adm'), 'substitutions/s1/releases')));
  });

  test('the next substitute, another teacher and an inactive user do not', async () => {
    for (const id of ['bia', 'cid', 'off']) {
      await assertFails(getDoc(doc(signedIn(id), 'substitutions/s1/releases/r1')));
    }
    await assertFails(getDocs(collection(signedIn('ana'), 'substitutions/s1/releases')));
  });

  test('nobody writes it', async () => {
    await assertFails(
      setDoc(doc(signedIn('adm'), 'substitutions/s1/releases/r2'), {
        kind: 'DECLINED',
        reader_ids: ['ana'],
      }),
    );
  });
});

describe('server-only documents', () => {
  test('events, schedule locks, idempotency keys, maintenance tasks and imports are never readable', async () => {
    for (const path of [
      'substitutions/s1/events/e1',
      'schedule_locks/teacher_ana_2026-10-14',
      'idempotency_keys/ana_k',
      'maintenance_tasks/t1',
      'import_jobs/j1',
      'import_jobs/j1/rows/00000002',
    ]) {
      await assertFails(getDoc(doc(signedIn('adm'), path)));
      await assertFails(getDoc(doc(signedIn('ana'), path)));
    }
  });

  test('achievements belong to the API: not even their owner reads or writes them (V-03)', async () => {
    for (const path of ['achievements/ana', 'achievement_releases/v1']) {
      for (const user of ['ana', 'adm']) {
        await assertFails(getDoc(doc(signedIn(user), path)));
        await assertFails(setDoc(doc(signedIn(user), path), { stale: false }));
      }
    }
    await assertFails(getDocs(collection(signedIn('ana'), 'achievements')));
  });
});
