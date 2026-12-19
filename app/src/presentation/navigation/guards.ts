import type { Me } from '@/domain/models/me';

export function canAccessManagement(me: Me | null): boolean {
  return me?.role === 'ADMIN';
}
