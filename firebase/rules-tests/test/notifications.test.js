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
  limit,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  setLogLevel,
  Timestamp,
  updateDoc,
  where,
} from 'firebase/firestore';

setLogLevel('silent');

const USERS = {
  ana: { email: 'ana@school.example', uid: 'uid-ana', role: 'TEACHER', is_active: true },
  bia: { email: 'bia@school.example', uid: 'uid-bia', role: 'TEACHER', is_active: true },
  off: { email: 'off@school.example', uid: 'uid-off', role: 'TEACHER', is_active: false },
};

const UNREAD = {
  user_id: 'ana',
  substitution_id: 's1',
  type: 'SUBSTITUTE_REQUESTED',
  title: 'Indicação para substituir',
  message: 'João Silva · Qua, 14/10 · 08:20–09:10 · Física · 1º Ano',
  is_read: false,
  read_at: null,
  created_at: Timestamp.fromDate(new Date('2026-10-14T13:00:00Z')),
  expires_at: Timestamp.fromDate(new Date('2027-10-14T13:00:00Z')),
  delivery: { push_status: 'SENT', attempts: 1, next_attempt_at: null, last_error_code: null },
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
    await setDoc(doc(db, 'notifications/n1'), UNREAD);
    await setDoc(doc(db, 'notifications/n2'), { ...UNREAD, user_id: 'off' });
    await setDoc(doc(db, 'devices/inst-1'), {
      user_id: 'ana',
      fcm_token: 'token',
      platform: 'ANDROID',
    });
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

describe('notifications', () => {
  test('the owner reads their own, with the queries of the tab and of its counter', async () => {
    const db = signedIn('ana');
    await assertSucceeds(getDoc(doc(db, 'notifications/n1')));
    await assertSucceeds(
      getDocs(
        query(
          collection(db, 'notifications'),
          where('user_id', '==', 'ana'),
          orderBy('created_at', 'desc'),
        ),
      ),
    );
    await assertSucceeds(
      getDocs(
        query(
          collection(db, 'notifications'),
          where('user_id', '==', 'ana'),
          where('is_read', '==', false),
          limit(99),
        ),
      ),
    );
  });

  test('another user, a query without the owner filter and an inactive owner read nothing', async () => {
    await assertFails(getDoc(doc(signedIn('bia'), 'notifications/n1')));
    await assertFails(getDocs(collection(signedIn('bia'), 'notifications')));
    await assertFails(getDoc(doc(signedIn('off'), 'notifications/n2')));
  });

  test('the owner marks an unread one as read, with the server time, only once', async () => {
    const mine = doc(signedIn('ana'), 'notifications/n1');
    await assertSucceeds(updateDoc(mine, { is_read: true, read_at: serverTimestamp() }));
    await assertFails(updateDoc(mine, { is_read: true, read_at: serverTimestamp() }));
  });

  test('any other write is denied', async () => {
    const mine = doc(signedIn('ana'), 'notifications/n1');
    await assertFails(
      updateDoc(mine, { is_read: true, read_at: serverTimestamp(), title: 'Outro título' }),
    );
    await assertFails(updateDoc(mine, { is_read: true, read_at: Timestamp.fromMillis(0) }));
    await assertFails(updateDoc(mine, { is_read: true }));
    await assertFails(
      updateDoc(doc(signedIn('bia'), 'notifications/n1'), {
        is_read: true,
        read_at: serverTimestamp(),
      }),
    );
    await assertFails(setDoc(doc(signedIn('ana'), 'notifications/n3'), UNREAD));
    await assertFails(deleteDoc(mine));
  });
});

describe('devices', () => {
  test('no client reads or writes a device, not even its owner', async () => {
    await assertFails(getDoc(doc(signedIn('ana'), 'devices/inst-1')));
    await assertFails(getDocs(collection(signedIn('ana'), 'devices')));
    await assertFails(
      setDoc(doc(signedIn('ana'), 'devices/inst-2'), { user_id: 'ana', fcm_token: 'other' }),
    );
  });
});
