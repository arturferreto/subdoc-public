import { ApiError, NetworkError } from '@/domain/errors';
import type { CalendarEvent } from '@/domain/models/academic';
import type { ScheduleOccurrence, TimeSlotSnapshot } from '@/domain/models/substitution';
import { messageForCode, t } from '@/presentation/i18n';

import {
  addDaysTo,
  candidateReason,
  conflictLine,
  describeValidation,
  closedDateMessage,
  dateDayState,
  dateLegend,
  lessonChoices,
  reviewReason,
  reviewStripText,
  saveProblem,
  slotsOn,
  swapLessons,
  swapProblemLines,
  swapSaveProblem,
  swapTeacherProblemLines,
  timeRanges,
  weekdaysText,
} from '../substitution-form';

describe('reviewReason (M-12)', () => {
  const marked = (reviewReasonCode: string | null, substituteId: string | null = 'u-bia') => ({
    reviewReasonCode,
    requesterId: 'u-ana',
    requesterName: 'Ana Teste',
    substituteId,
    substituteName: substituteId ? 'Bia Teste' : null,
    className: '2º Ano Alfa',
    date: '2026-10-14',
  });
  const review = t.review;

  it('names the people, or says "você" to themselves', () => {
    expect(reviewReason(marked('SUBSTITUTE_REGULAR_CLASS_CONFLICT'), 'u-ana')).toBe(
      review.hasClass('Bia Teste'),
    );
    expect(reviewReason(marked('SUBSTITUTE_SCHEDULE_CONFLICT'), 'u-bia')).toBe(
      review.inSubstitution(null),
    );
    expect(reviewReason(marked('REQUESTER_SCHEDULE_CONFLICT'), 'u-adm')).toBe(
      review.inSubstitution('Ana Teste'),
    );
    expect(reviewReason(marked('LESSON_NOT_IN_REQUESTER_SCHEDULE'), 'u-ana')).toBe(
      review.notInSchedule(null),
    );
  });

  it('describes the lesson problems of B4', () => {
    expect(reviewReason(marked('CLASS_SCHEDULE_CONFLICT'), 'u-ana')).toBe(
      review.classBusy('2º Ano Alfa'),
    );
    expect(reviewReason(marked('DUPLICATE_SUBSTITUTION'), 'u-ana')).toBe(review.duplicate);
    expect(reviewReason(marked('NON_SCHOOL_DAY'), 'u-ana')).toBe(review.nonSchoolDay('14/10'));
    expect(reviewReason(marked('INACTIVE_REFERENCE'), 'u-ana')).toBe(review.inactive);
  });

  it('reads the swap side after "Na aula da troca:" (C-12)', () => {
    const swap = {
      ...marked('SWAP_LESSON_NOT_IN_SCHEDULE'),
      reviewSide: 'SWAP' as const,
      classSwap: {
        offeringId: 'k-2a__s-por',
        subjectId: 's-por',
        subjectName: 'Língua Portuguesa II',
        date: '2026-10-16',
        timeSlots: [],
      },
    };
    expect(reviewStripText(swap, 'u-ana')).toBe(
      'A grade mudou. Na aula da troca: Língua Portuguesa II de sex, 16/10 não está mais na grade de Bia Teste. Revise esta substituição.',
    );
    expect(
      reviewStripText({ ...swap, reviewReasonCode: 'SUBSTITUTE_REGULAR_CLASS_CONFLICT' }, 'u-ana'),
    ).toBe(
      'A grade mudou. Na aula da troca: você agora tem aula neste horário. Revise esta substituição.',
    );
    expect(reviewStripText({ ...swap, reviewReasonCode: 'PARTICIPANT_DEACTIVATED' }, 'u-adm')).toBe(
      review.participantDeactivated('16/10'),
    );
    expect(
      reviewStripText({ ...swap, reviewSide: 'MAIN', reviewReasonCode: 'NON_SCHOOL_DAY' }, 'u-ana'),
    ).toBe(review.strip(review.nonSchoolDay('14/10')));
  });

  it('says nothing more for an unknown code or a substitute code without a substitute', () => {
    expect(reviewReason(marked('SOMETHING_NEW'), 'u-ana')).toBeNull();
    expect(reviewStripText(marked('DEPENDENCY_LOST'), 'u-ana')).toBe(
      'A grade mudou: a troca da qual esta substituição dependia foi desfeita. Revise esta substituição.',
    );
    expect(reviewReason(marked(null), 'u-ana')).toBeNull();
    expect(reviewReason(marked('SUBSTITUTE_SCHEDULE_CONFLICT', null), 'u-ana')).toBeNull();
    expect(review.strip(null)).toBe('A grade mudou. Revise esta substituição.');
  });
});

