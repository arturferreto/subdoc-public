import { makeMe } from '@/test-utils/fixtures';

import { canAccessManagement } from '../guards';

const base = makeMe({ role: 'TEACHER' });

describe('canAccessManagement', () => {
  it('is false while there is no session', () => {
    expect(canAccessManagement(null)).toBe(false);
  });

  it('is false for TEACHER and true for ADMIN', () => {
    expect(canAccessManagement(base)).toBe(false);
    expect(canAccessManagement({ ...base, role: 'ADMIN' })).toBe(true);
  });
});
