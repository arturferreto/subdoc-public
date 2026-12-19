import { call } from '@/data/api/call';
import type { ApiClient } from '@/data/api/client';
import { ifMatch } from '@/data/api/concurrency';
import {
  toAcademicTerm,
  toCalendarEvent,
  toCourse,
  toDirectoryTeacher,
  toOffering,
  toSchoolClass,
  toSubject,
  toTeachingSchedule,
  toTimeSlot,
} from '@/data/firestore/academic-docs';
import type {
  AcademicTerm,
  AcademicTermChanges,
  AcademicTermInput,
  ActiveChanges,
  CalendarEvent,
  CalendarEventChanges,
  CalendarEventInput,
  CatalogItem,
  ClassChanges,
  ClassInput,
  Course,
  CourseChanges,
  CourseInput,
  DirectoryTeacher,
  OfferingInput,
  SchoolClass,
  Subject,
  SubjectChanges,
  SubjectInput,
  SubjectOffering,
  TeachingSchedule,
  TeachingScheduleChanges,
  TeachingScheduleInput,
  TimeSlot,
  TimeSlotChanges,
  TimeSlotInput,
} from '@/domain/models/academic';

import { watchCollection, type LiveListListener } from './live-list';

export interface SaveResult {
  id: string;
  reviewFlaggedCount?: number;
}

export interface CatalogRepository<TItem extends CatalogItem, TInput, TChanges> {
  watchAll(listener: LiveListListener<TItem>): () => void;
  create(input: TInput): Promise<SaveResult>;
  update(id: string, version: number, changes: TChanges): Promise<SaveResult>;
  deactivationImpact?(id: string): Promise<number>;
}

export type PreviewedRepository<TItem extends CatalogItem, TInput, TChanges> = CatalogRepository<
  TItem,
  TInput,
  TChanges
> & { deactivationImpact(id: string): Promise<number> };

export type CourseRepository = PreviewedRepository<Course, CourseInput, CourseChanges>;
export type ClassRepository = PreviewedRepository<SchoolClass, ClassInput, ClassChanges>;
export type SubjectRepository = PreviewedRepository<Subject, SubjectInput, SubjectChanges>;
export type OfferingRepository = PreviewedRepository<SubjectOffering, OfferingInput, ActiveChanges>;

export interface TeacherDirectoryRepository {
  watchAll(listener: LiveListListener<DirectoryTeacher>): () => void;
}

const mergePatch = { 'Content-Type': 'application/merge-patch+json' } as const;

function present<T extends object>(value: T): Partial<T> {
  return Object.fromEntries(
    Object.entries(value).filter(([, field]) => field !== undefined),
  ) as Partial<T>;
}

export function createCourseRepository(client: ApiClient): CourseRepository {
  return {
    watchAll: (listener) => watchCollection('courses', toCourse, listener),

    async create(input) {
      const course = await call((signal) =>
        client.POST('/v1/courses', {
          body: { name: input.name.trim(), acronym: input.acronym.trim() },
          signal,
        }),
      );
      return { id: course.id };
    },

    async update(id, version, changes) {
      await call((signal) =>
        client.PATCH('/v1/courses/{id}', {
          params: { path: { id }, header: { 'If-Match': ifMatch(version) } },
          headers: mergePatch,
          body: present({
            name: changes.name?.trim(),
            acronym: changes.acronym?.trim(),
            is_active: changes.isActive,
          }),
          signal,
        }),
      );
      return { id };
    },

    async deactivationImpact(id) {
      const impact = await call((signal) =>
        client.GET('/v1/courses/{id}/deactivation-impact', { params: { path: { id } }, signal }),
      );
      return impact.future_substitutions_count;
    },
  };
}

