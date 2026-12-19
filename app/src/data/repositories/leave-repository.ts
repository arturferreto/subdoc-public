import { call } from '@/data/api/call';
import type { ApiClient } from '@/data/api/client';
import type { components } from '@/data/api/schema.gen';
import type { LeaveCreated, LeaveLessonResult, LeavePeriod, NewLeave } from '@/domain/models/leave';

import { classSwapBody, toOccurrence } from './substitution-repository';

type ResultDto = components['schemas']['LeaveLessonResult'];

const CREATE_TIMEOUT_MS = 60_000;

export interface LeaveRepository {
  period(teacherId: string, from: string, to: string): Promise<LeavePeriod>;
  create(input: NewLeave, idempotencyKey: string): Promise<LeaveCreated>;
  accept(
    leaveId: string,
    items: readonly { substitutionId: string; version: number }[],
  ): Promise<LeaveLessonResult[]>;
  cancel(leaveId: string, reason: string): Promise<LeaveLessonResult[]>;
  updateJustification(leaveId: string, justification: string): Promise<LeaveLessonResult[]>;
}

export function toLeaveResult(dto: ResultDto): LeaveLessonResult {
  return {
    outcome: dto.outcome,
    substitutionId: dto.substitution_id ?? null,
    dropped: dto.dropped ?? null,
    droppedTeacherName: dto.dropped_teacher_name ?? null,
    problem: dto.problem
      ? {
          code: dto.problem.code,
          validation: {
            conflicts: dto.problem.conflicts,
            fieldErrors: dto.problem.errors.map(({ field, code }) => ({ field, code })),
          },
        }
      : null,
  };
}

export function createLeaveRepository(client: ApiClient): LeaveRepository {
  return {
    async period(teacherId, from, to) {
      const result = await call((signal) =>
        client.GET('/v1/teachers/{teacher_id}/schedule-occurrences', {
          params: {
            path: { teacher_id: teacherId },
            query: { date_from: from, date_to: to, substitute_commitments: true },
          },
          signal,
        }),
      );
      return {
        lessons: result.items.map((item) => ({
          ...toOccurrence(item),
          openSubstitutionId: item.open_substitution_id ?? null,
        })),
        commitments: (result.substitute_commitments ?? []).map((item) => ({
          substitutionId: item.substitution_id,
          status: item.status,
          side: item.side,
          date: item.date,
          startTime: item.start_time,
          endTime: item.end_time,
          subjectName: item.subject_name,
          className: item.class_name,
          teacherName: item.teacher_name,
        })),
      };
    },

    async create(input, idempotencyKey) {
      const result = await call(
        (signal) =>
          client.POST('/v1/leaves', {
            params: { header: { 'Idempotency-Key': idempotencyKey } },
            body: {
              ...(input.requesterId ? { requester_id: input.requesterId } : {}),
              start_date: input.startDate,
              end_date: input.endDate,
              justification: input.justification.trim(),
              has_activity_declaration: true,
              lessons: input.lessons.map((lesson) =>
                lesson.classSwap
                  ? {
                      subject_offering_id: lesson.offeringId,
                      substitution_date: lesson.date,
                      time_slot_ids: lesson.timeSlotIds,
                      substitution_type: 'CLASS_SWAP' as const,
                      class_swap: classSwapBody(lesson.classSwap),
                    }
                  : {
                      subject_offering_id: lesson.offeringId,
                      substitution_date: lesson.date,
                      time_slot_ids: lesson.timeSlotIds,
                      substitution_type: 'ACTIVITY_APPLICATION' as const,
                      substitute_teacher_id: lesson.substituteId,
                    },
              ),
            },
            signal,
          }),
        CREATE_TIMEOUT_MS,
      );
      return {
        leave: result.leave
          ? {
              id: result.leave.id,
              startDate: result.leave.start_date,
              endDate: result.leave.end_date,
            }
          : null,
        results: result.results.map(toLeaveResult),
      };
    },

    async accept(leaveId, items) {
      const result = await call((signal) =>
        client.POST('/v1/leaves/{leave_id}/accept', {
          params: { path: { leave_id: leaveId } },
          body: {
            items: items.map((item) => ({
              substitution_id: item.substitutionId,
              version: item.version,
            })),
          },
          signal,
        }),
      );
      return result.results.map(toLeaveResult);
    },

    async cancel(leaveId, reason) {
      const result = await call((signal) =>
        client.POST('/v1/leaves/{leave_id}/cancel', {
          params: { path: { leave_id: leaveId } },
          body: { cancellation_reason: reason.trim() },
          signal,
        }),
      );
      return result.results.map(toLeaveResult);
    },

    async updateJustification(leaveId, justification) {
      const result = await call((signal) =>
        client.PUT('/v1/leaves/{leave_id}/justification', {
          params: { path: { leave_id: leaveId } },
          body: { justification: justification.trim(), has_activity_declaration: true },
          signal,
        }),
      );
      return result.results.map(toLeaveResult);
    },
  };
}
