import type { SubstitutionStatus, SubstitutionType } from '@/domain/enums';
import type { Substitution } from '@/domain/models/substitution';

export interface SubstitutionFilters {
  dateFrom: string | null;
  dateTo: string | null;
  teacherId: string | null;
  courseId: string | null;
  classId: string | null;
  subjectId: string | null;
  statuses: readonly SubstitutionStatus[];
  type: SubstitutionType | null;
  reviewOnly: boolean;
  overdueOnly: boolean;
}

export const NO_FILTERS: SubstitutionFilters = {
  dateFrom: null,
  dateTo: null,
  teacherId: null,
  courseId: null,
  classId: null,
  subjectId: null,
  statuses: [],
  type: null,
  reviewOnly: false,
  overdueOnly: false,
};

export type HistoryPreset = 'pending' | 'overdue' | 'review';

export function presetFilters(preset: HistoryPreset, today: string): SubstitutionFilters {
  switch (preset) {
    case 'pending':
      return { ...NO_FILTERS, statuses: ['PENDING_SUBSTITUTE'], dateFrom: today };
    case 'overdue':
      return { ...NO_FILTERS, overdueOnly: true };
    case 'review':
      return { ...NO_FILTERS, reviewOnly: true, dateFrom: today };
  }
}

export function isOverdue(s: Pick<Substitution, 'status' | 'date'>, today: string): boolean {
  return (
    (s.status === 'PENDING_SUBSTITUTE' || s.status === 'WAITING_CONFIRMATION') && s.date < today
  );
}

export function matchesFilters(
  s: Substitution,
  f: SubstitutionFilters,
  today: string,
  swapDay = false,
): boolean {
  const subjectId = swapDay && s.classSwap ? s.classSwap.subjectId : s.subjectId;
  return (
    (f.dateFrom === null || s.date >= f.dateFrom) &&
    (f.dateTo === null || s.date <= f.dateTo) &&
    (f.teacherId === null || s.participantIds.includes(f.teacherId)) &&
    (f.courseId === null || s.courseId === f.courseId) &&
    (f.classId === null || s.classId === f.classId) &&
    (f.subjectId === null || subjectId === f.subjectId) &&
    (f.statuses.length === 0 || f.statuses.includes(s.status)) &&
    (f.type === null || s.type === f.type) &&
    (!f.reviewOnly || s.reviewRequired) &&
    (!f.overdueOnly || isOverdue(s, today))
  );
}
