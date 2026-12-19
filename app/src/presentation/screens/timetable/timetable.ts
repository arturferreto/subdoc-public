import type { ApiError } from '@/domain/errors';
import type {
  AnyWeekday,
  DirectoryTeacher,
  SubjectOffering,
  TeachingSchedule,
  TeachingScheduleChanges,
  TeachingScheduleInput,
  TimeSlot,
  Weekday,
} from '@/domain/models/academic';
import { validateRequiredChoice } from '@/domain/validation/catalog-form';
import { formatDayMonth } from '@/presentation/format/date-time';
import { messageForCode, t } from '@/presentation/i18n';
import type { CatalogSection } from '@/presentation/screens/catalog/CatalogListScreen';
import type {
  CatalogFormSpec,
  FieldErrors,
} from '@/presentation/screens/catalog/useCatalogFormModel';

export const WEEKDAY_ORDER: readonly AnyWeekday[] = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
];

export type LessonValues = {
  teacherId: string | null;
  courseId: string | null;
  classId: string | null;
  offeringId: string | null;
  weekday: AnyWeekday | null;
  timeSlotId: string | null;
  validFrom: string | null;
  validUntil: string | null;
};

function text(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

export function conflictMessage(error: ApiError): string | null {
  if (error.code !== 'TEACHING_SCHEDULE_CONFLICT' || error.conflicts.length === 0) return null;
  const lines = error.conflicts.map((conflict) => {
    const weekday = text(conflict.weekday) as AnyWeekday;
    const when = t.timetable.when(
      t.timetable.weekdayPlural[weekday] ?? '',
      text(conflict.time_slot_name),
      text(conflict.start_time),
      text(conflict.end_time),
    );
    return conflict.side === 'CLASS'
      ? t.timetable.classConflict(
          text(conflict.class_name),
          text(conflict.subject_name),
          text(conflict.teacher_name),
          when,
        )
      : t.timetable.teacherConflict(
          text(conflict.teacher_name),
          text(conflict.subject_name),
          text(conflict.class_name),
          when,
        );
  });
  const sides = new Set(error.conflicts.map((conflict) => conflict.side));
  const rules = [
    ...(sides.has('TEACHER') || !sides.has('CLASS') ? [t.timetable.teacherRule] : []),
    ...(sides.has('CLASS') ? [t.timetable.classRule] : []),
  ];
  return [lines.join('\n'), ...rules].join('\n\n');
}

export function lessonSpec(
  initial: Partial<LessonValues>,
): CatalogFormSpec<TeachingSchedule, LessonValues, TeachingScheduleInput, TeachingScheduleChanges> {
  const duplicate = messageForCode('DUPLICATE_RESOURCE');
  return {
    empty: {
      teacherId: null,
      courseId: null,
      classId: null,
      offeringId: null,
      weekday: null,
      timeSlotId: null,
      validFrom: null,
      validUntil: null,
      ...initial,
    },
    valuesOf: (lesson) => ({
      teacherId: lesson.teacherId,
      courseId: lesson.courseId,
      classId: lesson.classId,
      offeringId: lesson.offeringId,
      weekday: lesson.weekday,
      timeSlotId: lesson.timeSlotId,
      validFrom: lesson.validFrom,
      validUntil: lesson.validUntil,
    }),
    validate(values, mode) {
      const errors: FieldErrors<LessonValues> = {};
      if (mode === 'create') {
        for (const field of [
          'teacherId',
          'courseId',
          'classId',
          'offeringId',
          'weekday',
          'timeSlotId',
        ] as const) {
          if (validateRequiredChoice(values[field])) errors[field] = t.catalog.errors.required;
        }
      }
      if (values.validFrom && values.validUntil && values.validUntil < values.validFrom) {
        errors.validUntil = t.timetable.errors.untilBeforeFrom;
      }
      return errors;
    },
    toInput: (values) => ({
      teacherId: values.teacherId ?? '',
      offeringId: values.offeringId ?? '',
      timeSlotId: values.timeSlotId ?? '',
      weekday: (values.weekday ?? 'MONDAY') as Weekday,
      validFrom: values.validFrom,
      validUntil: values.validUntil,
    }),
    toChanges: (changed, isActive) => ({
      ...('validFrom' in changed ? { validFrom: changed.validFrom ?? null } : {}),
      ...('validUntil' in changed ? { validUntil: changed.validUntil ?? null } : {}),
      ...(isActive !== undefined ? { isActive } : {}),
    }),
    fieldError(apiField, code) {
      switch (apiField) {
        case 'valid_until':
          return {
            field: 'validUntil',
            message:
              code === 'START_NOT_BEFORE_END'
                ? t.timetable.errors.untilBeforeFrom
                : t.catalog.errors.invalid,
          };
        case 'valid_from':
          return { field: 'validFrom', message: t.catalog.errors.invalid };
        case 'teacher_id':
          return { field: 'teacherId', message: t.catalog.errors.invalid };
        case 'subject_offering_id':
          return { field: 'offeringId', message: t.catalog.errors.invalid };
        case 'time_slot_id':
          return { field: 'timeSlotId', message: t.catalog.errors.invalid };
        case 'weekday':
          return { field: 'weekday', message: t.catalog.errors.invalid };
        default:
          return null;
      }
    },
    problemBanner: conflictMessage,
    problemField: (code, mode) =>
      code === 'TEACHING_SCHEDULE_CONFLICT'
        ? {
            field: mode === 'create' ? 'timeSlotId' : 'validFrom',
            message: t.timetable.pickAnother,
          }
        : code === 'INACTIVE_REFERENCE'
          ? {
              field: mode === 'create' ? 'offeringId' : 'validFrom',
              message: t.timetable.inactiveReference,
            }
          : null,
    nameOf: () => t.timetable.lessonName,
    duplicateOf: () => null,
    duplicateField: 'timeSlotId',
    texts: {
      ...t.timetable,
      duplicateField: duplicate,
      duplicate,
      duplicateOf: () => duplicate,
      duplicateOfInactive: () => duplicate,
    },
  };
}

export interface LessonRefs {
  offerings: readonly SubjectOffering[];
  teachers: readonly DirectoryTeacher[];
  slots: readonly TimeSlot[];
}

export function validityNote(lesson: TeachingSchedule): string | null {
  if (lesson.validFrom && lesson.validUntil) {
    return t.timetable.validRange(
      formatDayMonth(lesson.validFrom),
      formatDayMonth(lesson.validUntil),
    );
  }
  if (lesson.validFrom) return t.timetable.validFrom(formatDayMonth(lesson.validFrom));
  if (lesson.validUntil) return t.timetable.validUntil(formatDayMonth(lesson.validUntil));
  return null;
}

export function lessonSections(
  lessons: readonly TeachingSchedule[],
  by: 'class' | 'teacher',
  selectedId: string | null,
  refs: LessonRefs,
  showInactive: boolean,
): CatalogSection[] {
  if (!selectedId) return [];
  const offerings = new Map(refs.offerings.map((offering) => [offering.id, offering]));
  const teachers = new Map(refs.teachers.map((teacher) => [teacher.id, teacher]));
  const slots = new Map(refs.slots.map((slot) => [slot.id, slot]));
  const mine = lessons
    .filter((lesson) => (by === 'class' ? lesson.classId : lesson.teacherId) === selectedId)
    .filter((lesson) => showInactive || lesson.isActive);
  return WEEKDAY_ORDER.map((weekday) => ({
    key: weekday,
    title: t.timetable.weekdayHeader[weekday],
    rows: mine
      .filter((lesson) => lesson.weekday === weekday)
      .sort((a, b) => a.startTime.localeCompare(b.startTime))
      .map((lesson) => {
        const offering = offerings.get(lesson.offeringId);
        const slot = slots.get(lesson.timeSlotId);
        const who =
          by === 'class'
            ? (teachers.get(lesson.teacherId)?.name ?? '')
            : (offering?.className ?? '');
        return {
          id: lesson.id,
          title: t.timetable.rowTitle(
            slot ? `${slot.order}º` : '',
            lesson.startTime,
            lesson.endTime,
            offering?.subjectName ?? '',
          ),
          subtitle: [who, validityNote(lesson)].filter(Boolean).join(' · '),
          inactive: !lesson.isActive,
        };
      }),
  }));
}
