import {
  formatCardDay,
  formatDateField,
  formatDayMonth,
  formatDaySpoken,
  formatLastAccess,
  formatMonthTitle,
  formatSpanSpoken,
  formatWeekRange,
} from '../date-time';

describe('formatLastAccess', () => {
  const now = new Date('2026-10-13T15:00:00Z');

  it('says "hoje" for the same day in Sao Paulo', () => {
    expect(formatLastAccess(new Date('2026-10-13T10:42:00Z'), now)).toBe('hoje, 13/10, às 07:42');
  });

  it('shows the full date for other days, using the campus time zone', () => {
    expect(formatLastAccess(new Date('2026-10-13T01:30:00Z'), now)).toBe('12/10/2026, às 22:30');
  });
});

describe('calendar labels', () => {
  it('formats the value of a date field', () => {
    expect(formatDateField('2026-10-17')).toBe('Sáb, 17/10/2026');
    expect(formatDateField('2026-08-03')).toBe('Seg, 03/08/2026');
  });

  it('formats the month header, the list day and the spoken day', () => {
    expect(formatMonthTitle(2026, 10)).toBe('outubro de 2026');
    expect(formatDayMonth('2026-10-12')).toBe('12/10');
    expect(formatDaySpoken('2026-10-17')).toBe('sábado, 17 de outubro de 2026');
  });
});

describe('week formats', () => {
  it('writes the card day', () => {
    expect(formatCardDay('2026-10-13')).toBe('Ter, 13/10');
  });

  it('writes the week range, with both months when it crosses one', () => {
    expect(formatWeekRange('2026-10-12', '2026-10-18')).toBe('12 – 18 out. 2026');
    expect(formatWeekRange('2026-09-28', '2026-10-04')).toBe('28 set. – 4 out. 2026');
  });

  it('speaks a span of days: one month, two months or one day', () => {
    expect(formatSpanSpoken('2026-11-02', '2026-11-07')).toBe('de 2 a 7 de novembro');
    expect(formatSpanSpoken('2026-10-30', '2026-11-02')).toBe('de 30 de outubro a 2 de novembro');
    expect(formatSpanSpoken('2026-11-02', '2026-11-02')).toBe('2 de novembro');
  });
});
