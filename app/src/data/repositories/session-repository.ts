import type { ApiClient } from '@/data/api/client';
import { call } from '@/data/api/call';
import { toMe } from '@/data/mappers/me';
import type { Me } from '@/domain/models/me';

export interface SessionRepository {
  startSession(): Promise<Me>;
  getMe(): Promise<Me>;
  acceptTerms(version: string): Promise<Me>;
}

export function createSessionRepository(client: ApiClient): SessionRepository {
  return {
    async startSession() {
      return toMe(await call((signal) => client.POST('/v1/session', { signal })));
    },
    async getMe() {
      return toMe(await call((signal) => client.GET('/v1/me', { signal })));
    },
    async acceptTerms(version) {
      return toMe(
        await call((signal) =>
          client.POST('/v1/me/terms-acceptance', { body: { version }, signal }),
        ),
      );
    },
  };
}
