import { z } from 'zod';

import type {
  AcademicTerm,
  CalendarEvent,
  Course,
  DirectoryTeacher,
  SchoolClass,
  Subject,
  SubjectOffering,
  TeachingSchedule,
  TimeSlot,
} from '@/domain/models/academic';
import { logger } from '@/services/logger';

const audit = { is_active: z.boolean(), version: z.number().int() };

export const courseDocSchema = z.object({ name: z.string(), acronym: z.string(), ...audit });

export const classDocSchema = z.object({
  course_id: z.string(),
  course_name: z.string(),
  name: z.string(),
  year: z.number().int(),
  semester: z.union([z.literal(1), z.literal(2), z.null()]).optional(),
  ...audit,
});

export const subjectDocSchema = z.object({ name: z.string(), ...audit });

function parse<T extends z.ZodType>(
  schema: T,
  collection: string,
  id: string,
  fields: unknown,
): z.infer<T> | null {
  const parsed = schema.safeParse(fields);
  if (!parsed.success) {
    logger.warn('malformed document skipped', { collection, id });
    return null;
  }
  return parsed.data;
}

export function toCourse(id: string, fields: unknown): Course | null {
  const doc = parse(courseDocSchema, 'courses', id, fields);
  return doc
    ? { id, name: doc.name, acronym: doc.acronym, isActive: doc.is_active, version: doc.version }
    : null;
}

export function toSchoolClass(id: string, fields: unknown): SchoolClass | null {
  const doc = parse(classDocSchema, 'classes', id, fields);
  return doc
    ? {
        id,
        courseId: doc.course_id,
        courseName: doc.course_name,
        name: doc.name,
        year: doc.year,
        semester: doc.semester ?? null,
        isActive: doc.is_active,
        version: doc.version,
      }
    : null;
}

export function toSubject(id: string, fields: unknown): Subject | null {
  const doc = parse(subjectDocSchema, 'subjects', id, fields);
  return doc ? { id, name: doc.name, isActive: doc.is_active, version: doc.version } : null;
}

export const offeringDocSchema = z.object({
  class_id: z.string(),
  subject_id: z.string(),
  course_id: z.string(),
  class_name: z.string(),
  subject_name: z.string(),
  ...audit,
});

export const directoryDocSchema = z.object({
  name: z.string(),
  email: z.string(),
  is_active: z.boolean(),
  has_schedule: z.boolean().optional(),
});

export function toOffering(id: string, fields: unknown): SubjectOffering | null {
  const doc = parse(offeringDocSchema, 'subject_offerings', id, fields);
  return doc
    ? {
        id,
        classId: doc.class_id,
        subjectId: doc.subject_id,
        courseId: doc.course_id,
        className: doc.class_name,
        subjectName: doc.subject_name,
        isActive: doc.is_active,
        version: doc.version,
      }
    : null;
}

export function toDirectoryTeacher(id: string, fields: unknown): DirectoryTeacher | null {
  const doc = parse(directoryDocSchema, 'teacher_directory', id, fields);
  return doc
    ? {
        id,
        name: doc.name,
        email: doc.email,
        isActive: doc.is_active,
        hasSchedule: doc.has_schedule ?? false,
      }
    : null;
}

const localDate = z.string().regex(/^\d{4}-\d{2}-\d{2}$/);
const localTime = z.string().regex(/^\d{2}:\d{2}$/);
const weekday = z.enum(['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY']);

export const timeSlotDocSchema = z.object({
  name: z.string(),
  shift: z.enum(['MORNING', 'AFTERNOON', 'EVENING']),
  start_time: localTime,
  end_time: localTime,
  order: z.number().int(),
  ...audit,
});

export const termDocSchema = z.object({
  year: z.number().int(),
  semester: z.union([z.literal(1), z.literal(2)]),
  start_date: localDate,
  end_date: localDate,
  ...audit,
});

export const calendarEventDocSchema = z.object({
  type: z.enum(['HOLIDAY', 'RECESS', 'SCHOOL_SATURDAY']),
  start_date: localDate,
  end_date: localDate,
  description: z.string(),
  follows_weekday: weekday.nullable().optional(),
  ...audit,
});

export function toTimeSlot(id: string, fields: unknown): TimeSlot | null {
  const doc = parse(timeSlotDocSchema, 'time_slots', id, fields);
  return doc
    ? {
        id,
        name: doc.name,
        shift: doc.shift,
        startTime: doc.start_time,
        endTime: doc.end_time,
        order: doc.order,
        isActive: doc.is_active,
        version: doc.version,
      }
    : null;
}

export function toAcademicTerm(id: string, fields: unknown): AcademicTerm | null {
  const doc = parse(termDocSchema, 'academic_terms', id, fields);
  return doc
    ? {
        id,
        year: doc.year,
        semester: doc.semester,
        startDate: doc.start_date,
        endDate: doc.end_date,
        isActive: doc.is_active,
        version: doc.version,
      }
    : null;
}

export function toCalendarEvent(id: string, fields: unknown): CalendarEvent | null {
  const doc = parse(calendarEventDocSchema, 'calendar_events', id, fields);
  return doc
    ? {
        id,
        type: doc.type,
        startDate: doc.start_date,
        endDate: doc.end_date,
        description: doc.description,
        followsWeekday: doc.follows_weekday ?? null,
        isActive: doc.is_active,
        version: doc.version,
      }
    : null;
}

export const scheduleDocSchema = z.object({
  teacher_id: z.string(),
  subject_offering_id: z.string(),
  time_slot_id: z.string(),
  weekday: z.enum(['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']),
  valid_from: localDate.nullable().optional(),
  valid_until: localDate.nullable().optional(),
  class_id: z.string(),
  course_id: z.string(),
  subject_id: z.string(),
  start_time: localTime,
  end_time: localTime,
  ...audit,
});

export function toTeachingSchedule(id: string, fields: unknown): TeachingSchedule | null {
  const doc = parse(scheduleDocSchema, 'teaching_schedules', id, fields);
  return doc
    ? {
        id,
        teacherId: doc.teacher_id,
        offeringId: doc.subject_offering_id,
        timeSlotId: doc.time_slot_id,
        weekday: doc.weekday,
        validFrom: doc.valid_from ?? null,
        validUntil: doc.valid_until ?? null,
        classId: doc.class_id,
        courseId: doc.course_id,
        subjectId: doc.subject_id,
        startTime: doc.start_time,
        endTime: doc.end_time,
        isActive: doc.is_active,
        version: doc.version,
      }
    : null;
}
