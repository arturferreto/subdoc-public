import { clearFirestoreData, connectFirestoreToEmulator } from '@/firebase';

import type { AppConfig } from './config';
import { clearPickedFiles } from './pick-file';
import { clearSharedFiles } from './share-file';

export function createLocalDataCleaner(
  config: Pick<AppConfig, 'firebaseEmulatorHost'>,
  clearMemory: () => void = () => undefined,
) {
  return async function clearLocalFirebaseData(): Promise<void> {
    clearMemory();
    clearSharedFiles();
    clearPickedFiles();
    await clearFirestoreData();
    if (config.firebaseEmulatorHost) {
      connectFirestoreToEmulator(config.firebaseEmulatorHost);
    }
  };
}
