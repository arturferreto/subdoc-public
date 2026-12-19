import type { components } from '@/data/api/schema.gen';
import type { Me } from '@/domain/models/me';

export type MeDto = components['schemas']['Me'];

export function toMe(dto: MeDto): Me {
  return {
    id: dto.id,
    name: dto.name,
    email: dto.email,
    role: dto.role,
    isActive: dto.is_active,
    photoUrl: dto.photo_url ?? null,
    canSubstitute: dto.can_substitute ?? false,
    hasSchedule: dto.has_schedule ?? false,
    termsAcceptance: dto.terms_acceptance
      ? { version: dto.terms_acceptance.version, acceptedAt: dto.terms_acceptance.accepted_at }
      : null,
  };
}
