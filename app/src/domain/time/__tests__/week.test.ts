import { addWeeks, msUntilNextDay, weekOf } from '../week';

describe('weekOf (Monday to Sunday in America/Sao_Paulo)', () => {
  it('returns the Monday and Sunday around a weekday', () => {
    expect(weekOf(new Date('2026-10-13T13:00:00Z'))).toEqual({
      start: '2026-10-12',
      end: '2026-10-18',
    });
  });

  it('keeps Sunday in the week that started on the previous Monday', () => {
    expect(weekOf(new Date('2026-10-18T15:00:00Z'))).toEqual({
      start: '2026-10-12',
      end: '2026-10-18',
    });
  });

  it('starts a new week on Monday', () => {
    expect(weekOf(new Date('2026-10-19T12:00:00Z'))).toEqual({
      start: '2026-10-19',
      end: '2026-10-25',
    });
  });

  it('uses the Sao Paulo calendar day, not UTC, around midnight', () => {
    expect(weekOf(new Date('2026-10-19T02:30:00Z'))).toEqual({
      start: '2026-10-12',
      end: '2026-10-18',
    });
    expect(weekOf(new Date('2026-10-19T03:01:00Z'))).toEqual({
      start: '2026-10-19',
      end: '2026-10-25',
    });
  });

  it('handles weeks that cross a month and a year boundary', () => {
    expect(weekOf(new Date('2026-12-31T12:00:00Z'))).toEqual({
      start: '2026-12-28',
      end: '2027-01-03',
    });
  });

  it('accepts a time zone for other calendars', () => {
    const instant = new Date('2026-10-19T01:00:00Z');
    expect(weekOf(instant, 'UTC').start).toBe('2026-10-19');
    expect(weekOf(instant).start).toBe('2026-10-12');
  });
});

describe('addWeeks', () => {
  it('moves a week forward and backward', () => {
    const week = { start: '2026-10-12', end: '2026-10-18' } as const;
    expect(addWeeks(week, 1)).toEqual({ start: '2026-10-19', end: '2026-10-25' });
    expect(addWeeks(week, -2)).toEqual({ start: '2026-09-28', end: '2026-10-04' });
  });
});

describe('msUntilNextDay', () => {
  it('counts to the next midnight in Sao Paulo', () => {
    expect(msUntilNextDay(new Date('2026-10-14T00:30:00Z'))).toBe(2.5 * 60 * 60 * 1000);
  });
});