export function createClassRepository(client: ApiClient): ClassRepository {
  return {
    watchAll: (listener) => watchCollection('classes', toSchoolClass, listener),

    async create(input) {
      const created = await call((signal) =>
        client.POST('/v1/classes', {
          body: {
            course_id: input.courseId,
            name: input.name.trim(),
            year: input.year,
            semester: input.semester,
          },
          signal,
        }),
      );
      return { id: created.id };
    },

    async update(id, version, changes) {
      await call((signal) =>
        client.PATCH('/v1/classes/{id}', {
          params: { path: { id }, header: { 'If-Match': ifMatch(version) } },
          headers: mergePatch,
          body: present({
            name: changes.name?.trim(),
            year: changes.year,
            semester: changes.semester,
            is_active: changes.isActive,
          }),
          signal,
        }),
      );
      return { id };
    },

    async deactivationImpact(id) {
      const impact = await call((signal) =>
        client.GET('/v1/classes/{id}/deactivation-impact', { params: { path: { id } }, signal }),
      );
      return impact.future_substitutions_count;
    },
  };
}

export function createSubjectRepository(client: ApiClient): SubjectRepository {
  return {
    watchAll: (listener) => watchCollection('subjects', toSubject, listener),

    async create(input) {
      const subject = await call((signal) =>
        client.POST('/v1/subjects', { body: { name: input.name.trim() }, signal }),
      );
      return { id: subject.id };
    },

    async update(id, version, changes) {
      await call((signal) =>
        client.PATCH('/v1/subjects/{id}', {
          params: { path: { id }, header: { 'If-Match': ifMatch(version) } },
          headers: mergePatch,
          body: present({ name: changes.name?.trim(), is_active: changes.isActive }),
          signal,
        }),
      );
      return { id };
    },

    async deactivationImpact(id) {
      const impact = await call((signal) =>
        client.GET('/v1/subjects/{id}/deactivation-impact', { params: { path: { id } }, signal }),
      );
      return impact.future_substitutions_count;
    },
  };
}

export function createOfferingRepository(client: ApiClient): OfferingRepository {
  return {
    watchAll: (listener) => watchCollection('subject_offerings', toOffering, listener),

    async create(input) {
      const offering = await call((signal) =>
        client.POST('/v1/subject-offerings', {
          body: { class_id: input.classId, subject_id: input.subjectId },
          signal,
        }),
      );
      return { id: offering.id };
    },

    async update(id, version, changes) {
      if (changes.isActive === undefined) return { id };
      const isActive = changes.isActive;
      await call((signal) =>
        client.PATCH('/v1/subject-offerings/{id}', {
          params: { path: { id }, header: { 'If-Match': ifMatch(version) } },
          headers: mergePatch,
          body: { is_active: isActive },
          signal,
        }),
      );
      return { id };
    },

    async deactivationImpact(id) {
      const impact = await call((signal) =>
        client.GET('/v1/subject-offerings/{id}/deactivation-impact', {
          params: { path: { id } },
          signal,
        }),
      );
      return impact.future_substitutions_count;
    },
  };
}

export function createTeacherDirectoryRepository(): TeacherDirectoryRepository {
  return {
    watchAll: (listener) => watchCollection('teacher_directory', toDirectoryTeacher, listener),
  };
}

export type TimeSlotRepository = PreviewedRepository<TimeSlot, TimeSlotInput, TimeSlotChanges>;
export type AcademicTermRepository = CatalogRepository<
  AcademicTerm,
  AcademicTermInput,
  AcademicTermChanges
>;
export type CalendarEventRepository = CatalogRepository<
  CalendarEvent,
  CalendarEventInput,
  CalendarEventChanges
>;

export function createTimeSlotRepository(client: ApiClient): TimeSlotRepository {
  return {
    watchAll: (listener) => watchCollection('time_slots', toTimeSlot, listener),

    async create(input) {
      const slot = await call((signal) =>
        client.POST('/v1/time-slots', {
          body: {
            name: input.name.trim(),
            shift: input.shift,
            start_time: input.startTime,
            end_time: input.endTime,
            order: input.order,
          },
          signal,
        }),
      );
      return { id: slot.id };
    },

    async update(id, version, changes) {
      const slot = await call((signal) =>
        client.PATCH('/v1/time-slots/{id}', {
          params: { path: { id }, header: { 'If-Match': ifMatch(version) } },
          headers: mergePatch,
          body: present({
            name: changes.name?.trim(),
            shift: changes.shift,
            start_time: changes.startTime,
            end_time: changes.endTime,
            order: changes.order,
            is_active: changes.isActive,
          }),
          signal,
        }),
      );
      return { id: slot.id };
    },

    async deactivationImpact(id) {
      const impact = await call((signal) =>
        client.GET('/v1/time-slots/{id}/deactivation-impact', { params: { path: { id } }, signal }),
      );
      return impact.future_substitutions_count;
    },
  };
}

