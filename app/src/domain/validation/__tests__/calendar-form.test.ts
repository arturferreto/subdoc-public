import {
  isSaturday,
  parseTime,
  validateEventDates,
  validateOrder,
  validateTermDates,
  validateTermsOrder,
  validateTimeRange,
} from '../calendar-form';

describe('parseTime (time slots, HH:mm)', () => {
  it('accepts HH:mm, H:mm and four digits, normalized', () => {
    expect(parseTime('07:30')).toBe('07:30');
    expect(parseTime(' 7:30 ')).toBe('07:30');
    expect(parseTime('0730')).toBe('07:30');
    expect(parseTime('23:59')).toBe('23:59');
    expect(parseTime('00:00')).toBe('00:00');
  });

  it('refuses impossible or malformed times', () => {
    expect(parseTime('24:00')).toBeNull();
    expect(parseTime('12:60')).toBeNull();
    expect(parseTime('7h30')).toBeNull();
    expect(parseTime('')).toBeNull();
  });
});

describe('validateTimeRange (ADM-08)', () => {
  it('requires both times in a valid shape', () => {
    expect(validateTimeRange('', '08:20')).toEqual({ start: 'required' });
    expect(validateTimeRange('07:30', '8h')).toEqual({ end: 'invalid' });
  });

  it('puts "início antes do fim" on the start field', () => {
    expect(validateTimeRange('11:10', '10:20')).toEqual({ start: 'not-before-end' });
    expect(validateTimeRange('10:20', '10:20')).toEqual({ start: 'not-before-end' });
    expect(validateTimeRange('07:30', '08:20')).toEqual({});
  });
});

describe('validateOrder', () => {
  it('requires a whole number from 1', () => {
    expect(validateOrder('')).toBe('required');
    expect(validateOrder('0')).toBe('invalid');
    expect(validateOrder('2.5')).toBe('invalid');
    expect(validateOrder(' 4 ')).toBeNull();
  });
});

describe('isSaturday', () => {
  it('knows Saturdays without time zones', () => {
    expect(isSaturday('2026-10-17')).toBe(true);
    expect(isSaturday('2026-10-16')).toBe(false);
  });
});

describe('validateTermDates (ADM-12, B3)', () => {
  it('requires both dates', () => {
    expect(validateTermDates(null, '2026-12-18', 2026)).toEqual({ start: 'required' });
    expect(validateTermDates('2026-08-03', null, 2026)).toEqual({ end: 'required' });
  });

  it('puts an inverted range on the end field and accepts one single day', () => {
    expect(validateTermDates('2026-08-03', '2026-08-01', 2026)).toEqual({
      end: 'end-before-start',
    });
    expect(validateTermDates('2026-08-03', '2026-08-03', 2026)).toEqual({});
  });

  it('starts in its year and ends at most in the next one', () => {
    expect(validateTermDates('2025-08-03', '2026-12-18', 2026)).toEqual({ start: 'out-of-year' });
    expect(validateTermDates('2026-08-03', '2027-02-10', 2026)).toEqual({});
    expect(validateTermDates('2026-08-03', '2028-01-10', 2026)).toEqual({ end: 'out-of-year' });
  });
});

describe('validateTermsOrder', () => {
  it('requires the 1st to end before the 2nd starts', () => {
    expect(validateTermsOrder('2026-07-10', '2026-07-20')).toBe(true);
    expect(validateTermsOrder('2026-07-20', '2026-07-20')).toBe(false);
    expect(validateTermsOrder('2026-07-25', '2026-07-20')).toBe(false);
  });
});

describe('validateEventDates (ADM-13)', () => {
  it('a holiday is one date inside the year', () => {
    expect(validateEventDates('HOLIDAY', '2026-10-12', null, 2026)).toEqual({});
    expect(validateEventDates('HOLIDAY', '2027-10-12', null, 2026)).toEqual({
      start: 'out-of-year',
    });
    expect(validateEventDates('HOLIDAY', null, null, 2026)).toEqual({ start: 'required' });
  });

  it('a recess is a range that does not end before it starts', () => {
    expect(validateEventDates('RECESS', '2026-10-13', '2026-10-15', 2026)).toEqual({});
    expect(validateEventDates('RECESS', '2026-10-15', '2026-10-15', 2026)).toEqual({});
    expect(validateEventDates('RECESS', '2026-10-15', '2026-10-13', 2026)).toEqual({
      end: 'end-before-start',
    });
    expect(validateEventDates('RECESS', '2026-10-15', null, 2026)).toEqual({ end: 'required' });
    expect(validateEventDates('RECESS', '2026-12-21', '2027-02-05', 2026)).toEqual({});
    expect(validateEventDates('RECESS', '2026-12-21', '2028-01-05', 2026)).toEqual({
      end: 'end-out-of-range',
    });
  });

  it('a school Saturday is a Saturday', () => {
    expect(validateEventDates('SCHOOL_SATURDAY', '2026-10-17', null, 2026)).toEqual({});
    expect(validateEventDates('SCHOOL_SATURDAY', '2026-10-16', null, 2026)).toEqual({
      start: 'not-saturday',
    });
  });
});
