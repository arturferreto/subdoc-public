import { ApiError, NetworkError, toApiError } from './errors';

interface FetchResult<T> {
  data?: T;
  error?: unknown;
  response: Response;
}

const DEFAULT_TIMEOUT_MS = 15_000;

export async function call<T>(
  request: (signal: AbortSignal) => Promise<FetchResult<T>>,
  timeoutMs: number = DEFAULT_TIMEOUT_MS,
): Promise<T> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  let result: FetchResult<T>;
  try {
    result = await request(controller.signal);
  } catch (error) {
    throw new NetworkError(error);
  } finally {
    clearTimeout(timer);
  }
  if (!result.response.ok) {
    throw toApiError(
      result.response.status,
      result.error,
      result.response.headers.get('Retry-After'),
    );
  }
  if (result.data === undefined) {
    throw new ApiError(result.response.status, null);
  }
  return result.data;
}

export async function callWithoutBody(request: Parameters<typeof call<unknown>>[0]): Promise<void> {
  await call(async (signal) => {
    const result = await request(signal);
    return result.response.ok ? { ...result, data: result.data ?? null } : result;
  });
}
