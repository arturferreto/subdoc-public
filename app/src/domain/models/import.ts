export type ImportType =
  | 'USERS'
  | 'COURSES'
  | 'SUBJECTS'
  | 'CLASSES'
  | 'SUBJECT_OFFERINGS'
  | 'TIME_SLOTS'
  | 'TEACHING_SCHEDULES'
  | 'ACADEMIC_CALENDAR'
  | 'LEGACY_SUBSTITUTIONS';

export const IMPORT_ORDER: readonly ImportType[] = [
  'USERS',
  'COURSES',
  'SUBJECTS',
  'CLASSES',
  'SUBJECT_OFFERINGS',
  'TIME_SLOTS',
  'TEACHING_SCHEDULES',
  'ACADEMIC_CALENDAR',
  'LEGACY_SUBSTITUTIONS',
];

export const IMPORT_NEEDS: Record<ImportType, readonly ImportType[]> = {
  USERS: [],
  COURSES: [],
  SUBJECTS: [],
  CLASSES: ['COURSES'],
  SUBJECT_OFFERINGS: ['CLASSES', 'SUBJECTS'],
  TIME_SLOTS: [],
  TEACHING_SCHEDULES: ['USERS', 'SUBJECT_OFFERINGS', 'TIME_SLOTS'],
  ACADEMIC_CALENDAR: [],
  LEGACY_SUBSTITUTIONS: ['USERS', 'SUBJECT_OFFERINGS', 'TIME_SLOTS'],
};

export interface PickedFile {
  uri: string;
  name: string;
  size: number | null;
  mimeType: string | null;
}

export const MAX_IMPORT_BYTES = 10 * 1024 * 1024;

export type ImportStatus = 'UPLOADED' | 'VALIDATED' | 'CONFIRMED' | 'COMPLETED' | 'FAILED';

export interface ImportRow {
  line: number;
  data: Record<string, string | null>;
  action: 'CREATE' | 'UPDATE' | 'SKIP' | null;
  errors: { column: string; code: string; message: string }[];
}

export interface ImportJob {
  id: string;
  type: ImportType;
  status: ImportStatus;
  fileName: string | null;
  totalRows: number;
  validRows: number;
  errorRows: number;
  newRows: number;
  updateRows: number;
  persistedRows: number;
  preview: ImportRow[];
  updatedAt: Date;
}

export function unchangedRows(job: Pick<ImportJob, 'validRows' | 'newRows' | 'updateRows'>) {
  return job.validRows - job.newRows - job.updateRows;
}

export function rowsToWrite(job: Pick<ImportJob, 'newRows' | 'updateRows'>) {
  return job.newRows + job.updateRows;
}
