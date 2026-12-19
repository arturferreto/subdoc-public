import { call } from '@/data/api/call';
import type { ApiClient } from '@/data/api/client';
import { ifMatch } from '@/data/api/concurrency';
import type { components } from '@/data/api/schema.gen';
import { toJustification, toRelease, toSubstitution } from '@/data/firestore/substitution-doc';
import type {
  Candidate,
  ClassSwapChoice,
  DraftCheck,
  DraftValidation,
  HistoryPage,
  NewSubstitution,
  Release,
  ScheduleOccurrence,
  Substitution,
  SubstitutionChanges,
  SubstitutionSummary,
} from '@/domain/models/substitution';
import type { SubstitutionFilters } from '@/domain/policies/substitution-filters';
import {
  getDocumentOnce,
  getLatestFromServer,
  subscribeToDocument,
  subscribeToQuery,
  type QueryFilter,
} from '@/firebase';

type OccurrenceDto = components['schemas']['ScheduleOccurrence'];
type SlotDto = components['schemas']['TimeSlotSnapshot'];
type SummaryDto = components['schemas']['SubstitutionSummary'];

const HISTORY_PAGE = 20;

function toSlot(slot: SlotDto) {
  return {
    id: slot.time_slot_id,
    name: slot.name,
    shift: slot.shift,
    startTime: slot.start_time,
    endTime: slot.end_time,
    order: slot.order,
  };
}

function toSummary(dto: SummaryDto): SubstitutionSummary {
  return {
    id: dto.id,
    requesterId: dto.requester_id,
    requesterName: dto.requester_name,
    substituteId: dto.substitute_teacher_id ?? null,
    substituteName: dto.substitute_teacher_name ?? null,
    date: dto.substitution_date,
    timeSlots: dto.time_slots.map(toSlot),
    status: dto.status,
    type: dto.substitution_type,
    reviewRequired: dto.review_required,
    leave: dto.leave
      ? {
          id: dto.leave.id,
          startDate: dto.leave.start_date,
          endDate: dto.leave.end_date,
          lessonCount: dto.leave.lesson_count ?? 0,
          statusCounts: {
            PENDING_SUBSTITUTE: dto.leave.status_counts?.pending_substitute ?? 0,
            WAITING_CONFIRMATION: dto.leave.status_counts?.waiting_confirmation ?? 0,
            CONFIRMED: dto.leave.status_counts?.confirmed ?? 0,
            COMPLETED: dto.leave.status_counts?.completed ?? 0,
            CANCELLED: dto.leave.status_counts?.cancelled ?? 0,
          },
        }
      : null,
  };
}

export function toOccurrence(dto: OccurrenceDto): ScheduleOccurrence {
  return {
    date: dto.date,
    offeringId: dto.subject_offering_id,
    subjectName: dto.subject_name,
    classId: dto.class_id,
    className: dto.class_name,
    courseId: dto.course_id,
    courseName: dto.course_name,
    timeSlots: dto.time_slots.map(toSlot),
  };
}

export function classSwapBody(swap: ClassSwapChoice) {
  return {
    swap_teacher_id: swap.teacherId,
    swap_subject_offering_id: swap.offeringId,
    swap_date: swap.date,
    swap_time_slot_ids: swap.timeSlotIds,
  };
}

export interface SubstitutionListener {
  onData: (substitution: Substitution | null) => void;
  onError: (code: string) => void;
}

export interface WeekListener {
  onData: (substitutions: Substitution[], fromCache: boolean) => void;
  onError: (code: string) => void;
}

const WEEK_STATUSES = ['PENDING_SUBSTITUTE', 'WAITING_CONFIRMATION', 'CONFIRMED', 'COMPLETED'];

const VALID_ID = /^[A-Za-z0-9_-]{1,64}$/;

export interface SubstitutionRepository {
  watchWeek(monday: string, listener: WeekListener): () => void;
  watchAwaiting(teacherId: string, listener: WeekListener): () => void;
  watchToReview(teacherId: string, listener: WeekListener): () => void;
  watchLeave(leaveId: string, listener: WeekListener): () => void;
  search(filters: SubstitutionFilters, cursor: string | null): Promise<HistoryPage>;
  watch(id: string, listener: SubstitutionListener): () => void;
  justification(id: string): Promise<string | null>;
  occurrences(
    teacherId: string,
    from: string,
    to: string,
    classId?: string,
  ): Promise<ScheduleOccurrence[]>;
  candidates(check: DraftCheck, mode?: 'SUBSTITUTE' | 'SWAP'): Promise<Candidate[]>;
  validate(check: DraftCheck): Promise<DraftValidation>;
  create(input: NewSubstitution, idempotencyKey: string): Promise<{ id: string }>;
  cancel(id: string, version: number, reason: string): Promise<void>;
  reopen(id: string, version: number): Promise<{ substituteDropped: boolean }>;
  update(
    id: string,
    version: number,
    changes: SubstitutionChanges,
  ): Promise<{ requiresReconfirmation: boolean }>;
  changeSubstitute(id: string, version: number, substituteId: string): Promise<void>;
  accept(id: string, version: number): Promise<void>;
  volunteer(id: string, version: number): Promise<void>;
  decline(id: string, version: number, reason: string): Promise<void>;
  withdraw(id: string, version: number, reason: string): Promise<void>;
  lastRelease(id: string, readerId: string | null): Promise<Release | null>;
}

