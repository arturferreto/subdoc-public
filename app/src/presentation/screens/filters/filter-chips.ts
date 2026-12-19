import type { SubstitutionFilters } from '@/domain/policies/substitution-filters';
import { formatDayMonth } from '@/presentation/format/date-time';
import { statusLabel, substitutionTypeLabel, t } from '@/presentation/i18n';

import type { FilterLabels } from './FiltersSheet';

export interface FilterChip {
  key: string;
  label: string;
  remove: Partial<SubstitutionFilters>;
}

export function filterChips(
  filters: SubstitutionFilters,
  labels: FilterLabels,
  mineId?: string,
): FilterChip[] {
  const chips: FilterChip[] = [];
  const { dateFrom, dateTo } = filters;
  if (dateFrom !== null || dateTo !== null) {
    chips.push({
      key: 'range',
      label:
        dateFrom && dateTo
          ? t.filters.rangeBoth(formatDayMonth(dateFrom), formatDayMonth(dateTo))
          : dateFrom
            ? t.filters.rangeFrom(formatDayMonth(dateFrom))
            : t.filters.rangeTo(formatDayMonth(dateTo!)),
      remove: { dateFrom: null, dateTo: null },
    });
  }
  if (filters.teacherId !== null && filters.teacherId !== mineId) {
    chips.push({ key: 'teacher', label: labels.teacher ?? '', remove: { teacherId: null } });
  }
  if (filters.courseId !== null) {
    chips.push({
      key: 'course',
      label: labels.course ?? '',
      remove: { courseId: null, classId: null, subjectId: null },
    });
  }
  if (filters.classId !== null) {
    chips.push({ key: 'class', label: labels.class ?? '', remove: { classId: null } });
  }
  if (filters.subjectId !== null) {
    chips.push({ key: 'subject', label: labels.subject ?? '', remove: { subjectId: null } });
  }
  for (const status of filters.statuses) {
    chips.push({
      key: status,
      label: statusLabel[status],
      remove: { statuses: filters.statuses.filter((item) => item !== status) },
    });
  }
  if (filters.type !== null) {
    chips.push({ key: 'type', label: substitutionTypeLabel[filters.type], remove: { type: null } });
  }
  if (filters.reviewOnly) {
    chips.push({ key: 'review', label: t.review.badge, remove: { reviewOnly: false } });
  }
  if (filters.overdueOnly) {
    chips.push({ key: 'overdue', label: t.week.overdue, remove: { overdueOnly: false } });
  }
  return chips;
}