const slot = (id: string, start: string, end: string, order: number): TimeSlotSnapshot => ({
  id,
  name: `${order}º`,
  shift: 'MORNING',
  startTime: start,
  endTime: end,
  order,
});

function occurrence(overrides: Partial<ScheduleOccurrence> = {}): ScheduleOccurrence {
  return {
    date: '2026-10-14',
    offeringId: 'k-2a__s-mat',
    subjectName: 'Matemática II',
    classId: 'k-2a',
    className: '2º Ano Alfa',
    courseId: 'c-alfa',
    courseName: 'Curso Técnico Alfa',
    timeSlots: [slot('s2', '08:20', '09:10', 2), slot('s3', '09:10', '10:00', 3)],
    ...overrides,
  };
}

function event(overrides: Partial<CalendarEvent> = {}): CalendarEvent {
  return {
    id: 'e1',
    type: 'HOLIDAY',
    startDate: '2026-10-12',
    endDate: '2026-10-12',
    description: 'Feriado Teste',
    followsWeekday: null,
    isActive: true,
    version: 1,
    ...overrides,
  };
}

describe('lesson choices (M-08: only what the requester teaches)', () => {
  const occurrences = [
    occurrence(),
    occurrence({ date: '2026-10-19' }),
    occurrence({
      offeringId: 'k-1b__s-fis',
      subjectName: 'Física I',
      classId: 'k-1b',
      className: '1º Ano Beta',
      courseId: 'c-beta',
      courseName: 'Curso Técnico Beta',
    }),
    occurrence({ offeringId: 'k-2a__s-geo', subjectName: 'Geografia' }),
  ];

  it('lists each course once, by name', () => {
    expect(lessonChoices(occurrences, null, null).courses).toEqual([
      { value: 'c-alfa', label: 'Curso Técnico Alfa' },
      { value: 'c-beta', label: 'Curso Técnico Beta' },
    ]);
  });

  it('narrows classes by course and subjects by class', () => {
    const choices = lessonChoices(occurrences, 'c-alfa', 'k-2a');
    expect(choices.classes).toEqual([{ value: 'k-2a', label: '2º Ano Alfa' }]);
    expect(choices.subjects).toEqual([
      { value: 'k-2a__s-geo', label: 'Geografia' },
      { value: 'k-2a__s-mat', label: 'Matemática II' },
    ]);
  });

  it('has no classes or subjects before the previous field', () => {
    const choices = lessonChoices(occurrences, null, null);
    expect(choices.classes).toEqual([]);
    expect(choices.subjects).toEqual([]);
  });
});

describe('time slots of the day', () => {
  it('joins the occurrences of the offering on the date, by start time', () => {
    const split = [
      occurrence({ timeSlots: [slot('s5', '10:20', '11:10', 5)] }),
      occurrence({ timeSlots: [slot('s2', '08:20', '09:10', 2)] }),
      occurrence({ offeringId: 'other', timeSlots: [slot('s1', '07:30', '08:20', 1)] }),
      occurrence({ date: '2026-10-19', timeSlots: [slot('s4', '09:10', '10:00', 4)] }),
    ];
    expect(slotsOn(split, 'k-2a__s-mat', '2026-10-14').map((item) => item.id)).toEqual([
      's2',
      's5',
    ]);
  });

  it('shows contiguous slots as one range and separate ones apart', () => {
    expect(timeRanges([slot('s2', '08:20', '09:10', 2), slot('s3', '09:10', '10:00', 3)])).toBe(
      '08:20–10:00',
    );
    expect(timeRanges([slot('s3', '09:10', '10:00', 3), slot('s1', '07:30', '08:20', 1)])).toBe(
      '07:30–08:20, 09:10–10:00',
    );
  });
});

