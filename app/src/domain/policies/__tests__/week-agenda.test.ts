import type { CalendarEvent } from '@/domain/models/academic';
import type { Substitution, TimeSlotSnapshot } from '@/domain/models/substitution';

import {
  awaitingMyResponse,
  groupByDay,
  mergeSlotRanges,
  needingMyReview,
  weekEvents,
} from '../week-agenda';

const slot = (order: number, startTime: string, endTime: string): TimeSlotSnapshot => ({
  id: `s${order}`,
  name: `${order}º`,
  shift: 'MORNING',
  startTime,
  endTime,
  order,
});

function substitution(overrides: Partial<Substitution> = {}): Substitution {
  return {
    id: 'sub-1',
    version: 1,
    status: 'CONFIRMED',
    type: 'ACTIVITY_APPLICATION',
    requesterId: 'u-ana',
    requesterName: 'Ana Teste',
    substituteId: 'u-bia',
    substituteName: 'Bia Teste',
    createdById: 'u-ana',
    createdByName: 'Ana Teste',
    offeringId: 'o-1',
    courseId: 'c-1',
    courseName: 'Curso',
    classId: 'k-1',
    className: 'Turma',
    subjectId: 's-1',
    subjectName: 'Matéria',
    date: '2026-10-13',
    timeSlots: [slot(1, '07:30', '08:20')],
    classSwap: null,
    dependents: [],
    activityDeclaredById: 'u-ana',
    participantIds: ['u-ana', 'u-bia'],
    createdAt: null,
    updatedAt: null,
    reopenedAt: null,
    reopenedByName: null,
    cancelledAt: null,
    cancelledByName: null,
    cancellationReason: null,
    cancellationReasonCode: null,
    origin: 'APP',
    confirmedById: null,
    confirmedByName: null,
    reviewRequired: false,
    reviewReasonCode: null,
    reviewSide: null,
    leave: null,
    ...overrides,
  };
}

const event = (overrides: Partial<CalendarEvent>): CalendarEvent => ({
  id: 'e-1',
  isActive: true,
  version: 1,
  type: 'HOLIDAY',
  startDate: '2026-10-15',
  endDate: '2026-10-15',
  description: 'Feriado fictício',
  followsWeekday: null,
  ...overrides,
});

describe('mergeSlotRanges', () => {
  it('joins periods that touch in time (§44)', () => {
    expect(mergeSlotRanges([slot(3, '09:10', '10:00'), slot(2, '08:20', '09:10')])).toEqual([
      { start: '08:20', end: '10:00' },
    ]);
  });

  it('keeps periods with a break between them apart', () => {
    expect(mergeSlotRanges([slot(3, '09:10', '10:00'), slot(4, '10:20', '11:10')])).toEqual([
      { start: '09:10', end: '10:00' },
      { start: '10:20', end: '11:10' },
    ]);
  });
});

