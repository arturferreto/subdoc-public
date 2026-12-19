import type { AcademicTerm } from '@/domain/models/academic';
import type { Dashboard } from '@/domain/models/dashboard';

import {
  barLabel,
  footerNote,
  periodSubtitle,
  periodTitle,
  previousLabel,
} from '../dashboard-format';

const term = (id: string, semester: 1 | 2, startDate: string, endDate: string): AcademicTerm => ({
  id,
  version: 1,
  isActive: true,
  year: 2026,
  semester,
  startDate,
  endDate,
});
const terms = [
  term('2026-1', 1, '2026-02-23', '2026-07-10'),
  term('2026-2', 2, '2026-08-03', '2026-12-18'),
];

const semester: Dashboard = {
  periodStart: '2026-08-03',
  periodEnd: '2026-12-18',
  previousStart: '2026-02-23',
  previousEnd: '2026-07-10',
  totalCount: 312,
  currentCount: 48,
  previousCount: 43,
  classSwapCount: 9,
  previousClassSwapCount: 12,
  inProgress: true,
  termId: '2026-2',
  deltaPercent: 11.6,
  requestersCount: 17,
  requesters: [],
  teacher: null,
  bucket: 'MONTH',
  series: [
    { start: '2026-08-03', count: 8 },
    { start: '2026-09-01', count: 14 },
    { start: '2026-10-01', count: 18 },
    { start: '2026-11-01', count: 8 },
    { start: '2026-12-01', count: 0 },
  ],
};
const september: Dashboard = {
  ...semester,
  periodStart: '2026-09-01',
  periodEnd: '2026-09-30',
  previousStart: '2026-08-01',
  previousEnd: '2026-08-31',
  inProgress: false,
  termId: null,
  bucket: 'WEEK',
  series: [
    { start: '2026-09-01', count: 3 },
    { start: '2026-09-07', count: 4 },
  ],
};

describe('dashboard texts (ADM-01)', () => {
  it('names the period and its range, saying when it is still going on', () => {
    expect(periodTitle('SEMESTER', semester, terms)).toBe('2º semestre de 2026');
    expect(periodSubtitle('SEMESTER', semester)).toBe('03/08 – 18/12 · em andamento');
    expect(periodTitle('MONTH', september, terms)).toBe('setembro de 2026');
    expect(periodSubtitle('MONTH', september)).toBe('01/09 – 30/09');
    expect(periodTitle('YEAR', september, terms)).toBe('2026');
    expect(periodTitle('WEEK', { ...september, periodStart: '2026-10-12' }, terms)).toBe(
      'Semana de 12/10',
    );
    const custom = { ...semester, periodStart: '2026-09-01', periodEnd: '2026-10-13' };
    expect(periodTitle('CUSTOM', custom, terms)).toBe('01/09 – 13/10/2026');
    expect(periodSubtitle('CUSTOM', custom)).toBe('43 dias · em andamento');
  });

  it('says what the comparison is against', () => {
    expect(previousLabel('SEMESTER', semester, terms)).toBe('1º semestre');
    expect(previousLabel('SEMESTER', { ...semester, previousStart: '2025-09-17' }, terms)).toBe(
      'semestre anterior',
    );
    expect(previousLabel('MONTH', september, terms)).toBe('agosto');
    expect(previousLabel('YEAR', { ...september, previousStart: '2025-01-01' }, terms)).toBe(
      '2025',
    );
    expect(previousLabel('WEEK', september, terms)).toBe('semana anterior');
    expect(previousLabel('CUSTOM', september, terms)).toBe('período anterior');
  });

  it('labels the bars by month or by their first day', () => {
    expect(barLabel('MONTH', '2026-08-03')).toBe('ago');
    expect(barLabel('WEEK', '2026-08-31')).toBe('31/08');
    expect(barLabel('DAY', '2026-10-13')).toBe('13/10');
  });

  it('notes the cancelled ones, the weeks across the month and what is still to come', () => {
    expect(footerNote('SEMESTER', semester, '2026-10-13')).toBe(
      'Registros cancelados não são contabilizados. Novembro e dezembro ainda estão por vir.',
    );
    expect(footerNote('MONTH', september, '2026-10-13')).toBe(
      'Registros cancelados não são contabilizados. Semanas que cruzam o mês contam só os dias de setembro.',
    );
    expect(
      footerNote('WEEK', { ...september, inProgress: true, bucket: 'DAY' }, '2026-09-05'),
    ).toBe('Registros cancelados não são contabilizados. O último dia ainda está por vir.');
  });
});
