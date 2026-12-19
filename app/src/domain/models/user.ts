import type { Role } from '@/domain/enums';

export interface ManagedUser {
  id: string;
  name: string;
  email: string;
  role: Role;
  isActive: boolean;
  photoUrl: string | null;
  lastLoginAt: Date | null;
  linked: boolean;
  version: number;
}

export interface DeactivationImpact {
  requesterOpenCount: number;
  requesterPastKeptCount: number;
  substituteOpenCount: number;
  substitutePastKeptCount: number;
  dependentsFlaggedCount: number;
}