describe('groupByDay', () => {
  const week = { start: '2026-10-12', end: '2026-10-18' } as const;
  const cards = (groups: ReturnType<typeof groupByDay>) =>
    groups.map((g) => [
      g.date,
      g.items.map((i) => `${i.substitution.id}${i.swapDay ? ':swap' : ''}`),
    ]);
  const swap = (date: string, swapDate: string) =>
    substitution({
      id: 'swap',
      type: 'CLASS_SWAP',
      date,
      classSwap: {
        offeringId: 'k-2a__s-fis',
        subjectId: 's-fis',
        subjectName: 'Física I',
        date: swapDate,
        timeSlots: [slot(4, '10:20', '11:10')],
      },
    });

  it('orders by date, then start time, and marks today (§44, §51)', () => {
    const late = substitution({ id: 'late', timeSlots: [slot(5, '13:30', '14:20')] });
    const early = substitution({ id: 'early' });
    const next = substitution({ id: 'next', date: '2026-10-14' });
    const groups = groupByDay([next, late, early], '2026-10-13', week);
    expect(groups.map((g) => [g.date, g.isToday])).toEqual([
      ['2026-10-13', true],
      ['2026-10-14', false],
    ]);
    expect(cards(groups)).toEqual([
      ['2026-10-13', ['early', 'late']],
      ['2026-10-14', ['next']],
    ]);
  });

  it('leaves cancelled ones out (§48)', () => {
    expect(groupByDay([substitution({ status: 'CANCELLED' })], '2026-10-13', week)).toEqual([]);
  });

  it('shows a swap on both of its days, the swap lesson by its own time (S-15)', () => {
    const other = substitution({
      id: 'other',
      date: '2026-10-16',
      timeSlots: [slot(5, '11:10', '12:00')],
    });
    expect(
      cards(groupByDay([other, swap('2026-10-13', '2026-10-16')], '2026-10-13', week)),
    ).toEqual([
      ['2026-10-13', ['swap']],
      ['2026-10-16', ['swap:swap', 'other']],
    ]);
  });

  it('keeps only the days of the week: a swap from another week brings its swap lesson (S-15)', () => {
    expect(cards(groupByDay([swap('2026-10-09', '2026-10-14')], '2026-10-13', week))).toEqual([
      ['2026-10-14', ['swap:swap']],
    ]);
    expect(cards(groupByDay([swap('2026-10-14', '2026-10-20')], '2026-10-13', week))).toEqual([
      ['2026-10-14', ['swap']],
    ]);
  });
});

describe('needingMyReview', () => {
  it('is the requests of the user marked for review, oldest first (M-12)', () => {
    const later = substitution({ id: 'later', reviewRequired: true, date: '2026-10-16' });
    const sooner = substitution({ id: 'sooner', reviewRequired: true, date: '2026-10-07' });
    const others = [
      substitution({ id: 'clean' }),
      substitution({ id: 'theirs', reviewRequired: true, requesterId: 'u-cris' }),
      substitution({ id: 'completed', reviewRequired: true, status: 'COMPLETED' }),
      substitution({ id: 'cancelled', reviewRequired: true, status: 'CANCELLED' }),
    ];
    expect(needingMyReview([later, ...others, sooner], 'u-ana').map((s) => s.id)).toEqual([
      'sooner',
      'later',
    ]);
  });
});

describe('awaitingMyResponse', () => {
  it('is the waiting ones where the user is the substitute', () => {
    const mine = substitution({ id: 'mine', status: 'WAITING_CONFIRMATION' });
    const others = [
      substitution({ id: 'confirmed' }),
      substitution({ id: 'other', status: 'WAITING_CONFIRMATION', substituteId: 'u-cris' }),
    ];
    expect(awaitingMyResponse([...others, mine], 'u-bia').map((s) => s.id)).toEqual(['mine']);
  });

  it('puts the nearest by date first', () => {
    const later = substitution({ id: 'later', status: 'WAITING_CONFIRMATION', date: '2026-10-16' });
    const sooner = substitution({
      id: 'sooner',
      status: 'WAITING_CONFIRMATION',
      date: '2026-10-14',
    });
    expect(awaitingMyResponse([later, sooner], 'u-bia').map((s) => s.id)).toEqual([
      'sooner',
      'later',
    ]);
  });
});

describe('weekEvents', () => {
  const week = { start: '2026-10-12', end: '2026-10-18' } as const;

  it('keeps the active events that touch the week, by start date', () => {
    const inside = event({ id: 'a', startDate: '2026-10-16', endDate: '2026-10-16' });
    const crossing = event({ id: 'b', startDate: '2026-10-09', endDate: '2026-10-13' });
    const outside = event({ id: 'c', startDate: '2026-10-19', endDate: '2026-10-19' });
    const inactive = event({ id: 'd', isActive: false });
    expect(weekEvents([inside, outside, inactive, crossing], week).map((e) => e.id)).toEqual([
      'b',
      'a',
    ]);
  });
});
