import type { ManagedUser } from '@/domain/models/user';
import { byText, matchesQuery } from '@/presentation/format/text-search';

export function filterUsers(
  users: readonly ManagedUser[],
  query: string,
  showInactive: boolean,
): ManagedUser[] {
  return users
    .filter((user) => showInactive || user.isActive)
    .filter((user) => matchesQuery(query, user.name, user.email))
    .sort(byText((user) => user.name));
}
