import AsyncStorage from '@react-native-async-storage/async-storage';

import { createAsyncStorageAdapter } from '../storage-adapter';

describe('createAsyncStorageAdapter', () => {
  it('still opens from a user cached before the terms existed, with no acceptance', async () => {
    await AsyncStorage.setItem(
      'session.me.v1',
      JSON.stringify({
        id: 'user-1',
        name: 'Ana Teste',
        email: 'ana@school.example',
        role: 'TEACHER',
        isActive: true,
        photoUrl: null,
        canSubstitute: true,
        hasSchedule: true,
      }),
    );

    await expect(createAsyncStorageAdapter().loadMe()).resolves.toMatchObject({
      id: 'user-1',
      termsAcceptance: null,
    });
  });
});
