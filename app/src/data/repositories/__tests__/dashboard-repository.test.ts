import { createApiClient } from '@/data/api/client';

import { createDashboardRepository } from '../dashboard-repository';

function setup(body: unknown) {
  const requests: Request[] = [];
  const fetchMock = jest.fn(async (input: Request) => {
    requests.push(input);
    return Response.json(body);
  });
  const client = createApiClient({
    baseUrl: 'https://api.test',
    appVersion: '0.1.0',
    getIdToken: async () => 'token',
    fetch: fetchMock as unknown as typeof globalThis.fetch,
  });
  return { repository: createDashboardRepository(client), requests };
}

const answer = {
  period_start: '2026-09-01',
  period_end: '2026-10-13',
  previous_period_start: '2026-07-20',
  previous_period_end: '2026-08-31',
  total_count: 312,
  current_count: 48,
  previous_count: 43,
  class_swap_count: 9,
  previous_class_swap_count: 12,
  current_period_in_progress: true,
  overdue_count: 2,
  term_id: null,
  delta_percent: 11.6,
  requesters_count: 1,
  requesters: [{ teacher_id: 'u-ana', teacher_name: 'Ana Teste', count: 6 }],
  teacher: null,
  bucket: 'WEEK',
  series: [{ bucket_start: '2026-09-01', count: 3 }],
};

describe('dashboard repository (M8 B2, C-22, C-23)', () => {
  it('reads a custom range with its filters and maps the answer', async () => {
    const { repository, requests } = setup(answer);

    const dashboard = await repository.read({
      period: 'CUSTOM',
      dateFrom: '2026-09-01',
      dateTo: '2026-10-13',
      teacherId: null,
      courseId: 'c-alfa',
      classId: null,
      subjectId: null,
      type: 'CLASS_SWAP',
    });

    const url = new URL(requests[0]!.url);
    expect(url.pathname).toBe('/v1/dashboard');
    expect(Object.fromEntries(url.searchParams)).toEqual({
      period: 'CUSTOM',
      date_from: '2026-09-01',
      date_to: '2026-10-13',
      course_id: 'c-alfa',
      substitution_type: 'CLASS_SWAP',
    });
    expect(dashboard).toMatchObject({
      periodStart: '2026-09-01',
      previousEnd: '2026-08-31',
      currentCount: 48,
      classSwapCount: 9,
      previousClassSwapCount: 12,
      inProgress: true,
      deltaPercent: 11.6,
      requesters: [{ teacherId: 'u-ana', teacherName: 'Ana Teste', count: 6 }],
      bucket: 'WEEK',
      series: [{ start: '2026-09-01', count: 3 }],
    });
  });

  it('sends no end date outside a custom range', async () => {
    const { repository, requests } = setup(answer);

    await repository.read({
      period: 'MONTH',
      dateFrom: null,
      dateTo: '2026-10-13',
      teacherId: null,
      courseId: null,
      classId: null,
      subjectId: null,
      type: null,
    });

    expect(Object.fromEntries(new URL(requests[0]!.url).searchParams)).toEqual({
      period: 'MONTH',
    });
  });

  it('reads the pending lines of the hub', async () => {
    const { repository, requests } = setup({
      without_substitute_count: 3,
      overdue_count: 2,
      review_required_count: 1,
      next_without_substitute: { date: '2026-10-14', start_time: '19:00' },
    });

    await expect(repository.pending()).resolves.toEqual({
      withoutSubstitute: 3,
      overdue: 2,
      reviewRequired: 1,
      nextWithoutSubstitute: { date: '2026-10-14', startTime: '19:00' },
    });
    expect(new URL(requests[0]!.url).pathname).toBe('/v1/dashboard/pending');
  });
});
