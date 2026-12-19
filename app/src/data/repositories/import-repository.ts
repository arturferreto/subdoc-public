import { call } from '@/data/api/call';
import type { ApiClient } from '@/data/api/client';
import type { components } from '@/data/api/schema.gen';
import type { ImportJob, ImportRow, ImportType, PickedFile } from '@/domain/models/import';
import { pickedFilePart } from '@/services/pick-file';

import type { CsvFile } from './export-repository';

export interface ImportRowsPage {
  items: ImportRow[];
  nextCursor: string | null;
}

export interface ImportRepository {
  start(type: ImportType, file: PickedFile): Promise<ImportJob>;
  get(id: string): Promise<ImportJob>;
  rows(id: string, onlyErrors: boolean, cursor: string | null): Promise<ImportRowsPage>;
  confirm(id: string, idempotencyKey: string): Promise<ImportJob>;
  template(type: ImportType): Promise<CsvFile>;
}

const ROWS_PAGE = 50;
const LONG_TIMEOUT_MS = 60_000;
const CONFIRM_TIMEOUT_MS = 300_000;
const BOM = '\uFEFF';

type JobDto = components['schemas']['ImportJob'];
type RowDto = components['schemas']['ImportRow'];

function toRow(row: RowDto): ImportRow {
  return { line: row.row_number, data: row.data, action: row.action ?? null, errors: row.errors };
}

function toJob(job: JobDto): ImportJob {
  return {
    id: job.id,
    type: job.import_type,
    status: job.status,
    fileName: job.file_name,
    totalRows: job.total_rows,
    validRows: job.valid_rows,
    errorRows: job.error_rows,
    newRows: job.new_rows,
    updateRows: job.update_rows,
    persistedRows: job.persisted_rows,
    preview: job.preview.map(toRow),
    updatedAt: new Date(job.updated_at),
  };
}

export function createImportRepository(client: ApiClient): ImportRepository {
  return {
    async start(type, file) {
      const form = new FormData();
      form.append('import_type', type);
      form.append('file', pickedFilePart(file));
      const job = await call(
        (signal) =>
          client.POST('/v1/imports', {
            body: { file: file.name, import_type: type },
            bodySerializer: () => form,
            signal,
          }),
        LONG_TIMEOUT_MS,
      );
      return toJob(job);
    },

    async get(id) {
      const job = await call((signal) =>
        client.GET('/v1/imports/{import_id}', { params: { path: { import_id: id } }, signal }),
      );
      return toJob(job);
    },

    async rows(id, onlyErrors, cursor) {
      const page = await call((signal) =>
        client.GET('/v1/imports/{import_id}/rows', {
          params: {
            path: { import_id: id },
            query: {
              only_errors: onlyErrors,
              limit: ROWS_PAGE,
              ...(cursor ? { cursor } : {}),
            },
          },
          signal,
        }),
      );
      return { items: page.items.map(toRow), nextCursor: page.next_cursor ?? null };
    },

    async confirm(id, idempotencyKey) {
      const job = await call(
        (signal) =>
          client.POST('/v1/imports/{import_id}/confirm', {
            params: { path: { import_id: id }, header: { 'Idempotency-Key': idempotencyKey } },
            signal,
          }),
        CONFIRM_TIMEOUT_MS,
      );
      return toJob(job);
    },

    async template(type) {
      let fileName = `modelo_${type.toLowerCase()}.csv`;
      const content = await call(async (signal) => {
        const result = await client.GET('/v1/import-templates/{import_type}', {
          params: { path: { import_type: type } },
          parseAs: 'text',
          signal,
        });
        const named = /filename="?([^";]+)"?/.exec(
          result.response.headers.get('Content-Disposition') ?? '',
        );
        if (named?.[1]) fileName = named[1];
        return result;
      });
      return { fileName, content: content.startsWith(BOM) ? content : BOM + content };
    },
  };
}
