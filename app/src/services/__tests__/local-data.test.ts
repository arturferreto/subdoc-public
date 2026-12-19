import { clearFirestoreData, connectFirestoreToEmulator } from '@/firebase';

import { createLocalDataCleaner } from '../local-data';
import { clearPickedFiles } from '../pick-file';
import { clearSharedFiles } from '../share-file';

jest.mock('../share-file', () => ({ clearSharedFiles: jest.fn() }));
jest.mock('../pick-file', () => ({ clearPickedFiles: jest.fn() }));
jest.mock('@/firebase', () => ({
  clearFirestoreData: jest.fn(async () => undefined),
  connectFirestoreToEmulator: jest.fn(),
}));

describe('createLocalDataCleaner', () => {
  beforeEach(() => jest.clearAllMocks());

  it('reconnects Firestore to the emulator after clearing it (terminate drops the setting)', async () => {
    await createLocalDataCleaner({ firebaseEmulatorHost: '127.0.0.1' })();

    expect(clearFirestoreData).toHaveBeenCalled();
    expect(connectFirestoreToEmulator).toHaveBeenCalledWith('127.0.0.1');
    const clearOrder = (clearFirestoreData as jest.Mock).mock.invocationCallOrder[0]!;
    const connectOrder = (connectFirestoreToEmulator as jest.Mock).mock.invocationCallOrder[0]!;
    expect(connectOrder).toBeGreaterThan(clearOrder);
  });

  it('also empties the in-memory caches, which may hold justifications (M-02)', async () => {
    const clearMemory = jest.fn();

    await createLocalDataCleaner({ firebaseEmulatorHost: null }, clearMemory)();

    expect(clearMemory).toHaveBeenCalled();
  });

  it('removes the files made to share, which may hold justifications (M-02)', async () => {
    await createLocalDataCleaner({ firebaseEmulatorHost: null })();

    expect(clearSharedFiles).toHaveBeenCalled();
    expect(clearPickedFiles).toHaveBeenCalled();
  });

  it('does not touch the emulator settings against the real project', async () => {
    await createLocalDataCleaner({ firebaseEmulatorHost: null })();

    expect(clearFirestoreData).toHaveBeenCalled();
    expect(connectFirestoreToEmulator).not.toHaveBeenCalled();
  });
});
