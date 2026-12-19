import { z } from 'zod';

import type { Release, Substitution, TimeSlotSnapshot } from '@/domain/models/substitution';
import { logger } from '@/services/logger';

const timestamp = z
  .custom<{ toDate: () => Date }>(
    (value) =>
      typeof value === 'object' &&
      value !== null &&
      typeof (value as { toDate?: unknown }).toDate === 'function',
  )
  .transform((value) => value.toDate());

const optionalTimestamp = timestamp.nullable().optional();
const optionalText = z.string().nullable().optional();

const slotSchema = z.object({
  time_slot_id: z.string(),
  name: z.string(),
  shift: z.enum(['MORNING', 'AFTERNOON', 'EVENING']),
  start_time: z.string(),
  end_time: z.string(),
  order: z.number(),
});

function toSlots(slots: z.infer<typeof slotSchema>[]): TimeSlotSnapshot[] {
  return slots
    .map((slot) => ({
      id: slot.time_slot_id,
      name: slot.name,
      shift: slot.shift,
      startTime: slot.start_time,
      endTime: slot.end_time,
      order: slot.order,
    }))
    .sort((a, b) => a.startTime.localeCompare(b.startTime));
}

const classSwapSchema = z.object({
  swap_subject_offering_id: z.string(),
  swap_subject_id: z.string(),
  swap_subject_name: z.string(),
  swap_date: z.string(),
  swap_time_slots: z.array(slotSchema),
});

const dependentSchema = z.object({
  substitution_id: z.string(),
  teacher_name: z.string(),
  substitution_date: z.string(),
  start_time: z.string(),
  end_time: z.string(),
  class_name: z.string(),
  requester_id: optionalText,
  requester_name: optionalText,
  substitute_id: optionalText,
  substitute_name: optionalText,
  status: z
    .enum(['PENDING_SUBSTITUTE', 'WAITING_CONFIRMATION', 'CONFIRMED', 'COMPLETED', 'CANCELLED'])
    .nullable()
    .optional(),
});

export const substitutionDocSchema = z.object({
  status: z.enum([
    'PENDING_SUBSTITUTE',
    'WAITING_CONFIRMATION',
    'CONFIRMED',
    'COMPLETED',
    'CANCELLED',
  ]),
  substitution_type: z.enum(['CLASS_SWAP', 'ACTIVITY_APPLICATION']),
  requester_id: z.string(),
  requester_name: z.string(),
  substitute_teacher_id: optionalText,
  substitute_teacher_name: optionalText,
  created_by_id: z.string(),
  created_by_name: z.string(),
  subject_offering_id: z.string(),
  course_id: z.string(),
  course_name: z.string(),
  class_id: z.string(),
  class_name: z.string(),
  subject_id: z.string(),
  subject_name: z.string(),
  substitution_date: z.string(),
  time_slots: z.array(slotSchema),
  class_swap: classSwapSchema.nullable().optional(),
  dependents: z.array(dependentSchema).optional(),
  activity_declared_by_id: optionalText,
  participant_ids: z.array(z.string()),
  version: z.number().int(),
  created_at: optionalTimestamp,
  updated_at: optionalTimestamp,
  reopened_at: optionalTimestamp,
  reopened_by_name: optionalText,
  cancelled_at: optionalTimestamp,
  cancelled_by_name: optionalText,
  cancellation_reason: optionalText,
  cancellation_reason_code: optionalText,
  confirmed_by_id: optionalText,
  confirmed_by_name: optionalText,
  review_required: z.boolean().optional(),
  review_reason_code: optionalText,
  review_side: z.enum(['MAIN', 'SWAP']).nullable().optional(),
  leave: z
    .object({ id: z.string(), start_date: z.string(), end_date: z.string() })
    .nullable()
    .optional()
    .catch(null),
  origin: optionalText,
});

