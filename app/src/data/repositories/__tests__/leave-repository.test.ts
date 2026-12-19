import { createApiClient } from '@/data/api/client';
import { NetworkError } from '@/domain/errors';

import { createLeaveRepository } from '../leave-repository';

jest.mock('@/firebase', () => ({}));

function setup(answer: () => Response) {
  const requests: Request[] = [];
  const fetchMock = jest.fn(async (input: Request) => {
    requests.push(input);
    return answer();
  });
  const client = createApiClient({
    baseUrl: 'https://api.test',
    appVersion: '0.1.0',
    getIdToken: async () => 'token',
    fetch: fetchMock as unknown as typeof globalThis.fetch,
  });
  return { repository: createLeaveRepository(client), requests };
}

const slot = {
  time_slot_id: 's2',
  name: '2º',
  shift: 'MORNING',
  start_time: '08:20',
  end_time: '09:10',
  order: 2,
};

describe('leave repository (V-04, C-33, C-38)', () => {
  it('reads the lessons of the period with the commitments of D6', async () => {
    const { repository, requests } = setup(() =>
      Response.json({
        items: [
          {
            date: '2026-11-03',
            subject_offering_id: 'o-mat2',
            subject_name: 'Matemática II',
            class_id: 'k-2a',
            class_name: '2º Ano Teste',
            course_id: 'c-1',
            course_name: 'Curso Teste',
            time_slots: [slot],
            open_substitution_id: 'sub-open',
          },
        ],
        substitute_commitments: [
          {
            substitution_id: 'sub-9',
            status: 'CONFIRMED',
            side: 'MAIN',
            date: '2026-11-04',
            start_time: '13:30',
            end_time: '15:10',
            subject_name: 'Física I',
            class_name: '1º Ano Teste',
            teacher_name: 'Eduarda Teste',
          },
        ],
      }),
    );

    const period = await repository.period('u-carla', '2026-11-02', '2026-11-07');

    const url = new URL(requests[0]!.url);
    expect(url.pathname).toBe('/v1/teachers/u-carla/schedule-occurrences');
    expect(Object.fromEntries(url.searchParams)).toEqual({
      date_from: '2026-11-02',
      date_to: '2026-11-07',
      substitute_commitments: 'true',
    });
    expect(period.lessons[0]).toMatchObject({
      date: '2026-11-03',
      offeringId: 'o-mat2',
      openSubstitutionId: 'sub-open',
    });
    expect(period.commitments).toEqual([
      {
        substitutionId: 'sub-9',
        status: 'CONFIRMED',
        side: 'MAIN',
        date: '2026-11-04',
        startTime: '13:30',
        endTime: '15:10',
        subjectName: 'Física I',
        className: '1º Ano Teste',
        teacherName: 'Eduarda Teste',
      },
    ]);
  });

  it('creates every lesson at once with the declaration and maps each result', async () => {
    const { repository, requests } = setup(() =>
      Response.json(
        {
          leave: { id: 'lv-1', start_date: '2026-11-02', end_date: '2026-11-07' },
          results: [
            {
              outcome: 'DONE',
              substitution_id: 'sub-1',
              substitution: null,
              dropped: 'SUBSTITUTE',
              dropped_teacher_id: 'u-henrique',
              dropped_teacher_name: 'Henrique Teste',
              problem: {
                code: 'SCHEDULE_CONFLICT',
                conflicts: [{ code: 'SUBSTITUTE_BUSY' }],
                errors: [],
              },
            },
            {
              outcome: 'DONE',
              substitution_id: 'sub-2',
              substitution: null,
              dropped: null,
              dropped_teacher_id: null,
              dropped_teacher_name: null,
              problem: null,
            },
          ],
        },
        { status: 201 },
      ),
    );

    const created = await repository.create(
      {
        requesterId: null,
        startDate: '2026-11-02',
        endDate: '2026-11-07',
        justification: '  Licença para capacitação.  ',
        lessons: [
          {
            offeringId: 'o-mat2',
            date: '2026-11-03',
            timeSlotIds: ['s2'],
            substituteId: 'u-henrique',
            classSwap: null,
          },
          {
            offeringId: 'o-mat3',
            date: '2026-11-04',
            timeSlotIds: ['s4'],
            substituteId: null,
            classSwap: {
              teacherId: 'u-ju',
              offeringId: 'o-lp',
              date: '2026-11-13',
              timeSlotIds: ['s4'],
            },
          },
        ],
      },
      'key-1',
    );

    expect(requests[0]!.method).toBe('POST');
    expect(new URL(requests[0]!.url).pathname).toBe('/v1/leaves');
    expect(requests[0]!.headers.get('Idempotency-Key')).toBe('key-1');
    expect(await requests[0]!.json()).toEqual({
      start_date: '2026-11-02',
      end_date: '2026-11-07',
      justification: 'Licença para capacitação.',
      has_activity_declaration: true,
      lessons: [
        {
          subject_offering_id: 'o-mat2',
          substitution_date: '2026-11-03',
          time_slot_ids: ['s2'],
          substitution_type: 'ACTIVITY_APPLICATION',
          substitute_teacher_id: 'u-henrique',
        },
        {
          subject_offering_id: 'o-mat3',
          substitution_date: '2026-11-04',
          time_slot_ids: ['s4'],
          substitution_type: 'CLASS_SWAP',
          class_swap: {
            swap_teacher_id: 'u-ju',
            swap_subject_offering_id: 'o-lp',
            swap_date: '2026-11-13',
            swap_time_slot_ids: ['s4'],
          },
        },
      ],
    });
    expect(created.leave).toEqual({ id: 'lv-1', startDate: '2026-11-02', endDate: '2026-11-07' });
    expect(created.results[0]).toEqual({
      outcome: 'DONE',
      substitutionId: 'sub-1',
      dropped: 'SUBSTITUTE',
      droppedTeacherName: 'Henrique Teste',
      problem: {
        code: 'SCHEDULE_CONFLICT',
        validation: { conflicts: [{ code: 'SUBSTITUTE_BUSY' }], fieldErrors: [] },
      },
    });
  });

  it('accepts lessons at once, each with the version seen (C-35)', async () => {
    const { repository, requests } = setup(() =>
      Response.json({
        results: [
          {
            outcome: 'FAILED',
            substitution_id: 'sub-6',
            substitution: null,
            dropped: null,
            dropped_teacher_id: null,
            dropped_teacher_name: null,
            problem: {
              code: 'SCHEDULE_CONFLICT',
              conflicts: [{ code: 'SUBSTITUTE_SCHEDULE_CONFLICT' }],
              errors: [],
            },
          },
        ],
      }),
    );

    const results = await repository.accept('lv-1', [{ substitutionId: 'sub-6', version: 3 }]);

    expect(requests[0]!.method).toBe('POST');
    expect(new URL(requests[0]!.url).pathname).toBe('/v1/leaves/lv-1/accept');
    expect(await requests[0]!.json()).toEqual({
      items: [{ substitution_id: 'sub-6', version: 3 }],
    });
    expect(results[0]).toMatchObject({ outcome: 'FAILED', substitutionId: 'sub-6' });
  });

  it('waits 60 s for the creation: a retry may queue behind the first', async () => {
    jest.useFakeTimers();
    try {
      const signals: AbortSignal[] = [];
      const fetchMock = jest.fn(
        (input: Request) =>
          new Promise<Response>((_resolve, reject) => {
            signals.push(input.signal);
            input.signal.addEventListener('abort', () => reject(new Error('aborted')));
          }),
      );
      const repository = createLeaveRepository(
        createApiClient({
          baseUrl: 'https://api.test',
          appVersion: '0.1.0',
          getIdToken: async () => 'token',
          fetch: fetchMock as unknown as typeof globalThis.fetch,
        }),
      );
      const created = repository
        .create(
          {
            requesterId: null,
            startDate: '2026-11-02',
            endDate: '2026-11-02',
            justification: 'Licença.',
            lessons: [
              {
                offeringId: 'o-1',
                date: '2026-11-02',
                timeSlotIds: ['s1'],
                substituteId: null,
                classSwap: null,
              },
            ],
          },
          'key-1',
        )
        .catch((error: unknown) => error);

      await jest.advanceTimersByTimeAsync(20_000);
      expect(signals[0]!.aborted).toBe(false);
      await jest.advanceTimersByTimeAsync(41_000);

      expect(await created).toBeInstanceOf(NetworkError);
    } finally {
      jest.useRealTimers();
    }
  });

  it('cancels the open lessons with one reason, and changes their justification (C-36, C-39)', async () => {
    const { repository, requests } = setup(() => Response.json({ results: [] }));

    await repository.cancel('lv-1', '  Voltei antes.  ');
    await repository.updateJustification('lv-1', '  Licença médica.  ');

    expect(requests[0]!.method).toBe('POST');
    expect(new URL(requests[0]!.url).pathname).toBe('/v1/leaves/lv-1/cancel');
    expect(await requests[0]!.json()).toEqual({ cancellation_reason: 'Voltei antes.' });
    expect(requests[1]!.method).toBe('PUT');
    expect(new URL(requests[1]!.url).pathname).toBe('/v1/leaves/lv-1/justification');
    expect(await requests[1]!.json()).toEqual({
      justification: 'Licença médica.',
      has_activity_declaration: true,
    });
  });

  it('reads no leave when nothing was created', async () => {
    const { repository } = setup(() =>
      Response.json({
        leave: null,
        results: [
          {
            outcome: 'FAILED',
            substitution_id: null,
            substitution: null,
            dropped: null,
            dropped_teacher_id: null,
            dropped_teacher_name: null,
            problem: { code: 'DUPLICATE_SUBSTITUTION', conflicts: [], errors: [] },
          },
        ],
      }),
    );

    const created = await repository.create(
      {
        requesterId: 'u-carla',
        startDate: '2026-11-02',
        endDate: '2026-11-02',
        justification: 'Licença.',
        lessons: [
          {
            offeringId: 'o-1',
            date: '2026-11-02',
            timeSlotIds: ['s1'],
            substituteId: null,
            classSwap: null,
          },
        ],
      },
      'key-2',
    );

    expect(created.leave).toBeNull();
    expect(created.results[0]!.outcome).toBe('FAILED');
  });
});
