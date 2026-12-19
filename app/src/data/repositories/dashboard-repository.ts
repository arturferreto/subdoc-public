import { call } from '@/data/api/call';
import type { ApiClient } from '@/data/api/client';
import type { Dashboard, DashboardPending, DashboardPeriod } from '@/domain/models/dashboard';
import type { SubstitutionType } from '@/domain/enums';

export interface DashboardQuery {
  period: DashboardPeriod;
  dateFrom: string | null;
  dateTo: string | null;
  teacherId: string | null;
  courseId: string | null;
  classId: string | null;
  subjectId: string | null;
  type: SubstitutionType | null;
}

export interface DashboardRepository {
  read(query: DashboardQuery): Promise<Dashboard>;
  pending(): Promise<DashboardPending>;
}

export function createDashboardRepository(client: ApiClient): DashboardRepository {
  return {
    async read(query) {
      const data = await call((signal) =>
        client.GET('/v1/dashboard', {
          params: {
            query: {
              period: query.period,
              ...(query.dateFrom ? { date_from: query.dateFrom } : {}),
              ...(query.period === 'CUSTOM' && query.dateTo ? { date_to: query.dateTo } : {}),
              ...(query.teacherId ? { teacher_id: query.teacherId } : {}),
              ...(query.courseId ? { course_id: query.courseId } : {}),
              ...(query.classId ? { class_id: query.classId } : {}),
              ...(query.subjectId ? { subject_id: query.subjectId } : {}),
              ...(query.type ? { substitution_type: query.type } : {}),
            },
          },
          signal,
        }),
      );
      return {
        periodStart: data.period_start,
        periodEnd: data.period_end,
        previousStart: data.previous_period_start,
        previousEnd: data.previous_period_end,
        totalCount: data.total_count,
        currentCount: data.current_count,
        previousCount: data.previous_count,
        classSwapCount: data.class_swap_count,
        previousClassSwapCount: data.previous_class_swap_count,
        inProgress: data.current_period_in_progress ?? false,
        termId: data.term_id ?? null,
        deltaPercent: data.delta_percent ?? null,
        requestersCount: data.requesters_count,
        requesters: data.requesters.map((item) => ({
          teacherId: item.teacher_id,
          teacherName: item.teacher_name,
          count: item.count,
        })),
        teacher: data.teacher
          ? {
              teacherId: data.teacher.teacher_id,
              teacherName: data.teacher.teacher_name,
              requestedCount: data.teacher.requested_count,
              performedCount: data.teacher.performed_count,
            }
          : null,
        bucket: data.bucket,
        series: data.series.map((bar) => ({ start: bar.bucket_start, count: bar.count })),
      };
    },

    async pending() {
      const data = await call((signal) => client.GET('/v1/dashboard/pending', { signal }));
      return {
        withoutSubstitute: data.without_substitute_count,
        overdue: data.overdue_count,
        reviewRequired: data.review_required_count,
        nextWithoutSubstitute: data.next_without_substitute
          ? {
              date: data.next_without_substitute.date,
              startTime: data.next_without_substitute.start_time,
            }
          : null,
      };
    },
  };
}
