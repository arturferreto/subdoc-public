import { call } from '@/data/api/call';
import type { ApiClient } from '@/data/api/client';
import type { SubstitutionStatus, SubstitutionType } from '@/domain/enums';

export interface ExportQuery {
  dateFrom: string;
  dateTo: string;
  teacherId: string | null;
  courseId: string | null;
  classId: string | null;
  subjectId: string | null;
  type: SubstitutionType | null;
  statuses: SubstitutionStatus[] | null;
  includeCancelled: boolean;
}

export interface CsvFile {
  fileName: string;
  content: string;
}

export interface ExportRepository {
  count(query: ExportQuery): Promise<number>;
  csv(query: ExportQuery): Promise<CsvFile>;
}

const CSV_TIMEOUT_MS = 60_000;
const BOM = '\uFEFF';

function params(query: ExportQuery) {
  return {
    date_from: query.dateFrom,
    date_to: query.dateTo,
    ...(query.teacherId ? { teacher_id: query.teacherId } : {}),
    ...(query.courseId ? { course_id: query.courseId } : {}),
    ...(query.classId ? { class_id: query.classId } : {}),
    ...(query.subjectId ? { subject_id: query.subjectId } : {}),
    ...(query.type ? { substitution_type: query.type } : {}),
    ...(query.statuses ? { status: query.statuses } : {}),
    include_cancelled: query.includeCancelled,
  };
}

function fileNameOf(response: Response, query: ExportQuery): string {
  const named = /filename="?([^";]+)"?/.exec(response.headers.get('Content-Disposition') ?? '');
  return named?.[1] ?? `substituicoes_${query.dateFrom}_${query.dateTo}.csv`;
}

export function createExportRepository(client: ApiClient): ExportRepository {
  return {
    async count(query) {
      const summary = await call((signal) =>
        client.GET('/v1/exports/substitutions/summary', {
          params: { query: params(query) },
          signal,
        }),
      );
      return summary.total_count;
    },

    async csv(query) {
      let fileName = '';
      const content = await call(async (signal) => {
        const result = await client.GET('/v1/exports/substitutions.csv', {
          params: { query: params(query) },
          parseAs: 'text',
          signal,
        });
        fileName = fileNameOf(result.response, query);
        return result;
      }, CSV_TIMEOUT_MS);
      return { fileName, content: content.startsWith(BOM) ? content : BOM + content };
    },
  };
}
