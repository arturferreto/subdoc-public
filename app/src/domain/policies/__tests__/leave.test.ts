import type { CalendarEvent } from '@/domain/models/academic';
import type { LeaveLesson, LessonDecision } from '@/domain/models/leave';

import {
  fillLater,
  lessonKey,
  lessonsByDay,
  leaveRangeProblem,
  missingDecisions,
  summarizeLeave,
  swapDateAllowed,
} from '../leave';

const slot = (id: string, startTime: string, endTime: string) => ({
  id,
  name: id,
  shift: 'MORNING' as const,
  startTime,
  endTime,
  order: Number(id.slice(1)),
});

const lesson = (date: string, overrides: Partial<LeaveLesson> = {}): LeaveLesson => ({
  date,
  offeringId: 'o-mat2',
  subjectName: 'Matemática II',
  classId: 'k-2a',
  className: '2º Ano Teste',
  courseId: 'c-1',
  courseName: 'Curso Teste',
  timeSlots: [slot('p2', '08:20', '09:10'), slot('p3', '09:10', '10:00')],
  openSubstitutionId: null,
  ...overrides,
});

const event = (
  type: CalendarEvent['type'],
  startDate: string,
  endDate: string,
  description: string,
): CalendarEvent => ({
  id: `${type}-${startDate}`,
  version: 1,
  isActive: true,
  type,
  startDate,
  endDate,
  description,
  followsWeekday: type === 'SCHOOL_SATURDAY' ? 'MONDAY' : null,
});

describe('leave period (V-04)', () => {
  it('runs from today on, ends on or after it starts and takes at most 30 days', () => {
    const today = '2026-10-30';
    expect(leaveRangeProblem('2026-11-02', '2026-11-07', today)).toBeNull();
    expect(leaveRangeProblem('2026-10-29', '2026-11-07', today)).toBe('past');
    expect(leaveRangeProblem('2026-11-07', '2026-11-02', today)).toBe('order');
    expect(leaveRangeProblem('2026-11-02', '2026-12-01', today)).toBeNull();
    expect(leaveRangeProblem('2026-11-02', '2026-12-02', today)).toBe('tooLong');
  });
});

describe('leave summary', () => {
  const lessons = [
    lesson('2026-11-03'),
    lesson('2026-11-03', { timeSlots: [slot('p6', '13:30', '14:20')] }),
    lesson('2026-11-05', {
      timeSlots: [slot('p2', '08:20', '09:10')],
      openSubstitutionId: 'sub-9',
    }),
    lesson('2026-11-07'),
  ];
  const events = [
    event('HOLIDAY', '2026-11-02', '2026-11-02', 'Finados'),
    event('SCHOOL_SATURDAY', '2026-11-07', '2026-11-07', 'Sábado letivo'),
    event('HOLIDAY', '2026-12-25', '2026-12-25', 'Natal'),
  ];

  it('counts the lessons, days and periods it takes, and leaves out the open ones', () => {
    const summary = summarizeLeave(lessons, events, '2026-11-02', '2026-11-07');

    expect(summary.lessons.map((item) => item.date)).toEqual([
      '2026-11-03',
      '2026-11-03',
      '2026-11-07',
    ]);
    expect(summary.outside.map((item) => item.openSubstitutionId)).toEqual(['sub-9']);
    expect(summary.days).toBe(2);
    expect(summary.periods).toBe(5);
    expect(summary.first).toBe('2026-11-03');
    expect(summary.last).toBe('2026-11-07');
  });

  it('names the holidays it skips and the school Saturdays it takes, in the period only', () => {
    const summary = summarizeLeave(lessons, events, '2026-11-02', '2026-11-07');

    expect(summary.skipped.map((item) => item.description)).toEqual(['Finados']);
    expect(summary.saturdays.map((item) => item.startDate)).toEqual(['2026-11-07']);
  });

  it('groups the lessons by day, in order', () => {
    const days = lessonsByDay([lessons[3]!, lessons[1]!, lessons[0]!]);

    expect(days.map((day) => day.date)).toEqual(['2026-11-03', '2026-11-07']);
    expect(days[0]!.lessons.map((item) => item.timeSlots[0]!.startTime)).toEqual([
      '08:20',
      '13:30',
    ]);
  });
});

describe('lesson decisions (D3)', () => {
  const lessons = [lesson('2026-11-03'), lesson('2026-11-04'), lesson('2026-11-06')];
  const bruno: LessonDecision = { kind: 'substitute', id: 'u-bruno', name: 'Bruno Teste' };

  it('needs a decision for every lesson', () => {
    expect(missingDecisions(lessons, {})).toBe(3);
    expect(missingDecisions(lessons, { [lessonKey(lessons[0]!)]: bruno })).toBe(2);
  });

  it('"Definir depois para todas" fills only the lessons still without one', () => {
    const decided = fillLater(lessons, { [lessonKey(lessons[0]!)]: bruno });

    expect(decided[lessonKey(lessons[0]!)]).toEqual(bruno);
    expect(decided[lessonKey(lessons[1]!)]).toEqual({ kind: 'later' });
    expect(missingDecisions(lessons, decided)).toBe(0);
  });

  it('tells two lessons of the same day apart by their periods', () => {
    expect(lessonKey(lessons[0]!)).not.toBe(
      lessonKey({ ...lessons[0]!, timeSlots: [slot('p6', '13:30', '14:20')] }),
    );
  });
});

describe('swap side (D5)', () => {
  it('never gives back a lesson inside the leave itself', () => {
    expect(swapDateAllowed('2026-11-09', '2026-11-02', '2026-11-07')).toBe(true);
    expect(swapDateAllowed('2026-11-02', '2026-11-02', '2026-11-07')).toBe(false);
    expect(swapDateAllowed('2026-11-07', '2026-11-02', '2026-11-07')).toBe(false);
    expect(swapDateAllowed('2026-10-31', '2026-11-02', '2026-11-07')).toBe(true);
  });
});
