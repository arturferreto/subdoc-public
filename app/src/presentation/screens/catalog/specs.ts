import type {
  ClassChanges,
  ClassInput,
  ClassSemester,
  Course,
  CourseChanges,
  CourseInput,
  SchoolClass,
  Subject,
  SubjectChanges,
  SubjectInput,
  TimeSlot,
  TimeSlotChanges,
  TimeSlotInput,
} from '@/domain/models/academic';
import {
  findByNaturalKey,
  LIMITS,
  validateClassYear,
  validateRequiredChoice,
  validateRequiredText,
  type TextFieldError,
} from '@/domain/validation/catalog-form';
import { parseTime, validateOrder, validateTimeRange } from '@/domain/validation/calendar-form';
import type { Shift } from '@/domain/enums';
import { t } from '@/presentation/i18n';

import type { CatalogFormSpec, FieldErrors, FieldMessage, FormValues } from './useCatalogFormModel';

function textMessage(error: TextFieldError, max: number): string {
  return error === 'required' ? t.catalog.errors.required : t.catalog.errors.tooLong(max);
}

function apiTextMessage(code: string, max: number): string {
  if (code === 'REQUIRED') return t.catalog.errors.required;
  if (code === 'MAX_LENGTH') return t.catalog.errors.tooLong(max);
  return t.catalog.errors.invalid;
}

function compact<TValues extends FormValues>(
  entries: [keyof TValues, string | null][],
): FieldErrors<TValues> {
  const errors: FieldErrors<TValues> = {};
  for (const [field, message] of entries) {
    if (message) errors[field] = message;
  }
  return errors;
}

export type CourseValues = { name: string; acronym: string };

export const courseSpec: CatalogFormSpec<Course, CourseValues, CourseInput, CourseChanges> = {
  empty: { name: '', acronym: '' },
  valuesOf: (course) => ({ name: course.name, acronym: course.acronym }),
  validate(values) {
    const name = validateRequiredText(values.name, LIMITS.courseName);
    const acronym = validateRequiredText(values.acronym, LIMITS.courseAcronym);
    return compact<CourseValues>([
      ['name', name && textMessage(name, LIMITS.courseName)],
      ['acronym', acronym && textMessage(acronym, LIMITS.courseAcronym)],
    ]);
  },
  toInput: (values) => ({ name: values.name, acronym: values.acronym }),
  toChanges: (changed, isActive) => ({ ...changed, isActive }),
  fieldError(apiField, code): FieldMessage<CourseValues> | null {
    if (apiField === 'name') {
      return { field: 'name', message: apiTextMessage(code, LIMITS.courseName) };
    }
    if (apiField === 'acronym') {
      return { field: 'acronym', message: apiTextMessage(code, LIMITS.courseAcronym) };
    }
    return null;
  },
  nameOf: (values) => values.name.trim(),
  duplicateOf: (values, courses, selfId) =>
    findByNaturalKey(courses, (course) => course.acronym, values.acronym, selfId),
  duplicateField: 'acronym',
  texts: t.courses,
};

export type ClassValues = { courseId: string | null; name: string; year: string; semester: string };

function toSemester(value: string): ClassSemester {
  return value === '1' ? 1 : value === '2' ? 2 : null;
}

export function classSpec(
  defaultYear: number,
): CatalogFormSpec<SchoolClass, ClassValues, ClassInput, ClassChanges> {
  return {
    empty: { courseId: null, name: '', year: String(defaultYear), semester: '' },
    valuesOf: (schoolClass) => ({
      courseId: schoolClass.courseId,
      name: schoolClass.name,
      year: String(schoolClass.year),
      semester: schoolClass.semester ? String(schoolClass.semester) : '',
    }),
    validate(values, mode) {
      const course = mode === 'create' ? validateRequiredChoice(values.courseId) : null;
      const name = validateRequiredText(values.name, LIMITS.className);
      const year = validateClassYear(values.year);
      return compact<ClassValues>([
        ['courseId', course && t.catalog.errors.required],
        ['name', name && textMessage(name, LIMITS.className)],
        [
          'year',
          year === 'required'
            ? t.catalog.errors.required
            : year === 'invalid'
              ? t.classes.errors.yearInvalid
              : year === 'out-of-range'
                ? t.classes.errors.yearRange
                : null,
        ],
      ]);
    },
    toInput: (values) => ({
      courseId: values.courseId ?? '',
      name: values.name,
      year: Number(values.year.trim()),
      semester: toSemester(values.semester),
    }),
    toChanges(changed, isActive) {
      return {
        ...(changed.name !== undefined ? { name: changed.name } : {}),
        ...(changed.year !== undefined ? { year: Number(changed.year.trim()) } : {}),
        ...(changed.semester !== undefined ? { semester: toSemester(changed.semester) } : {}),
        ...(isActive !== undefined ? { isActive } : {}),
      };
    },
    fieldError(apiField, code): FieldMessage<ClassValues> | null {
      switch (apiField) {
        case 'course_id':
          return { field: 'courseId', message: t.catalog.errors.invalid };
        case 'name':
          return { field: 'name', message: apiTextMessage(code, LIMITS.className) };
        case 'year':
          return {
            field: 'year',
            message: code === 'REQUIRED' ? t.catalog.errors.required : t.classes.errors.yearRange,
          };
        case 'semester':
          return { field: 'semester', message: t.catalog.errors.invalid };
        default:
          return null;
      }
    },
    problemField: (code, mode) =>
      code === 'INACTIVE_REFERENCE'
        ? {
            field: 'courseId',
            message: mode === 'create' ? t.classes.courseInactive : t.classes.reactivateCourseFirst,
          }
        : null,
    nameOf: (values) => values.name.trim(),
    duplicateOf(values, classes, selfId) {
      const sameCourseAndYear = classes.filter(
        (schoolClass) =>
          schoolClass.courseId === values.courseId &&
          String(schoolClass.year) === values.year.trim(),
      );
      return findByNaturalKey(
        sameCourseAndYear,
        (schoolClass) => schoolClass.name,
        values.name,
        selfId,
      );
    },
    duplicateField: 'name',
    texts: t.classes,
  };
}

