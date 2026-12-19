import { after, before, beforeEach, describe, test } from 'node:test';
import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';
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
  setDoc,
  setLogLevel,
  updateDoc,
} from 'firebase/firestore';

setLogLevel('silent');

const USERS = {
  ana: { email: 'ana@school.example', uid: 'uid-ana', role: 'TEACHER', is_active: true },
  adm: { email: 'adm@school.example', uid: 'uid-adm', role: 'ADMIN', is_active: true },
  off: { email: 'off@school.example', uid: 'uid-off', role: 'TEACHER', is_active: false },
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
        terms_acceptance: { version: '1.0', accepted_at: new Date() },
      });
      await setDoc(doc(db, `users/${id}/terms_acceptances/t1`), { version: '1.0' });
      await setDoc(doc(db, `teacher_directory/${id}`), {
        name: id,
        email: user.email,
        is_active: user.is_active,
      });
    }
    await setDoc(doc(db, 'user_authorizations/ana@school.example'), { user_id: 'ana' });
    await setDoc(doc(db, 'system/admin_stats'), { active_admin_count: 1 });
  });
});

after(async () => {
  await testEnv?.cleanup();
});

function signedIn(id, overrides = {}) {
  const user = USERS[id];
  const { uid = user.uid, ...claims } = overrides;
  return testEnv
    .authenticatedContext(uid, {
      email: user.email,
      email_verified: true,
      app_user_id: id,
      firebase: { sign_in_provider: 'google.com' },
      ...claims,
    })
    .firestore();
}

describe('a valid TEACHER', () => {
  test('reads their own users document', async () => {
    await assertSucceeds(getDoc(doc(signedIn('ana'), 'users/ana')));
  });

  test("cannot read another user's users document", async () => {
    await assertFails(getDoc(doc(signedIn('ana'), 'users/adm')));
  });

  test('cannot list users', async () => {
    await assertFails(getDocs(collection(signedIn('ana'), 'users')));
  });

  test('reads and lists the teacher directory', async () => {
    const db = signedIn('ana');
    await assertSucceeds(getDoc(doc(db, 'teacher_directory/adm')));
    await assertSucceeds(getDocs(collection(db, 'teacher_directory')));
  });

  test('cannot write users, the directory or the authorizations', async () => {
    const db = signedIn('ana');
    await assertFails(updateDoc(doc(db, 'users/ana'), { role: 'ADMIN' }));
    await assertFails(updateDoc(doc(db, 'users/ana'), { terms_acceptance: { version: '1.0' } }));
    await assertFails(setDoc(doc(db, 'users/new'), { role: 'ADMIN', is_active: true }));
    await assertFails(deleteDoc(doc(db, 'users/ana')));
    await assertFails(updateDoc(doc(db, 'teacher_directory/ana'), { name: 'x' }));
    await assertFails(setDoc(doc(db, 'user_authorizations/x@school.example'), { user_id: 'x' }));
  });

  test('cannot read or write the history of the terms acceptances (C-40)', async () => {
    const db = signedIn('ana');
    await assertFails(getDocs(collection(db, 'users/ana/terms_acceptances')));
    await assertFails(getDoc(doc(db, 'users/ana/terms_acceptances/t1')));
    await assertFails(setDoc(doc(db, 'users/ana/terms_acceptances/new'), { version: '1.0' }));
    await assertFails(deleteDoc(doc(db, 'users/ana/terms_acceptances/t1')));
  });

  test('cannot read the e-mail index or the admin counter', async () => {
    const db = signedIn('ana');
    await assertFails(getDoc(doc(db, 'user_authorizations/ana@school.example')));
    await assertFails(getDoc(doc(db, 'system/admin_stats')));
  });
});

describe('a valid ADMIN', () => {
  test('reads and lists every user', async () => {
    const db = signedIn('adm');
    await assertSucceeds(getDoc(doc(db, 'users/ana')));
    await assertSucceeds(getDocs(collection(db, 'users')));
  });

  test('still cannot write users', async () => {
    await assertFails(updateDoc(doc(signedIn('adm'), 'users/ana'), { is_active: false }));
    await assertFails(
      updateDoc(doc(signedIn('adm'), 'users/ana'), { terms_acceptance: { version: '1.0' } }),
    );
  });

  test('reads the last acceptance in the user document, not the history (C-40)', async () => {
    const db = signedIn('adm');
    const user = await assertSucceeds(getDoc(doc(db, 'users/ana')));
    assert.equal(user.get('terms_acceptance.version'), '1.0');
    await assertFails(getDocs(collection(db, 'users/ana/terms_acceptances')));
  });
});