describe('weekdays of the subject (helper of the date field)', () => {
  it('names the weekdays from Monday on, each once', () => {
    const occurrences = [
      occurrence({ date: '2026-10-21' }),
      occurrence({ date: '2026-10-19' }),
      occurrence({ date: '2026-10-14' }),
      occurrence({ date: '2026-10-22' }),
    ];
    expect(weekdaysText(occurrences, 'k-2a__s-mat')).toBe('segunda, quarta e quinta');
  });

  it('is empty for a subject without lessons', () => {
    expect(weekdaysText([occurrence()], 'none')).toBe('');
  });
});

describe('date sheet (M-01, P34)', () => {
  const today = '2026-10-13';
  const events = [
    event(),
    event({
      id: 'e2',
      type: 'RECESS',
      startDate: '2026-10-15',
      endDate: '2026-10-15',
      description: 'Recesso Teste',
    }),
    event({
      id: 'e3',
      type: 'SCHOOL_SATURDAY',
      startDate: '2026-10-17',
      endDate: '2026-10-17',
      description: 'Sábado Teste',
      followsWeekday: 'MONDAY',
    }),
    event({ id: 'e4', startDate: '2026-10-16', endDate: '2026-10-16', isActive: false }),
  ];
  const state = dateDayState(today, events);

  it('blocks the days before today and keeps today', () => {
    expect(state('2026-10-12')).toEqual({ kind: 'unavailable', reason: t.newSubstitution.dayPast });
    expect(state(today)).toEqual({ kind: 'available' });
  });

  it('marks active holidays and recesses with the reason; a school Saturday stays open', () => {
    expect(state('2026-10-15')).toEqual({
      kind: 'holiday',
      reason: t.newSubstitution.dayClosed('recesso', 'Recesso Teste'),
    });
    expect(state('2026-10-16')).toEqual({ kind: 'available' });
    expect(state('2026-10-17')).toEqual({ kind: 'available' });
  });

  it('explains the closed days of the month in the legend', () => {
    expect(dateLegend(events, { year: 2026, month: 10 })).toEqual([
      '12/10 feriado: Feriado Teste',
      '15/10 recesso: Recesso Teste',
      '17/10 sábado letivo (grade de segunda)',
    ]);
    expect(dateLegend(events, { year: 2026, month: 11 })).toEqual([]);
  });

  it('says why a picked date cannot have a lesson', () => {
    expect(closedDateMessage('2026-10-12', today, events)).toBe(t.newSubstitution.pastDate);
    expect(closedDateMessage('2026-10-15', today, events)).toBe(
      t.newSubstitution.closedDate('15/10', 'recesso', 'Recesso Teste'),
    );
    expect(closedDateMessage('2026-10-14', today, events)).toBeNull();
  });

  it('adds days across months', () => {
    expect(addDaysTo('2026-10-31', 1)).toBe('2026-11-01');
    expect(addDaysTo('2026-10-14', 27)).toBe('2026-11-10');
  });
});

