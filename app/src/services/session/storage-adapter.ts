import AsyncStorage from '@react-native-async-storage/async-storage';
import { z } from 'zod';

import type { Me } from '@/domain/models/me';

import type { SessionStoragePort } from './types';

const ME_KEY = 'session.me.v1';
const NOTIFICATION_PROMPT_KEY = 'session.notificationPromptSeen.v1';

const meSchema = z.object({
  id: z.string(),
  name: z.string(),
  email: z.string(),
  role: z.enum(['TEACHER', 'ADMIN']),
  isActive: z.boolean(),
  photoUrl: z.string().nullable(),
  canSubstitute: z.boolean(),
  hasSchedule: z.boolean(),
  termsAcceptance: z
    .object({ version: z.string(), acceptedAt: z.string() })
    .nullable()
    .default(null),
}) satisfies z.ZodType<Me>;

export function createAsyncStorageAdapter(): SessionStoragePort {
  return {
    async loadMe() {
      try {
        const raw = await AsyncStorage.getItem(ME_KEY);
        if (!raw) {
          return null;
        }
        const parsed = meSchema.safeParse(JSON.parse(raw));
        return parsed.success ? parsed.data : null;
      } catch {
        return null;
      }
    },
    async saveMe(me) {
      if (me) {
        await AsyncStorage.setItem(ME_KEY, JSON.stringify(me));
      } else {
        await AsyncStorage.removeItem(ME_KEY);
      }
    },
    async hasSeenNotificationPrompt() {
      return (await AsyncStorage.getItem(NOTIFICATION_PROMPT_KEY)) === '1';
    },
    async markNotificationPromptSeen() {
      await AsyncStorage.setItem(NOTIFICATION_PROMPT_KEY, '1');
    },
  };
}
