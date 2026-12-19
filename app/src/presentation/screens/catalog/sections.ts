import type {
  Course,
  SchoolClass,
  Subject,
  SubjectOffering,
  TimeSlot,
} from '@/domain/models/academic';
import { byText, matchesQuery } from '@/presentation/format/text-search';
import { shiftLabel, t } from '@/presentation/i18n';

import type { CatalogSection } from './CatalogListScreen';

function countBy<T extends { isActive: boolean }>(
  items: readonly T[],
  keyOf: (item: T) => string,
): Map<string, number> {
  const counts = new Map<string, number>();
  for (const item of items) {
    if (item.isActive) counts.set(keyOf(item), (counts.get(keyOf(item)) ?? 0) + 1);
  }
  return counts;
}

interface Filter {
  query: string;
  showInactive: boolean;
}

function visible<T extends { isActive: boolean }>(
  items: readonly T[],
  { query, showInactive }: Filter,
  textsOf: (item: T) => string[],
): T[] {
  return items.filter(
    (item) => (showInactive || item.isActive) && matchesQuery(query, ...textsOf(item)),
  );
}

export function courseSections(
  courses: readonly Course[],
  classes: readonly SchoolClass[],
  filter: Filter,
): CatalogSection[] {
  const activeClasses = countBy(classes, (schoolClass) => schoolClass.courseId);
  const rows = visible(courses, filter, (course) => [course.name, course.acronym])
    .sort(byText((course) => course.name))
    .map((course) => ({
      id: course.id,
      title: course.name,
      subtitle: t.courses.summary(course.acronym, activeClasses.get(course.id) ?? 0),
      inactive: !course.isActive,
    }));
  return [{ key: 'courses', title: null, rows }];
}

export function classSections(
  classes: readonly SchoolClass[],
  offerings: readonly SubjectOffering[],
  filter: Filter,
): CatalogSection[] {
  const offered = countBy(offerings, (offering) => offering.classId);
  const groups = new Map<string, CatalogSection>();
  const sorted = visible(classes, filter, (schoolClass) => [
    schoolClass.name,
    schoolClass.courseName,
  ])
    .sort((a, b) => b.year - a.year)
    .sort(byText((schoolClass) => schoolClass.name))
    .sort(byText((schoolClass) => schoolClass.courseName));
  for (const schoolClass of sorted) {
    const group = groups.get(schoolClass.courseId) ?? {
      key: schoolClass.courseId,
      title: schoolClass.courseName,
      rows: [],
    };
    group.rows.push({
      id: schoolClass.id,
      title: schoolClass.name,
      subtitle: t.classes.summary(
        schoolClass.year,
        schoolClass.semester,
        offered.get(schoolClass.id) ?? 0,
      ),
      inactive: !schoolClass.isActive,
    });
    groups.set(schoolClass.courseId, group);
  }
  return [...groups.values()];
}

export function subjectSections(
  subjects: readonly Subject[],
  offerings: readonly SubjectOffering[],
  filter: Filter,
): CatalogSection[] {
  const offered = countBy(offerings, (offering) => offering.subjectId);
  const rows = visible(subjects, filter, (subject) => [subject.name])
    .sort(byText((subject) => subject.name))
    .map((subject) => ({
      id: subject.id,
      title: subject.name,
      subtitle: t.subjects.summary(offered.get(subject.id) ?? 0),
      inactive: !subject.isActive,
    }));
  return [{ key: 'subjects', title: null, rows }];
}

export function counts(items: readonly { isActive: boolean }[]): { total: number; active: number } {
  return { total: items.length, active: items.filter((item) => item.isActive).length };
}

const SHIFTS = ['MORNING', 'AFTERNOON', 'EVENING'] as const;

export function timeSlotSections(slots: readonly TimeSlot[], filter: Filter): CatalogSection[] {
  const shown = visible(slots, filter, (slot) => [slot.name, slot.startTime, slot.endTime]);
  return SHIFTS.map((shift) => ({
    key: shift,
    title: shiftLabel[shift],
    rows: shown
      .filter((slot) => slot.shift === shift)
      .sort((a, b) => a.order - b.order || a.startTime.localeCompare(b.startTime))
      .map((slot) => ({
        id: slot.id,
        title: slot.name,
        subtitle: t.timeSlots.summary(slot.startTime, slot.endTime, slot.order),
        inactive: !slot.isActive,
      })),
  }));
}
