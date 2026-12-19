import type { AcademicTerm } from '@/domain/models/academic';

import { last30Days, shortcutRange } from '../history-range';

const today = '2026-10-13';
const term = (overrides: Partial<AcademicTerm> = {}): AcademicTerm => ({
  id: '2026-2',
  isActive: true,
  version: 1,
  year: 2026,
  semester: 2,
  startDate: '2026-07-27',
  endDate: '2026-12-18',
  ...overrides,
});

describe('history ranges (HIS-01 and HIS-02)', () => {
  it('opens on the last 30 days up to today (M6-4)', () => {
    expect(last30Days(today)).toEqual({ dateFrom: '2026-09-13', dateTo: '2026-10-13' });
    expect(shortcutRange('last30', today, [])).toEqual(last30Days(today));
  });

  it('takes the week from Monday to Sunday and the whole month', () => {
    expect(shortcutRange('week', today, [])).toEqual({
      dateFrom: '2026-10-12',
      dateTo: '2026-10-18',
    });
    expect(shortcutRange('month', today, [])).toEqual({
      dateFrom: '2026-10-01',
      dateTo: '2026-10-31',
    });
    expect(shortcutRange('month', '2028-02-10', [])).toEqual({
      dateFrom: '2028-02-01',
      dateTo: '2028-02-29',
    });
  });

  it('takes the active semester around today, if there is one (M-09)', () => {
    expect(shortcutRange('semester', today, [term()])).toEqual({
      dateFrom: '2026-07-27',
      dateTo: '2026-12-18',
    });
    expect(shortcutRange('semester', today, [term({ isActive: false })])).toBeNull();
    expect(shortcutRange('semester', today, [term({ endDate: '2026-10-01' })])).toBeNull();
  });
});
