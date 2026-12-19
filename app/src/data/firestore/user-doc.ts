import { z } from 'zod';

import type { ManagedUser } from '@/domain/models/user';
import { logger } from '@/services/logger';

export const userDocSchema = z.object({
  name: z.string(),
  email: z.string(),
  role: z.enum(['TEACHER', 'ADMIN']),
  is_active: z.boolean(),
  photo_url: z.string().nullable().optional(),
});

export type UserDoc = z.infer<typeof userDocSchema>;

const timestamp = z
  .custom<{ toDate: () => Date }>(
    (value) =>
      typeof value === 'object' &&
      value !== null &&
      typeof (value as { toDate?: unknown }).toDate === 'function',
  )
  .transform((value) => value.toDate());

export const managedUserDocSchema = userDocSchema.extend({
  last_login_at: timestamp.nullable().optional(),
  firebase_uid: z.string().nullable().optional(),
  version: z.number().int(),
});

export function toManagedUser(id: string, fields: unknown): ManagedUser | null {
  const parsed = managedUserDocSchema.safeParse(fields);
  if (!parsed.success) {
    logger.warn('malformed users document skipped', { id });
    return null;
  }
  const doc = parsed.data;
  return {
    id,
    name: doc.name,
    email: doc.email,
    role: doc.role,
    isActive: doc.is_active,
    photoUrl: doc.photo_url ?? null,
    lastLoginAt: doc.last_login_at ?? null,
    linked: Boolean(doc.firebase_uid),
    version: doc.version,
  };
}
