import type { AcademicTerm, CalendarEvent } from '@/domain/models/academic';
import { t } from '@/presentation/i18n';

import {
  eventDayState,
  eventLegend,
  eventSpec,
  eventSubtitle,
  eventTitle,
  isRanged,
  yearEvents,
} from '../calendar';
import { activeTerm, parseTermId, termRange, termSpec } from '../terms';
import { nextNewYear, yearParam } from '../years';

function event(overrides: Partial<CalendarEvent>): CalendarEvent {
  return {
    id: 'ev',
    type: 'HOLIDAY',
    startDate: '2026-10-12',
    endDate: '2026-10-12',
    description: 'Feriado fictício',
    followsWeekday: null,
    isActive: true,
    version: 1,
    ...overrides,
  };
}

function term(overrides: Partial<AcademicTerm>): AcademicTerm {
  return {
    id: '2026_1',
    year: 2026,
    semester: 1,
    startDate: '2026-02-23',
    endDate: '2026-07-10',
    isActive: true,
    version: 1,
    ...overrides,
  };
}

describe('calendar list (ADM-13)', () => {
  const events = [
    event({ id: 'b', startDate: '2026-11-20', endDate: '2026-11-20' }),
    event({ id: 'a', type: 'RECESS', startDate: '2026-12-21', endDate: '2027-01-05' }),
    event({
      id: 'c',
      type: 'SCHOOL_SATURDAY',
      startDate: '2026-10-24',
      endDate: '2026-10-24',
      followsWeekday: 'MONDAY',
      description: 'Reposição',
    }),
    event({ id: 'old', isActive: false }),
  ];

  it('titles a day, a range and the Saturday timetable', () => {
    expect(eventTitle(events[0]!)).toBe('20/11 · Feriado');
    expect(eventTitle(events[1]!)).toBe('21/12 – 05/01 · Recesso');
    expect(eventSubtitle(events[2]!)).toBe('Reposição · Segue a grade de segunda');
  });

  it('keeps the events that touch the year, by date, with the type filter', () => {
    expect(yearEvents(events, 2026, 'ALL', false).map((e) => e.id)).toEqual(['c', 'b', 'a']);
    expect(yearEvents(events, 2027, 'ALL', false).map((e) => e.id)).toEqual(['a']);
    expect(yearEvents(events, 2026, 'RECESS', false).map((e) => e.id)).toEqual(['a']);
    expect(yearEvents(events, 2026, 'ALL', true)).toHaveLength(4);
  });

  it('offers only Saturdays that are not a holiday or recess to a school Saturday', () => {
    const recess = event({
      id: 'r',
      type: 'RECESS',
      startDate: '2026-10-15',
      endDate: '2026-10-17',
      description: 'Dia do Professor',
    });
    const state = eventDayState('SCHOOL_SATURDAY', [recess], null);

    expect(state('2026-10-16')).toEqual({ kind: 'unavailable', reason: 'só sábados' });
    expect(state('2026-10-17')).toEqual({ kind: 'holiday', reason: 'Recesso: Dia do Professor' });
    expect(state('2026-10-24')).toEqual({ kind: 'available' });
    expect(eventDayState('HOLIDAY', [recess], null)('2026-10-16')).toEqual({ kind: 'available' });
  });
});

describe('eventSpec', () => {
  const spec = eventSpec(2026);
  const values = {
    type: 'SCHOOL_SATURDAY' as const,
    start: '2026-10-24',
    end: '2026-10-24',
    description: 'Reposição',
    follows: null,
  };

  it('requires the timetable of a school Saturday and a description up to 120', () => {
    expect(spec.validate(values, 'create')).toEqual({ follows: t.catalog.errors.required });
    expect(
      spec.validate({ ...values, follows: 'MONDAY', description: 'a'.repeat(121) }, 'create'),
    ).toEqual({
      description: t.catalog.errors.tooLong(120),
    });
  });

  it('sends one day for a holiday and a timetable only for a Saturday', () => {
    expect(spec.toInput({ ...values, type: 'HOLIDAY', end: null, follows: 'MONDAY' })).toEqual({
      type: 'HOLIDAY',
      startDate: '2026-10-24',
      endDate: '2026-10-24',
      description: 'Reposição',
      followsWeekday: null,
    });
  });

  it('maps the B3 codes to the fields', () => {
    expect(spec.fieldError('start_date', 'SCHOOL_SATURDAY_NOT_SATURDAY')?.message).toBe(
      t.calendar.errors.notSaturday,
    );
    expect(spec.fieldError('end_date', 'INVALID_VALUE')?.message).toBe(t.calendar.errors.endTooFar);
    expect(spec.problemField?.('ACADEMIC_TERM_CONFLICT', 'create')).toEqual({
      field: 'start',
      message: t.calendar.conflict,
    });
  });
});

