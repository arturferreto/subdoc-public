import createClient, { type Client } from 'openapi-fetch';

import {
  appVersionMiddleware,
  authMiddleware,
  ifMatchMiddleware,
  type IdTokenProvider,
} from './middleware';
import type { paths } from './schema.gen';

export type ApiClient = Client<paths>;

export interface ApiClientOptions {
  baseUrl: string;
  appVersion: string;
  getIdToken?: IdTokenProvider;
  fetch?: typeof globalThis.fetch;
}

const signedOut: IdTokenProvider = async () => null;

export function createApiClient(options: ApiClientOptions): ApiClient {
  const client = createClient<paths>({
    baseUrl: options.baseUrl,
    ...(options.fetch ? { fetch: options.fetch } : {}),
  });
  client.use(
    authMiddleware(options.getIdToken ?? signedOut),
    appVersionMiddleware(options.appVersion),
    ifMatchMiddleware(),
  );
  return client;
}
