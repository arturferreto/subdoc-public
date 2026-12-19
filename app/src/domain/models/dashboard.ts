export type DashboardPeriod = 'WEEK' | 'MONTH' | 'SEMESTER' | 'YEAR' | 'CUSTOM';

export type DashboardBucket = 'DAY' | 'WEEK' | 'MONTH';

export interface Dashboard {
  periodStart: string;
  periodEnd: string;
  previousStart: string;
  previousEnd: string;
  totalCount: number;
  currentCount: number;
  previousCount: number;
  classSwapCount: number;
  previousClassSwapCount: number;
  inProgress: boolean;
  termId: string | null;
  deltaPercent: number | null;
  requestersCount: number;
  requesters: { teacherId: string; teacherName: string; count: number }[];
  teacher: {
    teacherId: string;
    teacherName: string;
    requestedCount: number;
    performedCount: number;
  } | null;
  bucket: DashboardBucket;
  series: { start: string; count: number }[];
}

export interface DashboardPending {
  withoutSubstitute: number;
  overdue: number;
  reviewRequired: number;
  nextWithoutSubstitute: { date: string; startTime: string } | null;
}