describe('semesters (ADM-12)', () => {
  const second = term({
    id: '2026_2',
    semester: 2,
    startDate: '2026-07-27',
    endDate: '2026-12-18',
  });

  it('reads and finds the active semester of a year', () => {
    expect(parseTermId('2026_2')).toEqual({ year: 2026, semester: 2 });
    expect(parseTermId('2026_3')).toBeNull();
    const terms = [term({}), term({ id: '2026_2', semester: 2, isActive: false })];
    expect(activeTerm(terms, 2026, 1)?.id).toBe('2026_1');
    expect(activeTerm(terms, 2026, 2)).toBeNull();
    expect(termRange(terms[0]!)).toBe('23/02/2026 – 10/07/2026');
  });

  it('puts the overlap on Início for the 2nd semester, with the date', () => {
    const spec = termSpec(2026, 2, [term({})]);
    expect(spec.validate({ start: '2026-07-10', end: '2026-12-18' }, 'create')).toEqual({
      start: 'O 1º semestre precisa terminar antes de o 2º começar (o 1º termina em 10/07).',
    });
    expect(spec.validate({ start: '2026-07-27', end: '2026-12-18' }, 'create')).toEqual({});
  });

  it('puts the overlap on Fim for the 1st semester', () => {
    const spec = termSpec(2026, 1, [second]);
    expect(spec.validate({ start: '2026-02-23', end: '2026-07-27' }, 'edit')).toEqual({
      end: 'O 1º semestre precisa terminar antes de o 2º começar (o 2º começa em 27/07).',
    });
  });

  it('checks the semesters of the neighbour years (S-3)', () => {
    const lastYear = term({
      id: '2025_2',
      year: 2025,
      semester: 2,
      startDate: '2025-07-28',
      endDate: '2026-02-20',
    });
    const nextYear = term({
      id: '2027_1',
      year: 2027,
      semester: 1,
      startDate: '2027-02-01',
      endDate: '2027-07-09',
    });

    expect(
      termSpec(2026, 1, [lastYear]).validate({ start: '2026-02-10', end: '2026-07-10' }, 'create'),
    ).toEqual({
      start: t.terms.afterPrevious(2, 2025, '20/02'),
    });
    expect(
      termSpec(2026, 2, [nextYear]).validate({ start: '2026-07-27', end: '2027-02-05' }, 'create'),
    ).toEqual({
      end: t.terms.beforeNext(1, 2027, '01/02/2027'),
    });
  });

  it('maps the B3 date codes by code (S-4) and the 409 to the order field', () => {
    const spec = termSpec(2026, 1, []);
    expect(spec.fieldError('end_date', 'TERM_DATES_INVALID')?.message).toBe(
      t.terms.errors.endInvalid(2026),
    );
    expect(spec.fieldError('end_date', 'REQUIRED')?.message).toBe(t.catalog.errors.required);
    expect(spec.fieldError('start_date', 'INVALID_FORMAT')?.message).toBe(t.catalog.errors.invalid);
    expect(spec.problemField?.('ACADEMIC_TERM_CONFLICT', 'edit')).toEqual({
      field: 'end',
      message: t.terms.conflict,
    });
  });
});

describe('calendar days and legend (S-1, S-2)', () => {
  const saturday = event({
    id: 'sat',
    type: 'SCHOOL_SATURDAY',
    startDate: '2026-10-24',
    endDate: '2026-10-24',
    description: 'Reposição',
    followsWeekday: 'MONDAY',
  });

  it('keeps holidays and recesses off an active school Saturday', () => {
    expect(eventDayState('HOLIDAY', [saturday], null)('2026-10-24')).toEqual({
      kind: 'unavailable',
      reason: 'já é sábado letivo: Reposição',
    });
    expect(eventDayState('SCHOOL_SATURDAY', [saturday], null)('2026-10-24')).toEqual({
      kind: 'unavailable',
      reason: 'já é sábado letivo: Reposição',
    });
    expect(eventDayState('SCHOOL_SATURDAY', [saturday], 'sat')('2026-10-24')).toEqual({
      kind: 'available',
    });
  });

  it('keeps an imported holiday range as a range', () => {
    expect(isRanged({ type: 'HOLIDAY', start: '2026-12-24', end: '2026-12-26' })).toBe(true);
    expect(isRanged({ type: 'HOLIDAY', start: '2026-12-25', end: '2026-12-25' })).toBe(false);
    expect(
      eventSpec(2026).toInput({
        type: 'HOLIDAY',
        start: '2026-12-24',
        end: '2026-12-26',
        description: 'Natal',
        follows: null,
      }).endDate,
    ).toBe('2026-12-26');
  });

  it('lists the dates of the month on screen in the legend', () => {
    const legend = eventLegend('SCHOOL_SATURDAY', [saturday, event({})], null);
    expect(legend({ year: 2026, month: 10 })).toEqual([
      t.calendar.legendStruck,
      '12/10 feriado: Feriado fictício',
      '24/10 sábado letivo: Reposição',
    ]);
    expect(eventLegend('HOLIDAY', [saturday], null)({ year: 2026, month: 11 })).toEqual([]);
  });
});

describe('years (S-5)', () => {
  it('keeps the year param and "Novo ano" inside 2000..2100', () => {
    expect(yearParam('2150')).toBe(2100);
    expect(yearParam('1990')).toBe(2000);
    expect(yearParam('2027')).toBe(2027);
    expect(nextNewYear([2100])).toBe(2100);
  });
});