export function createAcademicTermRepository(client: ApiClient): AcademicTermRepository {
  return {
    watchAll: (listener) => watchCollection('academic_terms', toAcademicTerm, listener),

    async create(input) {
      const term = await call((signal) =>
        client.POST('/v1/academic-terms', {
          body: {
            year: input.year,
            semester: input.semester,
            start_date: input.startDate,
            end_date: input.endDate,
          },
          signal,
        }),
      );
      return { id: term.id };
    },

    async update(id, version, changes) {
      await call((signal) =>
        client.PATCH('/v1/academic-terms/{id}', {
          params: { path: { id }, header: { 'If-Match': ifMatch(version) } },
          headers: mergePatch,
          body: present({
            start_date: changes.startDate,
            end_date: changes.endDate,
            is_active: changes.isActive,
          }),
          signal,
        }),
      );
      return { id };
    },
  };
}

export function createCalendarEventRepository(client: ApiClient): CalendarEventRepository {
  return {
    watchAll: (listener) => watchCollection('calendar_events', toCalendarEvent, listener),

    async create(input) {
      const result = await call((signal) =>
        client.POST('/v1/calendar-events', {
          body: {
            type: input.type,
            start_date: input.startDate,
            end_date: input.endDate,
            description: input.description.trim(),
            follows_weekday: input.followsWeekday,
          },
          signal,
        }),
      );
      return { id: result.calendar_event.id, reviewFlaggedCount: result.review_flagged_count };
    },

    async update(id, version, changes) {
      const result = await call((signal) =>
        client.PATCH('/v1/calendar-events/{id}', {
          params: { path: { id }, header: { 'If-Match': ifMatch(version) } },
          headers: mergePatch,
          body: present({
            start_date: changes.startDate,
            end_date: changes.endDate,
            description: changes.description?.trim(),
            follows_weekday: changes.followsWeekday,
            is_active: changes.isActive,
          }),
          signal,
        }),
      );
      return { id: result.calendar_event.id, reviewFlaggedCount: result.review_flagged_count };
    },
  };
}

export type TeachingScheduleRepository = PreviewedRepository<
  TeachingSchedule,
  TeachingScheduleInput,
  TeachingScheduleChanges
>;

export function createTeachingScheduleRepository(client: ApiClient): TeachingScheduleRepository {
  return {
    watchAll: (listener) => watchCollection('teaching_schedules', toTeachingSchedule, listener),

    async create(input) {
      const result = await call((signal) =>
        client.POST('/v1/teaching-schedules', {
          body: {
            teacher_id: input.teacherId,
            subject_offering_id: input.offeringId,
            time_slot_id: input.timeSlotId,
            weekday: input.weekday,
            valid_from: input.validFrom,
            valid_until: input.validUntil,
          },
          signal,
        }),
      );
      return {
        id: result.teaching_schedule.id,
        reviewFlaggedCount: result.review_flagged_count,
      };
    },

    async update(id, version, changes) {
      const result = await call((signal) =>
        client.PATCH('/v1/teaching-schedules/{id}', {
          params: { path: { id }, header: { 'If-Match': ifMatch(version) } },
          headers: mergePatch,
          body: present({
            valid_from: changes.validFrom,
            valid_until: changes.validUntil,
            is_active: changes.isActive,
          }),
          signal,
        }),
      );
      return {
        id: result.teaching_schedule.id,
        reviewFlaggedCount: result.review_flagged_count,
      };
    },

    async deactivationImpact(id) {
      const impact = await call((signal) =>
        client.GET('/v1/teaching-schedules/{id}/deactivation-impact', {
          params: { path: { id } },
          signal,
        }),
      );
      return impact.future_substitutions_count;
    },
  };
}
