import type { Role } from '@/domain/enums';

import type { TermsAcceptance } from './terms';

export interface Me {
  id: string;
  name: string;
  email: string;
  role: Role;
  isActive: boolean;
  photoUrl: string | null;
  canSubstitute: boolean;
  hasSchedule: boolean;
  termsAcceptance: TermsAcceptance | null;
}
