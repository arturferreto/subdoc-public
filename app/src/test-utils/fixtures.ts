import type { Me } from '@/domain/models/me';
import { TERMS_VERSION } from '@/domain/models/terms';

export function makeMe(overrides: Partial<Me> = {}): Me {
  return {
    id: 'user-1',
    name: 'Ana Teste',
    email: 'ana@school.example',
    role: 'TEACHER',
    isActive: true,
    photoUrl: null,
    canSubstitute: true,
    hasSchedule: true,
    termsAcceptance: { version: TERMS_VERSION, acceptedAt: '2026-11-06T17:32:00Z' },
    ...overrides,
  };
}