describe('save problems', () => {
  const conflict = {
    date: '2026-10-14',
    start_time: '08:20',
    end_time: '09:10',
    teacher_name: 'Ana Teste',
    class_name: '2º Ano Alfa',
  };

  it('turns the conflicts of a 409 into one line each and goes back to the lesson', () => {
    const error = new ApiError(
      409,
      'SCHEDULE_CONFLICT',
      null,
      [],
      [
        { ...conflict, code: 'REQUESTER_SCHEDULE_CONFLICT' },
        { ...conflict, code: 'CLASS_SCHEDULE_CONFLICT' },
        { ...conflict, code: 'DUPLICATE_SUBSTITUTION' },
      ],
    );
    const when = t.newSubstitution.when('qua, 14/10', '08:20', '09:10');
    expect(saveProblem(error, null)).toEqual({
      lines: [
        t.newSubstitution.requesterBusySelf(when),
        t.newSubstitution.classBusy('2º Ano Alfa', when),
        t.newSubstitution.duplicate('Ana Teste', '2º Ano Alfa', 'qua, 14/10', '08:20', '09:10'),
      ],
      hint: `${t.newSubstitution.fixLesson} ${t.newSubstitution.nothingSaved}`,
      step: 1,
      action: t.newSubstitution.goToLesson,
    });
  });

  it('names the requester when an ADMIN registers on behalf of a teacher', () => {
    const error = new ApiError(
      409,
      'SCHEDULE_CONFLICT',
      null,
      [],
      [{ ...conflict, code: 'REQUESTER_SCHEDULE_CONFLICT' }],
    );
    expect(saveProblem(error, 'Bia Teste').lines).toEqual([
      t.newSubstitution.requesterBusyOther(
        'Bia Teste',
        t.newSubstitution.when('qua, 14/10', '08:20', '09:10'),
      ),
    ]);
  });

  it.each([
    ['DATE_IN_PAST', t.newSubstitution.pastDate],
    ['LESSON_NOT_IN_REQUESTER_SCHEDULE', t.newSubstitution.notInScheduleSelf],
    ['NON_SCHOOL_DAY', t.newSubstitution.nonSchoolDay('14/10')],
  ])('sends the 422 %s back to the lesson step', (code, line) => {
    const problem = saveProblem(new ApiError(422, code), null, '2026-10-14');
    expect(problem.lines).toEqual([line]);
    expect(problem.step).toBe(1);
  });

  it('names the inactive requester (REQUESTER_NOT_ELIGIBLE), or speaks to the person', () => {
    expect(saveProblem(new ApiError(422, 'REQUESTER_NOT_ELIGIBLE'), 'Bia Teste').lines).toEqual([
      t.newSubstitution.requesterInactive('Bia Teste'),
    ]);
    expect(saveProblem(new ApiError(422, 'REQUESTER_NOT_ELIGIBLE'), null).lines).toEqual([
      t.newSubstitution.requesterInactiveSelf,
    ]);
  });

  it('offers to open the existing record of a duplicate (S-2 of the A1 review)', () => {
    const error = new ApiError(
      409,
      'SCHEDULE_CONFLICT',
      null,
      [],
      [{ ...conflict, code: 'DUPLICATE_SUBSTITUTION', conflicting_substitution_id: 'sub-old' }],
    );
    expect(saveProblem(error, null).openId).toBe('sub-old');
  });

  it('takes a justification error back to step 4 and marks the field', () => {
    const error = new ApiError(400, 'VALIDATION_ERROR', null, [
      { field: 'justification', code: 'MAX_LENGTH' },
    ]);
    expect(saveProblem(error, null)).toMatchObject({
      step: 4,
      field: t.newSubstitution.justificationTooLong,
    });
  });

  it('takes a missing declaration back to step 2', () => {
    const error = new ApiError(400, 'VALIDATION_ERROR', null, [
      { field: 'has_activity_declaration', code: 'ACTIVITY_DECLARATION_REQUIRED' },
    ]);
    expect(saveProblem(error, null).step).toBe(2);
  });

  it('keeps the person on the review when the connection failed', () => {
    expect(saveProblem(new NetworkError(), null)).toEqual({
      lines: [t.newSubstitution.networkError],
      hint: t.newSubstitution.nothingSaved,
      step: 4,
      action: t.newSubstitution.tryAgain,
    });
  });
});

describe('substitute conflicts (C-09, C-10)', () => {
  const base = { date: '2026-10-14', start_time: '08:20', end_time: '09:10' };
  const when = t.newSubstitution.when('qua, 14/10', '08:20', '09:10');

  it('writes the lines of rules 1, 3 and 4', () => {
    expect(conflictLine({ ...base, code: 'REQUESTER_IS_SUBSTITUTE' }, null)).toBe(
      t.newSubstitution.requesterIsSubstitute,
    );
    expect(
      conflictLine({ ...base, code: 'SUBSTITUTE_SCHEDULE_CONFLICT', teacher_name: 'Bia' }, null),
    ).toBe(t.newSubstitution.substituteBusy('Bia', when));
    expect(
      conflictLine(
        {
          ...base,
          code: 'SUBSTITUTE_REGULAR_CLASS_CONFLICT',
          teacher_name: 'Bia',
          subject_name: 'Física',
          class_name: '1º Ano',
        },
        null,
      ),
    ).toBe(t.newSubstitution.substituteHasClass('Bia', 'Física', '1º Ano', when));
  });

  it('builds the reason of a busy candidate from the conflict code', () => {
    const busy = { id: 'u', name: 'N', email: 'e', photoUrl: null, available: false };
    expect(
      candidateReason({
        ...busy,
        conflict: {
          ...base,
          code: 'SUBSTITUTE_REGULAR_CLASS_CONFLICT',
          subject_name: 'Física',
          class_name: '1º Ano',
        },
      }),
    ).toBe(t.newSubstitution.candidateBusyRegular('Física', '1º Ano', '08:20'));
    expect(
      candidateReason({ ...busy, conflict: { ...base, code: 'SUBSTITUTE_SCHEDULE_CONFLICT' } }),
    ).toBe(t.newSubstitution.candidateBusySubstitution('08:20'));
    expect(candidateReason({ ...busy, conflict: null })).toBe(t.newSubstitution.candidateBusy);
  });

  it('goes back to the substitute step when a 409 is only about the substitute', () => {
    const error = new ApiError(
      409,
      'SCHEDULE_CONFLICT',
      null,
      [],
      [{ ...base, code: 'SUBSTITUTE_SCHEDULE_CONFLICT', teacher_name: 'Bia' }],
    );
    expect(saveProblem(error, null).step).toBe(3);
    expect(saveProblem(new ApiError(422, 'SUBSTITUTE_NOT_ELIGIBLE'), null).step).toBe(3);
  });
});

