import type { LeaveLesson, LeaveLessonResult } from '@/domain/models/leave';
import { lessonKey } from '@/domain/policies/leave';
import { formatShortDay } from '@/presentation/format/date-time';
import { messageForCode, t } from '@/presentation/i18n';

import { leaveOutcome, needsSheet } from '../leave-result';

const texts = t.leave;

const slot = (id: string, startTime: string, endTime: string) => ({
  id,
  name: id,
  shift: 'MORNING' as const,
  startTime,
  endTime,
  order: 1,
});

const lesson = (date: string, subjectName: string, start: string, end: string): LeaveLesson => ({
  date,
  offeringId: `o-${subjectName}`,
  subjectName,
  classId: 'k-1',
  className: '1º Ano Teste',
  courseId: 'c-1',
  courseName: 'Curso Teste',
  timeSlots: [slot(`s-${start}`, start, end)],
  openSubstitutionId: null,
});

const done = (id: string, overrides: Partial<LeaveLessonResult> = {}): LeaveLessonResult => ({
  outcome: 'DONE',
  substitutionId: id,
  dropped: null,
  droppedTeacherName: null,
  problem: null,
  ...overrides,
});

describe('leave result', () => {
  const first = lesson('2026-11-03', 'Matemática II', '08:20', '09:10');
  const second = lesson('2026-11-04', 'Matemática III', '10:20', '11:10');
  const third = lesson('2026-11-06', 'Matemática I', '07:30', '08:20');
  const fourth = lesson('2026-11-06', 'Física I', '10:20', '11:10');
  const decisions = {
    [lessonKey(first)]: { kind: 'substitute' as const, id: 'u-bruno', name: 'Bruno Teste' },
    [lessonKey(second)]: {
      kind: 'swap' as const,
      teacherName: 'Juliana Teste',
      choice: { teacherId: 'u-ju', offeringId: 'o-lp', date: '2026-11-13', timeSlotIds: ['s-1'] },
      lesson: { date: '2026-11-13', subjectName: 'Língua Portuguesa', timeSlots: [] },
    },
    [lessonKey(third)]: { kind: 'substitute' as const, id: 'u-henrique', name: 'Henrique Teste' },
    [lessonKey(fourth)]: { kind: 'later' as const },
  };

  it('tells the lessons created as asked from the ones dropped, converted and not created', () => {
    const outcome = leaveOutcome(
      [first, second, third, fourth],
      decisions,
      [
        done('sub-1'),
        done('sub-2', {
          dropped: 'SWAP',
          droppedTeacherName: 'Juliana Teste',
          problem: {
            code: 'SCHEDULE_CONFLICT',
            validation: {
              conflicts: [
                {
                  code: 'REQUESTER_SCHEDULE_CONFLICT',
                  side: 'SWAP',
                  date: '2026-11-13',
                  start_time: '10:20',
                  end_time: '11:10',
                },
              ],
              fieldErrors: [],
            },
          },
        }),
        done('sub-3', {
          dropped: 'SUBSTITUTE',
          droppedTeacherName: 'Henrique Teste',
          problem: {
            code: 'SCHEDULE_CONFLICT',
            validation: {
              conflicts: [
                {
                  code: 'SUBSTITUTE_REGULAR_CLASS_CONFLICT',
                  side: 'MAIN',
                  teacher_name: 'Henrique Teste',
                  subject_name: 'Física I',
                  class_name: '3º Ano Teste',
                  date: '2026-11-06',
                  start_time: '07:30',
                  end_time: '08:20',
                },
              ],
              fieldErrors: [],
            },
          },
        }),
        {
          outcome: 'FAILED',
          substitutionId: null,
          dropped: null,
          droppedTeacherName: null,
          problem: {
            code: 'SCHEDULE_CONFLICT',
            validation: {
              conflicts: [
                {
                  code: 'DUPLICATE_SUBSTITUTION',
                  side: 'MAIN',
                  teacher_name: 'Rafael Teste',
                  class_name: '1º Ano Teste',
                  date: '2026-11-06',
                  start_time: '10:20',
                  end_time: '11:10',
                  conflicting_substitution_id: 'sub-open',
                },
              ],
              fieldErrors: [],
            },
          },
        },
      ],
      null,
    );

    expect(outcome).toMatchObject({ total: 4, done: 3, people: 1 });
    const when = (date: string, start: string, end: string) =>
      t.newSubstitution.when(formatShortDay(date), start, end);
    expect(outcome.dropped).toEqual([
      {
        line: texts.droppedLine(
          'Sex, 06/11 · 07:30–08:20 · Matemática I',
          t.newSubstitution.substituteHasClass(
            'Henrique Teste',
            'Física I',
            '3º Ano Teste',
            when('2026-11-06', '07:30', '08:20'),
          ),
        ),
        substitutionId: 'sub-3',
      },
    ]);
    expect(outcome.converted).toEqual([
      {
        line: texts.convertedLine(
          'Qua, 04/11 · 10:20–11:10 · Matemática III',
          texts.swapFailedBecause(
            'Juliana Teste',
            t.newSubstitution
              .requesterBusySelf(when('2026-11-13', '10:20', '11:10'))
              .replace(/^Você/, 'você'),
          ),
        ),
        substitutionId: 'sub-2',
      },
    ]);
    expect(outcome.failed).toEqual([
      {
        line: texts.failedLine(
          'Sex, 06/11 · 10:20–11:10 · Física I',
          t.newSubstitution.duplicate(
            'Rafael Teste',
            '1º Ano Teste',
            formatShortDay('2026-11-06'),
            '10:20',
            '11:10',
          ),
        ),
        openId: 'sub-open',
      },
    ]);
    expect(needsSheet(outcome)).toBe(true);
  });

  it('keeps the plain sentences when the problem names no reason', () => {
    const outcome = leaveOutcome(
      [second, third],
      decisions,
      [
        done('sub-2', {
          dropped: 'SWAP',
          droppedTeacherName: 'Juliana Teste',
          problem: {
            code: 'INACTIVE_REFERENCE',
            validation: { conflicts: [], fieldErrors: [] },
          },
        }),
        done('sub-3', { dropped: 'SUBSTITUTE', droppedTeacherName: 'Henrique Teste' }),
      ],
      null,
    );

    expect(outcome.converted[0]!.line).toBe(
      texts.convertedLine(
        'Qua, 04/11 · 10:20–11:10 · Matemática III',
        texts.swapFailedBecause('Juliana Teste', messageForCode('INACTIVE_REFERENCE')),
      ),
    );
    expect(outcome.dropped[0]!.line).toBe(
      texts.droppedLine(
        'Sex, 06/11 · 07:30–08:20 · Matemática I',
        texts.substituteNotFree('Henrique Teste'),
      ),
    );
  });

  it('names the substitute who cannot be designated', () => {
    const outcome = leaveOutcome(
      [third],
      decisions,
      [
        done('sub-3', {
          dropped: 'SUBSTITUTE',
          droppedTeacherName: 'Henrique Teste',
          problem: {
            code: 'VALIDATION_ERROR',
            validation: {
              conflicts: [],
              fieldErrors: [{ field: 'substitute_teacher_id', code: 'SUBSTITUTE_NOT_ELIGIBLE' }],
            },
          },
        }),
      ],
      null,
    );

    expect(outcome.dropped[0]!.line).toBe(
      texts.droppedLine(
        'Sex, 06/11 · 07:30–08:20 · Matemática I',
        texts.notEligible('Henrique Teste'),
      ),
    );
  });

  it('needs no sheet when every lesson was created as asked', () => {
    const outcome = leaveOutcome([first], decisions, [done('sub-1')], null);

    expect(outcome).toMatchObject({ total: 1, done: 1, people: 1 });
    expect(needsSheet(outcome)).toBe(false);
  });
});
