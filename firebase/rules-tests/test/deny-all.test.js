import { after, before, beforeEach, describe, test } from 'node:test';
import { readFileSync } from 'node:fs';
import {
  assertFails,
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
} from 'firebase/firestore';

setLogLevel('silent');

const SEEDED_DOCUMENTS = ['system/health', 'substitutions/s1', 'users/u1', 'courses/c1'];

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
    for (const path of SEEDED_DOCUMENTS) {
      await setDoc(doc(db, path), { seeded: true });
    }
  });
});

after(async () => {
  await testEnv?.cleanup();
});

const clients = {
  'an unauthenticated client': () => testEnv.unauthenticatedContext(),
  'a signed-in Google user': () =>
    testEnv.authenticatedContext('u1', {
      email: 'teacher@example.edu',
      email_verified: true,
      app_user_id: 'u1',
      firebase: { sign_in_provider: 'google.com' },
    }),
};

for (const [name, context] of Object.entries(clients)) {
  describe(`${name}`, () => {
    for (const path of SEEDED_DOCUMENTS) {
      test(`cannot read ${path}`, async () => {
        await assertFails(getDoc(doc(context().firestore(), path)));
      });

      test(`cannot write ${path}`, async () => {
        const db = context().firestore();
        await assertFails(setDoc(doc(db, path), { changed: true }));
        await assertFails(deleteDoc(doc(db, path)));
      });
    }

    test('cannot list a collection', async () => {
      await assertFails(getDocs(collection(context().firestore(), 'substitutions')));
    });

    test('cannot create a new document', async () => {
      await assertFails(setDoc(doc(context().firestore(), 'notifications/n1'), { is_read: false }));
    });
  });
}
