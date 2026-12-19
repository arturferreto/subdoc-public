import { createApiClient } from '@/data/api/client';

import { createAchievementRepository } from '../achievement-repository';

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
  return { repository: createAchievementRepository(client), requests };
}

const locked = { unlocked_at: null, unlocked_by: null, celebrated: false, from_history: false };

describe('achievement repository (V-03, C-30, C-31)', () => {
  it('reads the own achievements and maps them', async () => {
    const { repository, requests } = setup(() =>
      Response.json({
        total_periods: 7,
        level: 'BRONZE',
        levels: [
          { level: 'BRONZE', min_periods: 5 },
          { level: 'SILVER', min_periods: 10 },
        ],
        achievements: [
          {
            code: 'LIFESAVER',
            unlocked_at: '2026-10-14T18:10:00Z',
            progress: null,
            shifts_done: null,
            unlocked_by: {
              substitution_id: 'sub-14',
              date: '2026-10-14',
              start_time: '13:30',
              end_time: '15:10',
              subject_name: 'Sociologia',
              class_name: '3º Ano Teste',
            },
            celebrated: false,
            from_history: true,
          },
          {
            ...locked,
            code: 'ALL_SHIFTS',
            progress: { current: 2, target: 3 },
            shifts_done: ['MORNING', 'AFTERNOON'],
          },
          { ...locked, code: 'NEW_ONE', progress: null, shifts_done: null },
        ],
      }),
    );

    const view = await repository.read();

    expect(new URL(requests[0]!.url).pathname).toBe('/v1/me/achievements');
    expect(view).toEqual({
      totalPeriods: 7,
      level: 'BRONZE',
      levels: [
        { level: 'BRONZE', minPeriods: 5 },
        { level: 'SILVER', minPeriods: 10 },
      ],
      achievements: [
        {
          code: 'LIFESAVER',
          unlockedAt: new Date('2026-10-14T18:10:00Z'),
          progress: null,
          shiftsDone: null,
          unlockedBy: {
            substitutionId: 'sub-14',
            date: '2026-10-14',
            startTime: '13:30',
            endTime: '15:10',
            subjectName: 'Sociologia',
            className: '3º Ano Teste',
          },
          celebrated: false,
          fromHistory: true,
        },
        {
          code: 'ALL_SHIFTS',
          unlockedAt: null,
          progress: { current: 2, target: 3 },
          shiftsDone: ['MORNING', 'AFTERNOON'],
          unlockedBy: null,
          celebrated: false,
          fromHistory: false,
        },
      ],
    });
  });

  it('reads no level before Bronze', async () => {
    const { repository } = setup(() =>
      Response.json({ total_periods: 0, level: null, levels: [], achievements: [] }),
    );

    expect((await repository.read()).level).toBeNull();
  });

  it('sends the codes the sheet showed', async () => {
    const { repository, requests } = setup(() => new Response(null, { status: 204 }));

    await repository.celebrate(['LIFESAVER', 'LEVEL_BRONZE']);

    expect(requests[0]!.method).toBe('POST');
    expect(new URL(requests[0]!.url).pathname).toBe('/v1/me/achievements/celebrated');
    expect(await requests[0]!.json()).toEqual({ codes: ['LIFESAVER', 'LEVEL_BRONZE'] });
  });
});