function watchWhere(filters: readonly QueryFilter[], listener: WeekListener): () => void {
  return subscribeToQuery('substitutions', filters, {
    onData: (documents, fromCache) =>
      listener.onData(
        documents
          .map((document) => toSubstitution(document.id, document.fields))
          .filter((item): item is Substitution => item !== null),
        fromCache,
      ),
    onError: listener.onError,
  });
}

export function createSubstitutionRepository(client: ApiClient): SubstitutionRepository {
  return {
    watchWeek(monday, listener) {
      return watchWhere(
        [
          { field: 'week_starts', op: 'array-contains', value: monday },
          { field: 'status', op: 'in', value: WEEK_STATUSES },
        ],
        listener,
      );
    },

    watchAwaiting(teacherId, listener) {
      return watchWhere(
        [
          { field: 'substitute_teacher_id', op: '==', value: teacherId },
          { field: 'status', op: '==', value: 'WAITING_CONFIRMATION' },
        ],
        listener,
      );
    },

    watchToReview(teacherId, listener) {
      return watchWhere(
        [
          { field: 'requester_id', op: '==', value: teacherId },
          { field: 'review_required', op: '==', value: true },
        ],
        listener,
      );
    },

    watchLeave(leaveId, listener) {
      if (!VALID_ID.test(leaveId)) {
        listener.onData([], false);
        return () => undefined;
      }
      return watchWhere([{ field: 'leave.id', op: '==', value: leaveId }], listener);
    },

    watch(id, listener) {
      if (!VALID_ID.test(id)) {
        listener.onData(null);
        return () => undefined;
      }
      return subscribeToDocument(`substitutions/${id}`, {
        onData: (fields) => listener.onData(fields ? toSubstitution(id, fields) : null),
        onError: listener.onError,
      });
    },

    async justification(id) {
      if (!VALID_ID.test(id)) return null;
      const fields = await getDocumentOnce(`substitutions/${id}/private/details`);
      return fields ? toJustification(fields) : null;
    },

    async search(filters, cursor) {
      const result = await call((signal) =>
        client.GET('/v1/substitutions', {
          params: {
            query: {
              ...(filters.dateFrom ? { date_from: filters.dateFrom } : {}),
              ...(filters.dateTo ? { date_to: filters.dateTo } : {}),
              ...(filters.teacherId ? { teacher_id: filters.teacherId } : {}),
              ...(filters.courseId ? { course_id: filters.courseId } : {}),
              ...(filters.classId ? { class_id: filters.classId } : {}),
              ...(filters.subjectId ? { subject_id: filters.subjectId } : {}),
              ...(filters.statuses.length > 0 ? { status: [...filters.statuses] } : {}),
              ...(filters.type ? { substitution_type: filters.type } : {}),
              ...(filters.overdueOnly ? { overdue: true } : {}),
              ...(filters.reviewOnly ? { review_required: true } : {}),
              ...(cursor ? { cursor } : {}),
              limit: HISTORY_PAGE,
              group_leaves: true,
            },
          },
          signal,
        }),
      );
      return { items: result.items.map(toSummary), nextCursor: result.next_cursor ?? null };
    },

    async occurrences(teacherId, from, to, classId) {
      const result = await call((signal) =>
        client.GET('/v1/teachers/{teacher_id}/schedule-occurrences', {
          params: {
            path: { teacher_id: teacherId },
            query: { date_from: from, date_to: to, ...(classId ? { class_id: classId } : {}) },
          },
          signal,
        }),
      );
      return result.items.map(toOccurrence);
    },

    async candidates(check, mode = 'SUBSTITUTE') {
      const result = await call((signal) =>
        client.POST('/v1/substitutions/candidates', {
          body: {
            mode,
            ...(check.requesterId ? { requester_id: check.requesterId } : {}),
            subject_offering_id: check.offeringId,
            date: check.date,
            time_slot_ids: check.timeSlotIds,
            ...(check.substitutionId ? { exclude_substitution_id: check.substitutionId } : {}),
          },
          signal,
        }),
      );
      return result.items.map((item) => ({
        id: item.teacher_id,
        name: item.name,
        email: item.email,
        photoUrl: item.photo_url ?? null,
        available: item.available,
        conflict: item.conflict ?? null,
      }));
    },

    async validate(check) {
      const result = await call((signal) =>
        client.POST('/v1/substitutions/validate', {
          body: {
            ...(check.substitutionId ? { substitution_id: check.substitutionId } : {}),
            ...(check.requesterId ? { requester_id: check.requesterId } : {}),
            subject_offering_id: check.offeringId,
            substitution_date: check.date,
            time_slot_ids: check.timeSlotIds,
            ...(check.substituteId !== undefined
              ? { substitute_teacher_id: check.substituteId }
              : {}),
            ...(check.classSwap ? { class_swap: classSwapBody(check.classSwap) } : {}),
          },
          signal,
        }),
      );
      return {
        conflicts: result.conflicts,
        fieldErrors: (result.field_errors ?? []).map(({ field, code }) => ({ field, code })),
      };
    },

    async cancel(id, version, reason) {
      await call((signal) =>
        client.POST('/v1/substitutions/{substitution_id}/cancel', {
          params: { path: { substitution_id: id }, header: { 'If-Match': ifMatch(version) } },
          body: { cancellation_reason: reason.trim() },
          signal,
        }),
      );
    },

    async reopen(id, version) {
      const result = await call((signal) =>
        client.POST('/v1/substitutions/{substitution_id}/reopen', {
          params: { path: { substitution_id: id }, header: { 'If-Match': ifMatch(version) } },
          signal,
        }),
      );
      return { substituteDropped: result.substitute_dropped ?? false };
    },

    async update(id, version, changes) {
      const result = await call((signal) =>
        client.PATCH('/v1/substitutions/{substitution_id}', {
          params: { path: { substitution_id: id }, header: { 'If-Match': ifMatch(version) } },
          headers: { 'Content-Type': 'application/merge-patch+json' },
          body: {
            ...(changes.offeringId !== undefined
              ? { subject_offering_id: changes.offeringId }
              : {}),
            ...(changes.date !== undefined ? { substitution_date: changes.date } : {}),
            ...(changes.timeSlotIds !== undefined ? { time_slot_ids: changes.timeSlotIds } : {}),
            ...(changes.justification !== undefined
              ? { justification: changes.justification.trim() }
              : {}),
            ...(changes.substituteId !== undefined
              ? { substitute_teacher_id: changes.substituteId }
              : {}),
            ...(changes.type !== undefined ? { substitution_type: changes.type } : {}),
            ...(changes.classSwap !== undefined
              ? { class_swap: changes.classSwap ? classSwapBody(changes.classSwap) : null }
              : {}),
            has_activity_declaration: true,
          },
          signal,
        }),
      );
      return { requiresReconfirmation: result.requires_reconfirmation };
    },

    async changeSubstitute(id, version, substituteId) {
      await call((signal) =>
        client.PUT('/v1/substitutions/{substitution_id}/substitute', {
          params: { path: { substitution_id: id }, header: { 'If-Match': ifMatch(version) } },
          body: { substitute_teacher_id: substituteId, has_activity_declaration: true },
          signal,
        }),
      );
    },

    async accept(id, version) {
      await call((signal) =>
        client.POST('/v1/substitutions/{substitution_id}/accept', {
          params: { path: { substitution_id: id }, header: { 'If-Match': ifMatch(version) } },
          signal,
        }),
      );
    },

    async volunteer(id, version) {
      await call((signal) =>
        client.POST('/v1/substitutions/{substitution_id}/volunteer', {
          params: { path: { substitution_id: id }, header: { 'If-Match': ifMatch(version) } },
          signal,
        }),
      );
    },

    async decline(id, version, reason) {
      await call((signal) =>
        client.POST('/v1/substitutions/{substitution_id}/decline', {
          params: { path: { substitution_id: id }, header: { 'If-Match': ifMatch(version) } },
          body: { decline_reason: reason.trim() },
          signal,
        }),
      );
    },

    async withdraw(id, version, reason) {
      await call((signal) =>
        client.POST('/v1/substitutions/{substitution_id}/withdraw', {
          params: { path: { substitution_id: id }, header: { 'If-Match': ifMatch(version) } },
          body: { reason: reason.trim() },
          signal,
        }),
      );
    },

    async lastRelease(id, readerId) {
      if (!VALID_ID.test(id)) return null;
      const latest = await getLatestFromServer(
        `substitutions/${id}/releases`,
        readerId ? [{ field: 'reader_ids', op: 'array-contains', value: readerId }] : [],
        'released_at',
      );
      return latest ? toRelease(latest.id, latest.fields) : null;
    },

    async create(input, idempotencyKey) {
      const created = await call((signal) =>
        client.POST('/v1/substitutions', {
          params: { header: { 'Idempotency-Key': idempotencyKey } },
          body: {
            ...(input.requesterId ? { requester_id: input.requesterId } : {}),
            subject_offering_id: input.offeringId,
            substitution_date: input.date,
            time_slot_ids: input.timeSlotIds,
            justification: input.justification.trim(),
            ...(input.classSwap
              ? {
                  substitution_type: 'CLASS_SWAP',
                  has_activity_declaration: false,
                  class_swap: classSwapBody(input.classSwap),
                }
              : {
                  ...(input.substituteId ? { substitute_teacher_id: input.substituteId } : {}),
                  substitution_type: 'ACTIVITY_APPLICATION',
                  has_activity_declaration: true,
                }),
          },
          signal,
        }),
      );
      return { id: created.id };
    },
  };
}
