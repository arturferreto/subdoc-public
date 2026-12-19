import { userDocSchema } from '@/data/firestore/user-doc';
import { subscribeToDocument } from '@/firebase';
import { logger } from '@/services/logger';
import type { UserWatchPort } from '@/services/session';

export function createUserWatch(): UserWatchPort {
  return {
    watch(userId, handlers) {
      return subscribeToDocument(`users/${userId}`, {
        onData(fields) {
          if (!fields) {
            handlers.onChange(null);
            return;
          }
          const parsed = userDocSchema.safeParse(fields);
          if (!parsed.success) {
            return;
          }
          handlers.onChange({
            name: parsed.data.name,
            email: parsed.data.email,
            role: parsed.data.role,
            isActive: parsed.data.is_active,
            photoUrl: parsed.data.photo_url ?? null,
          });
        },
        onError(code) {
          if (code.endsWith('permission-denied')) {
            handlers.onDenied();
            return;
          }
          logger.warn('users listener failed', { code });
        },
      });
    },
  };
}
