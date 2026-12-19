import { getCurrentIdToken } from '@/firebase';
import { appConfig } from '@/services/config';

import { createApiClient, type ApiClient } from './client';

let client: ApiClient | null = null;

export function apiClient(): ApiClient {
  client ??= createApiClient({
    baseUrl: appConfig.apiUrl ?? 'http://api.not-configured.invalid',
    appVersion: appConfig.appVersion,
    getIdToken: () => getCurrentIdToken(false),
  });
  return client;
}