export function toSubstitution(id: string, fields: unknown): Substitution | null {
  const parsed = substitutionDocSchema.safeParse(fields);
  if (!parsed.success) {
    logger.warn('malformed document skipped', { collection: 'substitutions', id });
    return null;
  }
  const doc = parsed.data;
  return {
    id,
    version: doc.version,
    status: doc.status,
    type: doc.substitution_type,
    requesterId: doc.requester_id,
    requesterName: doc.requester_name,
    substituteId: doc.substitute_teacher_id ?? null,
    substituteName: doc.substitute_teacher_name ?? null,
    createdById: doc.created_by_id,
    createdByName: doc.created_by_name,
    offeringId: doc.subject_offering_id,
    courseId: doc.course_id,
    courseName: doc.course_name,
    classId: doc.class_id,
    className: doc.class_name,
    subjectId: doc.subject_id,
    subjectName: doc.subject_name,
    date: doc.substitution_date,
    timeSlots: toSlots(doc.time_slots),
    classSwap: doc.class_swap
      ? {
          offeringId: doc.class_swap.swap_subject_offering_id,
          subjectId: doc.class_swap.swap_subject_id,
          subjectName: doc.class_swap.swap_subject_name,
          date: doc.class_swap.swap_date,
          timeSlots: toSlots(doc.class_swap.swap_time_slots),
        }
      : null,
    dependents: (doc.dependents ?? [])
      .filter((dependent) => dependent.status !== 'CANCELLED')
      .map((dependent) => ({
        substitutionId: dependent.substitution_id,
        teacherName: dependent.teacher_name,
        date: dependent.substitution_date,
        startTime: dependent.start_time,
        endTime: dependent.end_time,
        className: dependent.class_name,
        requesterId: dependent.requester_id ?? null,
        requesterName: dependent.requester_name ?? null,
        substituteId: dependent.substitute_id ?? null,
        substituteName: dependent.substitute_name ?? null,
        status: dependent.status ?? null,
      })),
    activityDeclaredById: doc.activity_declared_by_id ?? null,
    participantIds: doc.participant_ids,
    createdAt: doc.created_at ?? null,
    updatedAt: doc.updated_at ?? null,
    reopenedAt: doc.reopened_at ?? null,
    reopenedByName: doc.reopened_by_name ?? null,
    cancelledAt: doc.cancelled_at ?? null,
    cancelledByName: doc.cancelled_by_name ?? null,
    cancellationReason: doc.cancellation_reason ?? null,
    cancellationReasonCode: doc.cancellation_reason_code ?? null,
    origin: doc.origin === 'IMPORT' ? 'IMPORT' : 'APP',
    confirmedById: doc.confirmed_by_id ?? null,
    confirmedByName: doc.confirmed_by_name ?? null,
    reviewRequired: doc.review_required ?? false,
    reviewReasonCode: doc.review_reason_code ?? null,
    reviewSide: doc.review_side ?? null,
    leave: doc.leave
      ? { id: doc.leave.id, startDate: doc.leave.start_date, endDate: doc.leave.end_date }
      : null,
  };
}

const releaseDocSchema = z.object({
  kind: z.enum(['DECLINED', 'WITHDRAWN']),
  teacher_id: z.string(),
  teacher_name: z.string(),
  reason: z.string(),
  released_at: timestamp,
  acted_by_name: optionalText,
});

export function toRelease(id: string, fields: unknown): Release | null {
  const parsed = releaseDocSchema.safeParse(fields);
  if (!parsed.success) {
    logger.warn('malformed document skipped', { collection: 'releases', id });
    return null;
  }
  const doc = parsed.data;
  return {
    kind: doc.kind,
    teacherId: doc.teacher_id,
    teacherName: doc.teacher_name,
    reason: doc.reason,
    releasedAt: doc.released_at,
    actedByName: doc.acted_by_name ?? null,
  };
}

export function toJustification(fields: unknown): string | null {
  const parsed = z.object({ justification: z.string() }).safeParse(fields);
  return parsed.success ? parsed.data.justification : null;
}
