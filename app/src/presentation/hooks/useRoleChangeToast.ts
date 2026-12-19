import { useEffect, useRef } from 'react';

import type { Role } from '@/domain/enums';
import { useToast } from '@/presentation/components';
import { roleLabel, t } from '@/presentation/i18n';

export function useRoleChangeToast(role: Role | null): void {
  const showToast = useToast();
  const previous = useRef<Role | null>(role);

  useEffect(() => {
    if (role && previous.current && role !== previous.current) {
      showToast(t.profile.roleChanged(roleLabel[role]));
    }
    previous.current = role;
  }, [role, showToast]);
}
