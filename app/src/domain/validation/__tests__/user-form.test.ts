import type { ManagedUser } from '@/domain/models/user';

import { isLastActiveAdmin, validateUserEmail, validateUserName } from '../user-form';

const DOMAIN = 'school.example';

describe('validateUserEmail', () => {
  it('accepts an institutional e-mail with the exact domain', () => {
    expect(validateUserEmail('maria@school.example', DOMAIN)).toBeNull();
    expect(validateUserEmail('  Maria@SCHOOL.example ', DOMAIN)).toBeNull();
  });

  it('requires a value', () => {
    expect(validateUserEmail('', DOMAIN)).toBe('required');
    expect(validateUserEmail('   ', DOMAIN)).toBe('required');
  });

  it('rejects malformed addresses', () => {
    expect(validateUserEmail('maria', DOMAIN)).toBe('invalid');
    expect(validateUserEmail('maria@', DOMAIN)).toBe('invalid');
    expect(validateUserEmail('@school.example', DOMAIN)).toBe('invalid');
    expect(validateUserEmail('ma ria@school.example', DOMAIN)).toBe('invalid');
  });

  it('rejects student accounts, which live on a subdomain', () => {
    expect(validateUserEmail('aluno@students.school.example', DOMAIN)).toBe('student');
  });

  it('rejects other domains, including look-alikes', () => {
    expect(validateUserEmail('maria@gmail.com', DOMAIN)).toBe('other-domain');
    expect(validateUserEmail('maria@evilschool.example', DOMAIN)).toBe('other-domain');
  });

  it('rejects addresses longer than the contract allows', () => {
    const local = 'a'.repeat(250);
    expect(validateUserEmail(`${local}@school.example`, DOMAIN)).toBe('too-long');
  });

  it('leaves the domain to the API when none is configured', () => {
    expect(validateUserEmail('maria@school.example', null)).toBeNull();
    expect(validateUserEmail('maria', null)).toBe('invalid');
  });
});

describe('validateUserName', () => {
  it('requires a visible name up to 120 characters', () => {
    expect(validateUserName('Maria Souza')).toBeNull();
    expect(validateUserName('   ')).toBe('required');
    expect(validateUserName('a'.repeat(120))).toBeNull();
    expect(validateUserName('a'.repeat(121))).toBe('too-long');
  });
});

describe('isLastActiveAdmin', () => {
  const user = (id: string, role: 'ADMIN' | 'TEACHER', isActive: boolean): ManagedUser => ({
    id,
    name: id,
    email: `${id}@school.example`,
    role,
    isActive,
    photoUrl: null,
    lastLoginAt: null,
    linked: false,
    version: 1,
  });

  it('is true for the only active ADMIN', () => {
    const users = [user('a', 'ADMIN', true), user('b', 'ADMIN', false), user('c', 'TEACHER', true)];
    expect(isLastActiveAdmin(users[0]!, users)).toBe(true);
  });

  it('is false when another ADMIN is active, or for inactive users and teachers', () => {
    const users = [user('a', 'ADMIN', true), user('b', 'ADMIN', true), user('c', 'TEACHER', true)];
    expect(isLastActiveAdmin(users[0]!, users)).toBe(false);
    expect(isLastActiveAdmin(users[2]!, users)).toBe(false);
    expect(isLastActiveAdmin(user('d', 'ADMIN', false), users)).toBe(false);
  });
});
