import { ApiError, type FieldProblem } from '@/domain/errors';

import type { components } from './schema.gen';

export { ApiError, NetworkError, supportCode, type FieldProblem } from '@/domain/errors';

export type ProblemCode = components['schemas']['ProblemCode'];

interface ProblemLike {
  code?: unknown;
  trace_id?: unknown;
  errors?: unknown;
  conflicts?: unknown;
}

function fieldProblems(value: unknown): FieldProblem[] {
  if (!Array.isArray(value)) {
    return [];
  }
  return value.flatMap((item: unknown) => {
    const entry = item as { field?: unknown; code?: unknown; message?: unknown } | null;
    return typeof entry?.field === 'string' && typeof entry.code === 'string'
      ? [
          {
            field: entry.field,
            code: entry.code,
            ...(typeof entry.message === 'string' ? { message: entry.message } : {}),
          },
        ]
      : [];
  });
}

function conflictList(value: unknown): Record<string, unknown>[] {
  return Array.isArray(value)
    ? value.filter(
        (item): item is Record<string, unknown> => typeof item === 'object' && item !== null,
      )
    : [];
}

function retryAfterSeconds(value: string | null | undefined): number | null {
  if (!value || !/^[0-9]+$/.test(value.trim())) return null;
  return Number(value.trim());
}

export function toApiError(
  status: number,
  body: unknown,
  retryAfter: string | null = null,
): ApiError {
  const problem = (typeof body === 'object' && body !== null ? body : {}) as ProblemLike;
  const code = typeof problem.code === 'string' ? problem.code : null;
  const traceId = typeof problem.trace_id === 'string' ? problem.trace_id : null;
  return new ApiError(
    status,
    code,
    traceId,
    fieldProblems(problem.errors),
    conflictList(problem.conflicts),
    retryAfterSeconds(retryAfter),
  );
}