describe('describeValidation (pre-validation of the lesson)', () => {
  const conflict = {
    code: 'CLASS_SCHEDULE_CONFLICT',
    side: 'MAIN',
    date: '2026-10-14',
    start_time: '08:20',
    end_time: '09:10',
    time_slot_id: 's2',
    class_name: '2º Ano',
    conflicting_substitution_id: 'sub-9',
  };

  it('is null when nothing blocks', () => {
    expect(describeValidation({ conflicts: [], fieldErrors: [] }, null, '2026-10-14')).toBeNull();
  });

  it('lists the conflicts of the lesson, the chips in conflict and the record to open', () => {
    const check = describeValidation(
      { conflicts: [conflict], fieldErrors: [] },
      null,
      '2026-10-14',
    );
    expect(check).toEqual({
      lines: [conflictLine(conflict, null)],
      slotIds: ['s2'],
      openId: 'sub-9',
    });
  });

  it('adds the 422 rules and leaves out the swap side', () => {
    const check = describeValidation(
      {
        conflicts: [{ ...conflict, side: 'SWAP' }],
        fieldErrors: [{ field: 'substitution_date', code: 'NON_SCHOOL_DAY' }],
      },
      null,
      '2026-10-15',
    );
    expect(check?.lines).toEqual([t.newSubstitution.nonSchoolDay('15/10')]);
    expect(check?.slotIds).toEqual([]);
  });
});

