import { call, callWithoutBody } from '@/data/api/call';
import type { ApiClient } from '@/data/api/client';
import { ifMatch } from '@/data/api/concurrency';
import { toManagedUser } from '@/data/firestore/user-doc';
import type { Role } from '@/domain/enums';
import type { DeactivationImpact, ManagedUser } from '@/domain/models/user';
import { subscribeToCollection } from '@/firebase';

export interface NewUser {
  name: string;
  email: string;
  role: Role;
  isActive: boolean;
}

export interface UserChanges {
  name?: string;
  role?: Role;
  isActive?: boolean;
}

export interface UsersListener {
  onData: (users: ManagedUser[], fromCache: boolean) => void;
  onError: (code: string) => void;
}

export interface UserRepository {
  watchAll(listener: UsersListener): () => void;
  create(user: NewUser): Promise<void>;
  update(id: string, version: number, changes: UserChanges): Promise<void>;
  deactivationImpact(id: string): Promise<DeactivationImpact>;
  resetAccess(id: string, version: number): Promise<void>;
}

export function createUserRepository(client: ApiClient): UserRepository {
  return {
    watchAll(listener) {
      return subscribeToCollection('users', {
        onData(documents, fromCache) {
          const users = documents
            .map((document) => toManagedUser(document.id, document.fields))
            .filter((user): user is ManagedUser => user !== null);
          listener.onData(users, fromCache);
        },
        onError: listener.onError,
      });
    },

    async create(user) {
      await call((signal) =>
        client.POST('/v1/users', {
          body: {
            name: user.name.trim(),
            email: user.email.trim().toLowerCase(),
            role: user.role,
            is_active: user.isActive,
          },
          signal,
        }),
      );
    },

    async update(id, version, changes) {
      await call((signal) =>
        client.PATCH('/v1/users/{user_id}', {
          params: { path: { user_id: id }, header: { 'If-Match': ifMatch(version) } },
          headers: { 'Content-Type': 'application/merge-patch+json' },
          body: {
            ...(changes.name !== undefined ? { name: changes.name.trim() } : {}),
            ...(changes.role !== undefined ? { role: changes.role } : {}),
            ...(changes.isActive !== undefined ? { is_active: changes.isActive } : {}),
          },
          signal,
        }),
      );
    },

    async deactivationImpact(id) {
      const impact = await call((signal) =>
        client.GET('/v1/users/{user_id}/deactivation-impact', {
          params: { path: { user_id: id } },
          signal,
        }),
      );
      return {
        requesterOpenCount: impact.requester_open_count,
        requesterPastKeptCount: impact.requester_past_kept_count,
        substituteOpenCount: impact.substitute_open_count,
        substitutePastKeptCount: impact.substitute_past_kept_count,
        dependentsFlaggedCount: impact.dependents_flagged_count,
      };
    },

    async resetAccess(id, version) {
      await callWithoutBody((signal) =>
        client.POST('/v1/users/{user_id}/reset-access', {
          params: { path: { user_id: id }, header: { 'If-Match': ifMatch(version) } },
          signal,
        }),
      );
    },
  };
}
