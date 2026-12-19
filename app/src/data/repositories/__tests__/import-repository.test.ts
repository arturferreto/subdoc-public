import { createApiClient } from '@/data/api/client';
import { NetworkError } from '@/data/api/errors';

import { createImportRepository } from '../import-repository';

function setup(answer: (request: Request) => Response | Promise<Response>) {
  const requests: Request[] = [];
  const fetchMock = jest.fn(async (input: Request) => {
    requests.push(input);
    return answer(input);
  });
  const client = createApiClient({
    baseUrl: 'https://api.test',
    appVersion: '0.1.0',
    getIdToken: async () => 'token',
    fetch: fetchMock as unknown as typeof globalThis.fetch,
  });
  return { repository: createImportRepository(client), requests };
}

const jobDto = {
  id: 'job-1',
  import_type: 'CLASSES',
  status: 'VALIDATED',
  file_name: 'turmas.csv',
  total_rows: 15,
  valid_rows: 13,
  error_rows: 2,
  new_rows: 10,
  update_rows: 2,
  persisted_rows: 0,
  preview: [
    {
      row_number: 1,
      data: { course_acronym: 'INF', name: '1º Ano', year: '2026' },
      action: 'CREATE',
      errors: [],
    },
    {
      row_number: 8,
      data: { course_acronym: 'TII', name: '2º Ano', year: '2026' },
      errors: [
        { column: 'course_acronym', code: 'REFERENCE_NOT_FOUND', message: 'Curso TII não existe.' },
      ],
    },
  ],
  created_at: '2026-10-16T10:00:00Z',
  updated_at: '2026-10-16T10:00:05Z',
};

describe('import repository (M8, C-24)', () => {
  it('sends the file with its type and maps the checked job', async () => {
    const { repository, requests } = setup(() => Response.json(jobDto, { status: 201 }));
    const append = jest.spyOn(FormData.prototype, 'append');

    const job = await repository.start('CLASSES', {
      uri: 'file:///picked/turmas.csv',
      name: 'turmas.csv',
      size: 1200,
      mimeType: 'text/csv',
    });

    expect(requests[0]!.method).toBe('POST');
    expect(new URL(requests[0]!.url).pathname).toBe('/v1/imports');
    expect(append).toHaveBeenCalledWith('import_type', 'CLASSES');
    expect(append).toHaveBeenCalledWith(
      'file',
      expect.objectContaining({
        name: 'turmas.csv',
        type: 'text/csv',
        bytes: expect.any(Function),
      }),
    );
    append.mockRestore();
    expect(job).toMatchObject({
      id: 'job-1',
      type: 'CLASSES',
      status: 'VALIDATED',
      errorRows: 2,
      newRows: 10,
      updateRows: 2,
    });
    expect(job.preview[0]).toEqual({
      line: 1,
      data: { course_acronym: 'INF', name: '1º Ano', year: '2026' },
      action: 'CREATE',
      errors: [],
    });
    expect(job.preview[1]).toMatchObject({ line: 8, action: null });
  });

  it('pages the lines, only the ones with errors when asked', async () => {
    const { repository, requests } = setup(() =>
      Response.json({ items: [jobDto.preview[1]], next_cursor: '8' }),
    );

    const page = await repository.rows('job-1', true, null);

    const url = new URL(requests[0]!.url);
    expect(url.pathname).toBe('/v1/imports/job-1/rows');
    expect(Object.fromEntries(url.searchParams)).toEqual({ only_errors: 'true', limit: '50' });
    expect(page.nextCursor).toBe('8');
    expect(page.items[0]!.errors[0]!.message).toBe('Curso TII não existe.');
  });

  it('confirms with the key of the attempt', async () => {
    const { repository, requests } = setup(() =>
      Response.json({ ...jobDto, status: 'COMPLETED', persisted_rows: 12 }),
    );

    const job = await repository.confirm('job-1', 'key-1');

    expect(new URL(requests[0]!.url).pathname).toBe('/v1/imports/job-1/confirm');
    expect(requests[0]!.headers.get('Idempotency-Key')).toBe('key-1');
    expect(job).toMatchObject({ status: 'COMPLETED', persistedRows: 12 });
  });

  it('waits up to 5 minutes for the confirmation to write', async () => {
    jest.useFakeTimers();
    try {
      let aborted = false;
      const { repository } = setup(
        (request) =>
          new Promise<Response>((_, reject) => {
            request.signal.addEventListener('abort', () => {
              aborted = true;
              reject(new Error('aborted'));
            });
          }),
      );

      const confirming = repository.confirm('job-1', 'key-1').catch((error: unknown) => error);
      await jest.advanceTimersByTimeAsync(299_000);
      expect(aborted).toBe(false);
      await jest.advanceTimersByTimeAsync(2_000);

      expect(aborted).toBe(true);
      await expect(confirming).resolves.toBeInstanceOf(NetworkError);
    } finally {
      jest.useRealTimers();
    }
  });

  it('takes the template with its name, keeping the BOM for Excel', async () => {
    const { repository } = setup(
      () =>
        new Response('course_acronym;name;year\r\nINF;1º Ano;2026\r\n', {
          headers: { 'Content-Disposition': 'attachment; filename="modelo_turmas.csv"' },
        }),
    );

    const file = await repository.template('CLASSES');

    expect(file.fileName).toBe('modelo_turmas.csv');
    expect(file.content.startsWith(String.fromCharCode(0xfeff))).toBe(true);
  });
});