describe('class swap (4.4, M-03)', () => {
  const swapTexts = t.newSubstitution;
  const original = {
    date: '2026-10-14',
    timeSlots: [slot('s2', '08:20', '09:10', 2), slot('s3', '09:10', '10:00', 3)],
  };
  const swapConflict = {
    code: 'SUBSTITUTE_REGULAR_CLASS_CONFLICT',
    side: 'SWAP',
    date: '2026-10-16',
    start_time: '10:20',
    end_time: '11:10',
    teacher_name: 'Ana Teste',
    subject_name: 'Química I',
    class_name: '1º Ano Informática',
  };

  it('offers lessons from the original date on, and on that day only those apart from it', () => {
    const before = occurrence({ date: '2026-10-13', offeringId: 'before' });
    const overlapping = occurrence({
      offeringId: 'overlap',
      timeSlots: [slot('s3', '09:10', '10:00', 3)],
    });
    const apart = occurrence({ offeringId: 'apart', timeSlots: [slot('s5', '10:20', '11:10', 5)] });
    const friday = occurrence({
      date: '2026-10-16',
      offeringId: 'friday',
      timeSlots: [slot('s1', '07:30', '08:20', 1)],
    });
    expect(
      swapLessons([friday, overlapping, before, apart], original).map((o) => o.offeringId),
    ).toEqual(['apart', 'friday']);
  });

  it('puts a single conflict of the swap side after the prefix, with "você"', () => {
    expect(swapProblemLines([swapConflict], [], 'Bia Teste', 2, null, '2026-10-16')).toEqual([
      'Na aula da troca: você tem aula de Química I (1º Ano Informática) em sex, 16/10, das 10:20 às 11:10.',
    ]);
    expect(swapProblemLines([swapConflict], [], 'Bia Teste', 2, 'Ana Teste', '2026-10-16')).toEqual(
      [
        'Na aula da troca: Ana Teste tem aula de Química I (1º Ano Informática) em sex, 16/10, das 10:20 às 11:10.',
      ],
    );
  });

  it('lists the swap rules one per line and leaves the main side out', () => {
    const rule = (field: string, code: string) => ({ field: `class_swap.${field}`, code });
    const lines = swapProblemLines(
      [{ ...swapConflict, side: 'MAIN' }],
      [
        rule('swap_subject_offering_id', 'SWAP_DIFFERENT_CLASS'),
        rule('swap_time_slot_ids', 'SWAP_TOO_MANY_TIME_SLOTS'),
        rule('swap_date', 'SWAP_DATE_BEFORE_ORIGINAL'),
        rule('swap_time_slot_ids', 'SWAP_OVERLAPS_ORIGINAL'),
        rule('swap_subject_offering_id', 'SWAP_LESSON_NOT_IN_SCHEDULE'),
        rule('swap_date', 'SWAP_DATE_TOO_FAR'),
        { field: 'justification', code: 'REQUIRED' },
      ],
      'Bia Teste',
      2,
      null,
      '2026-10-16',
    );
    expect(lines).toEqual([
      'Na aula da troca:',
      `• ${swapTexts.swapDifferentClass}`,
      '• Escolha no máximo 2 períodos na aula da troca.',
      `• ${swapTexts.swapBeforeOriginal}`,
      `• ${swapTexts.swapOverlapsOriginal}`,
      '• Esta aula não está na grade de Bia Teste nessa data.',
      `• ${swapTexts.swapTooFar}`,
    ]);
    expect(swapProblemLines([], [], 'Bia Teste', 2, null, '2026-10-16')).toEqual([]);
  });

  it('tells the problems of the swap teacher on the original lesson apart (rules 1, 3, 4)', () => {
    const busy = {
      ...swapConflict,
      code: 'SUBSTITUTE_SCHEDULE_CONFLICT',
      side: 'MAIN',
      date: '2026-10-14',
      start_time: '08:20',
      end_time: '09:10',
      teacher_name: 'Bia Teste',
    };
    expect(
      swapTeacherProblemLines(
        [busy, swapConflict, { ...busy, code: 'CLASS_SCHEDULE_CONFLICT' }],
        [{ field: 'class_swap.swap_teacher_id', code: 'SUBSTITUTE_NOT_ELIGIBLE' }],
        null,
      ),
    ).toEqual([
      t.newSubstitution.substituteBusy('Bia Teste', 'qua, 14/10, das 08:20 às 09:10'),
      messageForCode('SUBSTITUTE_NOT_ELIGIBLE'),
    ]);
    expect(swapTeacherProblemLines([swapConflict], [], null)).toEqual([]);
  });

  it('sends a failed save of a swap back to the swap lesson or the teacher', () => {
    const rules = new ApiError(422, 'SWAP_RULE_VIOLATION', null, [
      { field: 'class_swap.swap_date', code: 'SWAP_DATE_TOO_FAR' },
    ]);
    expect(swapSaveProblem(rules, 'Bia Teste', 2, null, '2026-10-16')).toMatchObject({
      lines: ['Na aula da troca:', `• ${swapTexts.swapTooFar}`],
      step: 3,
      swapView: 'lesson',
      action: swapTexts.swapOtherLesson,
    });
    const conflict = new ApiError(409, 'SCHEDULE_CONFLICT', null, [], [swapConflict]);
    expect(swapSaveProblem(conflict, 'Bia Teste', 2, null, '2026-10-16')).toMatchObject({
      step: 3,
      swapView: 'lesson',
    });
    expect(
      swapSaveProblem(new ApiError(422, 'SUBSTITUTE_NOT_ELIGIBLE'), 'Bia Teste', 2, null, ''),
    ).toMatchObject({ step: 3, swapView: 'teacher', action: swapTexts.swapOtherTeacher });
    const main = new ApiError(
      409,
      'SCHEDULE_CONFLICT',
      null,
      [],
      [{ ...swapConflict, side: 'MAIN' }],
    );
    expect(swapSaveProblem(main, 'Bia Teste', 2, null, '2026-10-16')).toBeNull();
  });
});
