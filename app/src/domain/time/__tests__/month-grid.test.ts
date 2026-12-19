import { addMonths, monthGrid, monthOf, todayIn } from '../month-grid';

describe('monthGrid (calendar sheet)', () => {
  it('builds Monday-first weeks that cover the whole month', () => {
    const weeks = monthGrid({ year: 2026, month: 10 });

    expect(weeks).toHaveLength(5);
    expect(weeks[0]?.map((day) => day.date)).toEqual([
      '2026-09-28',
      '2026-09-29',
      '2026-09-30',
      '2026-10-01',
      '2026-10-02',
      '2026-10-03',
      '2026-10-04',
    ]);
    expect(weeks[0]?.[0]?.inMonth).toBe(false);
    expect(weeks[0]?.[3]?.inMonth).toBe(true);
    expect(weeks.at(-1)?.at(-1)).toEqual({ date: '2026-11-01', inMonth: false });
  });

  it('handles a month that starts on Monday and February of a leap year', () => {
    expect(monthGrid({ year: 2027, month: 2 })[0]?.[0]?.date).toBe('2027-02-01');
    const leap = monthGrid({ year: 2028, month: 2 }).flat();
    expect(leap.filter((day) => day.inMonth)).toHaveLength(29);
  });
});

describe('month navigation', () => {
  it('moves across years', () => {
    expect(addMonths({ year: 2026, month: 12 }, 1)).toEqual({ year: 2027, month: 1 });
    expect(addMonths({ year: 2026, month: 1 }, -1)).toEqual({ year: 2025, month: 12 });
  });

  it('reads the month of a date', () => {
    expect(monthOf('2026-10-17')).toEqual({ year: 2026, month: 10 });
  });

  it('knows today in the campus time zone', () => {
    expect(todayIn(new Date('2026-10-15T01:30:00Z'))).toBe('2026-10-14');
  });
});
