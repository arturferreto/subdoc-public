import { z } from 'zod';

import { isAchievementCode } from '@/domain/models/achievement';
import type { AppNotification } from '@/domain/models/notification';
import { logger } from '@/services/logger';

const timestamp = z
  .custom<{ toDate: () => Date }>(
    (value) =>
      typeof value === 'object' &&
      value !== null &&
      typeof (value as { toDate?: unknown }).toDate === 'function',
  )
  .transform((value) => value.toDate());

const notificationDocSchema = z.object({
  substitution_id: z.string(),
  type: z.string(),
  achievement_code: z.string().nullable().optional(),
  leave_id: z.string().nullable().optional(),
  title: z.string(),
  message: z.string(),
  is_read: z.boolean(),
  created_at: timestamp.nullable().optional(),
});

export function toNotification(id: string, fields: unknown): AppNotification | null {
  const parsed = notificationDocSchema.safeParse(fields);
  if (!parsed.success) {
    logger.warn('malformed document skipped', { collection: 'notifications', id });
    return null;
  }
  const doc = parsed.data;
  return {
    id,
    substitutionId: doc.substitution_id,
    type: doc.type,
    achievementCode: isAchievementCode(doc.achievement_code) ? doc.achievement_code : null,
    leaveId: doc.leave_id ?? null,
    title: doc.title,
    message: doc.message,
    isRead: doc.is_read,
    createdAt: doc.created_at ?? null,
  };
}