export type SubjectValues = { name: string };

export const subjectSpec: CatalogFormSpec<Subject, SubjectValues, SubjectInput, SubjectChanges> = {
  empty: { name: '' },
  valuesOf: (subject) => ({ name: subject.name }),
  validate(values) {
    const name = validateRequiredText(values.name, LIMITS.subjectName);
    return compact<SubjectValues>([['name', name && textMessage(name, LIMITS.subjectName)]]);
  },
  toInput: (values) => ({ name: values.name }),
  toChanges: (changed, isActive) => ({ ...changed, isActive }),
  fieldError: (apiField, code) =>
    apiField === 'name'
      ? { field: 'name', message: apiTextMessage(code, LIMITS.subjectName) }
      : null,
  nameOf: (values) => values.name.trim(),
  duplicateOf: (values, subjects, selfId) =>
    findByNaturalKey(subjects, (subject) => subject.name, values.name, selfId),
  duplicateField: 'name',
  texts: t.subjects,
};

export type TimeSlotValues = {
  name: string;
  shift: Shift;
  start: string;
  end: string;
  order: string;
};

function toTimeSlotFields(values: Partial<TimeSlotValues>): Partial<TimeSlotInput> {
  return {
    ...(values.name !== undefined ? { name: values.name } : {}),
    ...(values.shift !== undefined ? { shift: values.shift } : {}),
    ...(values.start !== undefined ? { startTime: parseTime(values.start) ?? values.start } : {}),
    ...(values.end !== undefined ? { endTime: parseTime(values.end) ?? values.end } : {}),
    ...(values.order !== undefined ? { order: Number(values.order.trim()) } : {}),
  };
}

export const timeSlotSpec: CatalogFormSpec<
  TimeSlot,
  TimeSlotValues,
  TimeSlotInput,
  TimeSlotChanges
> = {
  empty: { name: '', shift: 'MORNING', start: '', end: '', order: '' },
  valuesOf: (slot) => ({
    name: slot.name,
    shift: slot.shift,
    start: slot.startTime,
    end: slot.endTime,
    order: String(slot.order),
  }),
  validate(values) {
    const name = validateRequiredText(values.name, LIMITS.timeSlotName);
    const times = validateTimeRange(values.start, values.end);
    const order = validateOrder(values.order);
    const timeMessage = (error: 'required' | 'invalid' | 'not-before-end' | undefined) =>
      error === 'required'
        ? t.catalog.errors.required
        : error === 'invalid'
          ? t.timeSlots.errors.time
          : error === 'not-before-end'
            ? t.timeSlots.errors.notBeforeEnd
            : null;
    return compact<TimeSlotValues>([
      ['name', name && textMessage(name, LIMITS.timeSlotName)],
      ['start', timeMessage(times.start)],
      ['end', timeMessage(times.end)],
      [
        'order',
        order === 'required'
          ? t.catalog.errors.required
          : order === 'invalid'
            ? t.timeSlots.errors.order
            : null,
      ],
    ]);
  },
  toInput: (values) => toTimeSlotFields(values) as TimeSlotInput,
  toChanges: (changed, isActive) => ({
    ...toTimeSlotFields(changed),
    ...(isActive !== undefined ? { isActive } : {}),
  }),
  fieldError(apiField, code): FieldMessage<TimeSlotValues> | null {
    switch (apiField) {
      case 'name':
        return { field: 'name', message: apiTextMessage(code, LIMITS.timeSlotName) };
      case 'start_time':
        return { field: 'start', message: t.timeSlots.errors.time };
      case 'end_time':
        return code === 'START_NOT_BEFORE_END'
          ? { field: 'start', message: t.timeSlots.errors.notBeforeEnd }
          : { field: 'end', message: t.timeSlots.errors.time };
      case 'order':
        return { field: 'order', message: t.timeSlots.errors.order };
      case 'shift':
        return { field: 'shift', message: t.catalog.errors.invalid };
      default:
        return null;
    }
  },
  nameOf: (values) => values.name.trim(),
  duplicateOf: (values, slots, selfId) =>
    slots.find(
      (slot) =>
        slot.id !== selfId &&
        slot.shift === values.shift &&
        slot.startTime === parseTime(values.start) &&
        slot.endTime === parseTime(values.end),
    ) ?? null,
  duplicateField: 'start',
  texts: t.timeSlots,
};
