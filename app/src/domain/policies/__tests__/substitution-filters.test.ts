import { makeSubstitution } from '@/test-utils/catalog';

import { isOverdue, matchesFilters, NO_FILTERS, presetFilters } from '../substitution-filters';

const today = '2026-10-13';
const confirmed = makeSubstitution({
  id: 'confirmed',
  status: 'CONFIRMED',
  date: '2026-10-14',
  courseId: 'c-alfa',
  classId: 'k-2a',
  subjectId: 's-mat',
  participantIds: ['u-ana', 'u-bia'],
});

describe('matchesFilters (HIS-02 on the week, §49 and §50)', () => {
  it('lets everything through without filters', () => {
    expect(matchesFilters(confirmed, NO_FILTERS, today)).toBe(true);
  });

  it('matches the teacher among the current participants (§49, M6-3)', () => {
    expect(matchesFilters(confirmed, { ...NO_FILTERS, teacherId: 'u-bia' }, today)).toBe(true);
    expect(matchesFilters(confirmed, { ...NO_FILTERS, teacherId: 'u-cris' }, today)).toBe(false);
  });

  it('combines course, class, subject, status, modality and review (§50)', () => {
    const all = {
      ...NO_FILTERS,
      courseId: 'c-alfa',
      classId: 'k-2a',
      subjectId: 's-mat',
      statuses: ['CONFIRMED', 'COMPLETED'] as const,
      type: 'ACTIVITY_APPLICATION' as const,
    };
    expect(matchesFilters(confirmed, all, today)).toBe(true);
    expect(matchesFilters(confirmed, { ...all, subjectId: 's-fis' }, today)).toBe(false);
    expect(matchesFilters(confirmed, { ...all, statuses: ['WAITING_CONFIRMATION'] }, today)).toBe(
      false,
    );
    expect(matchesFilters(confirmed, { ...all, type: 'CLASS_SWAP' }, today)).toBe(false);
    expect(matchesFilters(confirmed, { ...all, reviewOnly: true }, today)).toBe(false);
    expect(
      matchesFilters({ ...confirmed, reviewRequired: true }, { ...all, reviewOnly: true }, today),
    ).toBe(true);
  });

  it('keeps only the open ones dated before today for "Pendentes com data passada" (R-05)', () => {
    const overdue = { ...NO_FILTERS, overdueOnly: true };
    const waitingLastWeek = { ...confirmed, status: 'WAITING_CONFIRMATION', date: '2026-10-07' };
    expect(matchesFilters(waitingLastWeek as typeof confirmed, overdue, today)).toBe(true);
    expect(matchesFilters({ ...confirmed, date: '2026-10-07' }, overdue, today)).toBe(false);
    expect(matchesFilters({ ...confirmed, status: 'PENDING_SUBSTITUTE' }, overdue, today)).toBe(
      false,
    );
  });
});

describe('matchesFilters on the day of the swap lesson', () => {
  it('looks at the swap subject, the one that card shows', () => {
    const swap = makeSubstitution({
      type: 'CLASS_SWAP',
      subjectId: 's-mat',
      classSwap: {
        offeringId: 'k-2a__s-fis',
        subjectId: 's-fis',
        subjectName: 'Física I',
        date: '2026-10-16',
        timeSlots: [],
      },
    });
    const physics = { ...NO_FILTERS, subjectId: 's-fis' };
    expect(matchesFilters(swap, physics, today)).toBe(false);
    expect(matchesFilters(swap, physics, today, true)).toBe(true);
  });
});

describe('isOverdue (R-05)', () => {
  it('is an open substitution dated before today', () => {
    expect(isOverdue({ status: 'PENDING_SUBSTITUTE', date: '2026-10-12' }, today)).toBe(true);
    expect(isOverdue({ status: 'WAITING_CONFIRMATION', date: '2026-10-12' }, today)).toBe(true);
    expect(isOverdue({ status: 'PENDING_SUBSTITUTE', date: today }, today)).toBe(false);
    expect(isOverdue({ status: 'CONFIRMED', date: '2026-10-12' }, today)).toBe(false);
    expect(isOverdue({ status: 'CANCELLED', date: '2026-10-12' }, today)).toBe(false);
  });
});

describe('presetFilters (C-22, M-12)', () => {
  it('opens each hub line on the same rule as its count', () => {
    expect(presetFilters('pending', '2026-10-13')).toMatchObject({
      statuses: ['PENDING_SUBSTITUTE'],
      dateFrom: '2026-10-13',
      dateTo: null,
    });
    expect(presetFilters('overdue', '2026-10-13')).toMatchObject({
      overdueOnly: true,
      dateFrom: null,
      dateTo: null,
    });
    expect(presetFilters('review', '2026-10-13')).toMatchObject({
      reviewOnly: true,
      dateFrom: '2026-10-13',
    });
  });
});