describe('an invalid user is denied every read', () => {
  const cases = {
    'a student-domain account': () =>
      signedIn('ana', { email: 'ana@students.school.example' }),
    'another domain': () => signedIn('ana', { email: 'ana@gmail.com' }),
    'an unverified e-mail': () => signedIn('ana', { email_verified: false }),
    'another sign-in provider': () => signedIn('ana', { firebase: { sign_in_provider: 'password' } }),
    'a token without the app_user_id claim': () => signedIn('ana', { app_user_id: null }),
    'a claim pointing to a missing user': () => signedIn('ana', { app_user_id: 'ghost' }),
    'an inactive user': () => signedIn('off'),
    'a Firebase account that is not the linked one': () => signedIn('ana', { uid: 'uid-other' }),
    'an unauthenticated client': () => testEnv.unauthenticatedContext().firestore(),
  };

  for (const [name, db] of Object.entries(cases)) {
    test(name, async () => {
      await assertFails(getDoc(doc(db(), 'users/ana')));
      await assertFails(getDoc(doc(db(), 'teacher_directory/ana')));
      await assertFails(getDocs(collection(db(), 'teacher_directory')));
    });
  }

  test('an ADMIN claim cannot be forged: the role comes from the database', async () => {
    await assertFails(getDoc(doc(signedIn('ana', { role: 'ADMIN' }), 'users/adm')));
  });
});

describe('e-mail equality instead of a domain regex', () => {
  async function seedUser(id, data) {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      await setDoc(doc(context.firestore(), `users/${id}`), {
        name: id,
        role: 'TEACHER',
        is_active: true,
        version: 1,
        ...data,
      });
    });
  }

  function token(uid, claims) {
    return testEnv
      .authenticatedContext(uid, {
        email_verified: true,
        firebase: { sign_in_provider: 'google.com' },
        ...claims,
      })
      .firestore();
  }

  test('an unverified e-mail is denied', async () => {
    await assertFails(getDoc(doc(signedIn('ana', { email_verified: false }), 'users/ana')));
  });

  test('email_verified as the string "true" is denied', async () => {
    await assertFails(getDoc(doc(signedIn('ana', { email_verified: 'true' }), 'users/ana')));
  });

  test('a token without e-mail is denied', async () => {
    const db = token('uid-ana', { app_user_id: 'ana' });
    await assertFails(getDoc(doc(db, 'users/ana')));
  });

  test('a Google account renamed after the link is denied', async () => {
    const db = signedIn('ana', { email: 'ana.silva@school.example' });
    await assertFails(getDoc(doc(db, 'users/ana')));
    await assertFails(getDoc(doc(db, 'teacher_directory/adm')));
  });

  test('a claim pointing to another user, with your own uid, is denied', async () => {
    await assertFails(getDoc(doc(signedIn('ana', { app_user_id: 'adm' }), 'users/adm')));
  });

  test('a users document never linked (firebase_uid null) is denied', async () => {
    await seedUser('fresh', { email: 'fresh@school.example', firebase_uid: null });
    const db = token('uid-fresh', { email: 'fresh@school.example', app_user_id: 'fresh' });
    await assertFails(getDoc(doc(db, 'users/fresh')));
  });

  test('a token e-mail in upper case is allowed', async () => {
    const db = signedIn('ana', { email: 'ANA@School.Example' });
    await assertSucceeds(getDoc(doc(db, 'users/ana')));
  });

  test('a users e-mail stored in upper case is denied (the API stores it normalized)', async () => {
    await seedUser('upper', { email: 'UPPER@school.example', firebase_uid: 'uid-upper' });
    const db = token('uid-upper', { email: 'upper@school.example', app_user_id: 'upper' });
    await assertFails(getDoc(doc(db, 'users/upper')));
  });

  test('a users document with a foreign domain is allowed (accepted risk)', async () => {
    await seedUser('foreign', { email: 'eve@gmail.com', firebase_uid: 'uid-eve' });
    const db = token('uid-eve', { email: 'eve@gmail.com', app_user_id: 'foreign' });
    await assertSucceeds(getDoc(doc(db, 'users/foreign')));
  });
});

describe('deactivation', () => {
  test('denies the next read right after the users document changes', async () => {
    const db = signedIn('ana');
    await assertSucceeds(getDoc(doc(db, 'teacher_directory/adm')));

    await testEnv.withSecurityRulesDisabled(async (context) => {
      await updateDoc(doc(context.firestore(), 'users/ana'), { is_active: false });
    });

    await assertFails(getDoc(doc(db, 'teacher_directory/adm')));
    await assertFails(getDoc(doc(db, 'users/ana')));
  });
});
