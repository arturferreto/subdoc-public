import type { ManagedUser } from '@/domain/models/user';

import { filterUsers } from '../filter-users';

function user(name: string, isActive = true): ManagedUser {
  const local = name.toLowerCase().replace(/\s+/g, '.');
  return {
    id: local,
    name,
    email: `${local}@school.example`,
    role: 'TEACHER',
    isActive,
    photoUrl: null,
    lastLoginAt: null,
    linked: false,
    version: 1,
  };
}

describe('filterUsers', () => {
  const users = [user('Érica Souza'), user('bruno lima'), user('Ana Teste', false)];

  it('hides inactive users unless asked and sorts by name', () => {
    expect(filterUsers(users, '', false).map((u) => u.name)).toEqual(['bruno lima', 'Érica Souza']);
    expect(filterUsers(users, '', true).map((u) => u.name)).toEqual([
      'Ana Teste',
      'bruno lima',
      'Érica Souza',
    ]);
  });

  it('searches name and e-mail ignoring case and accents', () => {
    expect(filterUsers(users, 'erica', false).map((u) => u.name)).toEqual(['Érica Souza']);
    expect(filterUsers(users, 'BRUNO.LIMA@', false).map((u) => u.name)).toEqual(['bruno lima']);
    expect(filterUsers(users, 'nobody', true)).toEqual([]);
  });
});
