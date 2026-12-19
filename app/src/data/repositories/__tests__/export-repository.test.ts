import { createApiClient } from '@/data/api/client';

import { createExportRepository, type ExportQuery } from '../export-repository';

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
  return { repository: createExportRepository(client), requests };
}

const query: ExportQuery = {
  dateFrom: '2026-09-13',
  dateTo: '2026-10-13',
  teacherId: 'u-bia',
  courseId: null,
  classId: null,
  subjectId: null,
  type: 'CLASS_SWAP',
  statuses: null,
  includeCancelled: false,
};

describe('export repository (M8 B1, §61–62)', () => {
  it('counts with the chosen filters only', async () => {
    const { repository, requests } = setup(() => Response.json({ total_count: 128 }));

    await expect(repository.count(query)).resolves.toBe(128);

    const url = new URL(requests[0]!.url);
    expect(url.pathname).toBe('/v1/exports/substitutions/summary');
    expect(Object.fromEntries(url.searchParams)).toEqual({
      date_from: '2026-09-13',
      date_to: '2026-10-13',
      teacher_id: 'u-bia',
      substitution_type: 'CLASS_SWAP',
      include_cancelled: 'false',
    });
  });

  it('sends the chosen statuses, one param each', async () => {
    const { repository, requests } = setup(() => Response.json({ total_count: 3 }));

    await repository.count({ ...query, statuses: ['COMPLETED', 'CONFIRMED'] });

    expect(new URL(requests[0]!.url).searchParams.getAll('status')).toEqual([
      'COMPLETED',
      'CONFIRMED',
    ]);
  });

  it('takes the file with the server name and keeps the BOM for Excel', async () => {
    const { repository, requests } = setup(
      () =>
        new Response('\uFEFFSolicitante;Substituto\nAna;Bia\n', {
          headers: {
            'Content-Type': 'text/csv; charset=utf-8',
            'Content-Disposition': 'attachment; filename="substituicoes_2026-09-13_2026-10-13.csv"',
          },
        }),
    );

    const file = await repository.csv(query);

    expect(new URL(requests[0]!.url).pathname).toBe('/v1/exports/substitutions.csv');
    expect(file.fileName).toBe('substituicoes_2026-09-13_2026-10-13.csv');
    expect(file.content).toBe('\uFEFFSolicitante;Substituto\nAna;Bia\n');
  });

  it('names the file from the dates when the server does not', async () => {
    const { repository } = setup(() => new Response('Solicitante\n'));

    const file = await repository.csv(query);

    expect(file.fileName).toBe('substituicoes_2026-09-13_2026-10-13.csv');
    expect(file.content.startsWith('\uFEFF')).toBe(true);
  });
});
