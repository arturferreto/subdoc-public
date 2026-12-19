export interface FieldProblem {
  field: string;
  code: string;
  message?: string;
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string | null,
    readonly traceId: string | null = null,
    readonly fieldErrors: readonly FieldProblem[] = [],
    readonly conflicts: readonly Record<string, unknown>[] = [],
    readonly retryAfterSeconds: number | null = null,
  ) {
    super(`API error ${status}${code ? ` ${code}` : ''}`);
    this.name = 'ApiError';
  }
}

export class NetworkError extends Error {
  constructor(cause?: unknown) {
    super('Network request failed', { cause });
    this.name = 'NetworkError';
  }
}

export function supportCode(error: unknown): string {
  if (error instanceof ApiError) {
    return `ERR-${error.status}${error.code ? `-${error.code}` : ''}`;
  }
  if (error instanceof NetworkError) {
    return 'ERR-NETWORK';
  }
  return 'ERR-UNKNOWN';
}
