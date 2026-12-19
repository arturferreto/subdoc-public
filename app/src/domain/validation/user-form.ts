import type { ManagedUser } from '@/domain/models/user';

import { isAllowedEmailDomain, isSubdomainEmail } from './email-domain';

export type UserEmailError = 'required' | 'invalid' | 'too-long' | 'student' | 'other-domain';
export type UserNameError = 'required' | 'too-long';

const MAX_EMAIL_LENGTH = 254;
const MAX_NAME_LENGTH = 120;

const EMAIL_SHAPE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function validateUserEmail(
  email: string,
  allowedDomain: string | null,
): UserEmailError | null {
  const value = email.trim();
  if (!value) {
    return 'required';
  }
  if (value.length > MAX_EMAIL_LENGTH) {
    return 'too-long';
  }
  if (!EMAIL_SHAPE.test(value)) {
    return 'invalid';
  }
  if (!allowedDomain || isAllowedEmailDomain(value, allowedDomain)) {
    return null;
  }
  return isSubdomainEmail(value, allowedDomain) ? 'student' : 'other-domain';
}

export function validateUserName(name: string): UserNameError | null {
  const value = name.trim();
  if (!value) {
    return 'required';
  }
  return [...value].length > MAX_NAME_LENGTH ? 'too-long' : null;
}

export function isLastActiveAdmin(user: ManagedUser, users: readonly ManagedUser[]): boolean {
  if (user.role !== 'ADMIN' || !user.isActive) {
    return false;
  }
  return !users.some((other) => other.id !== user.id && other.role === 'ADMIN' && other.isActive);
}
