import type { AcademicTerm } from '@/domain/models/academic';

import { daysIn, defaultPeriod, neighborPeriod } from '../dashboard-period';

const term = (id: string, startDate: string, endDate: string, isActive = true): AcademicTerm => ({
  id,
  version: 1,
  isActive,
  year: Number(startDate.slice(0, 4)),
  semester: startDate.slice(5, 7) < '07' ? 1 : 2,
  startDate,
  endDate,
});

const terms = [
  term('2026-2', '2026-08-03', '2026-12-18'),
  term('2026-1', '2026-02-23', '2026-07-10'),
  term('2025-2', '2025-08-04', '2025-12-19', false),
];

describe('dashboard periods (ADM-01, M-09, DB-01)', () => {
  it('opens on the semester when there are terms, else on the month', () => {
    expect(defaultPeriod(terms)).toBe('SEMESTER');
    expect(defaultPeriod([])).toBe('MONTH');
    expect(defaultPeriod([term('old', '2025-08-04', '2025-12-19', false)])).toBe('MONTH');
  });

  it('counts both ends of a range', () => {
    expect(daysIn('2026-09-01', '2026-10-13')).toBe(43);
    expect(daysIn('2026-10-13', '2026-10-13')).toBe(1);
  });

  const second = {
    periodStart: '2026-08-03',
    periodEnd: '2026-12-18',
    previousStart: '2026-02-23',
    previousEnd: '2026-07-10',
  };

  it('moves a semester term by term, and stops at the registered ones', () => {
    expect(neighborPeriod('SEMESTER', second, -1, terms)).toEqual({
      dateFrom: '2026-02-23',
      dateTo: null,
    });
    expect(neighborPeriod('SEMESTER', second, 1, terms)).toBeNull();
    const first = { ...second, periodStart: '2026-02-23', periodEnd: '2026-07-10' };
    expect(neighborPeriod('SEMESTER', first, -1, terms)).toBeNull();
    expect(neighborPeriod('SEMESTER', first, 1, terms)).toEqual({
      dateFrom: '2026-08-03',
      dateTo: null,
    });
  });

  it('moves a calendar period to the one before or right after', () => {
    const september = {
      periodStart: '2026-09-01',
      periodEnd: '2026-09-30',
      previousStart: '2026-08-01',
      previousEnd: '2026-08-31',
    };
    expect(neighborPeriod('MONTH', september, -1, terms)).toEqual({
      dateFrom: '2026-08-01',
      dateTo: null,
    });
    expect(neighborPeriod('MONTH', september, 1, terms)).toEqual({
      dateFrom: '2026-10-01',
      dateTo: null,
    });
  });

  it('moves a custom range by its own length', () => {
    const custom = {
      periodStart: '2026-09-01',
      periodEnd: '2026-10-13',
      previousStart: '2026-07-20',
      previousEnd: '2026-08-31',
    };
    expect(neighborPeriod('CUSTOM', custom, -1, terms)).toEqual({
      dateFrom: '2026-07-20',
      dateTo: '2026-08-31',
    });
    expect(neighborPeriod('CUSTOM', custom, 1, terms)).toEqual({
      dateFrom: '2026-10-14',
      dateTo: '2026-11-25',
    });
  });
});
