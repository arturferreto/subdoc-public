import { ApiError } from '@/domain/errors';
import { t } from '@/presentation/i18n';
import { makeLesson, makeOffering, makeTeacher } from '@/test-utils/catalog';

import { conflictMessage, lessonSections, lessonSpec } from '../timetable';

const slot = {
  id: 'slot-1',
  name: '1º período',
  shift: 'MORNING' as const,
  startTime: '07:30',
  endTime: '08:20',
  order: 1,
  isActive: true,
  version: 1,
};
const refs = { offerings: [makeOffering()], teachers: [makeTeacher()], slots: [slot] };

const teacherSide = {
  side: 'TEACHER',
  teacher_name: 'Ana Teste',
  class_name: '2º Ano Alfa',
  subject_name: 'Física',
  weekday: 'MONDAY',
  time_slot_name: '1º período',
  start_time: '07:30',
  end_time: '08:20',
};

describe('conflictMessage (M-11)', () => {
  it('names the teacher, the lesson and the slot, with the teacher rule', () => {
    const message = conflictMessage(
      new ApiError(409, 'TEACHING_SCHEDULE_CONFLICT', null, [], [teacherSide]),
    );
    expect(message).toBe(
      [
        'Ana Teste já tem aula de Física na turma 2º Ano Alfa às segundas, 1º período (07:30–08:20).',
        t.timetable.teacherRule,
      ].join('\n\n'),
    );
  });

  it('names the other teacher on a class conflict, with the class rule', () => {
    const message = conflictMessage(
      new ApiError(
        409,
        'TEACHING_SCHEDULE_CONFLICT',
        null,
        [],
        [{ ...teacherSide, side: 'CLASS', teacher_name: 'João Teste', subject_name: 'Matemática' }],
      ),
    );
    expect(message).toContain('A turma 2º Ano Alfa já tem Matemática com João Teste às segundas');
    expect(message).toContain(t.timetable.classRule);
    expect(message).not.toContain(t.timetable.teacherRule);
  });

  it('lists both sides and ignores other errors', () => {
    const both = conflictMessage(
      new ApiError(
        409,
        'TEACHING_SCHEDULE_CONFLICT',
        null,
        [],
        [teacherSide, { ...teacherSide, side: 'CLASS' }],
      ),
    );
    expect(both).toContain(t.timetable.teacherRule);
    expect(both).toContain(t.timetable.classRule);
    expect(conflictMessage(new ApiError(409, 'INACTIVE_REFERENCE'))).toBeNull();
    expect(conflictMessage(new ApiError(409, 'TEACHING_SCHEDULE_CONFLICT'))).toBeNull();
  });
});

describe('lessonSections', () => {
  const lessons = [
    makeLesson({ id: 'l-late', startTime: '09:00', endTime: '09:50', validUntil: '2026-12-18' }),
    makeLesson({ id: 'l-early' }),
    makeLesson({ id: 'l-tue', weekday: 'TUESDAY', classId: 'k-other' }),
    makeLesson({ id: 'l-off', isActive: false }),
  ];

  it('is empty until a class or teacher is chosen', () => {
    expect(lessonSections(lessons, 'class', null, refs, false)).toEqual([]);
  });

  it('lists the class by weekday and time, with the teacher and the validity', () => {
    const monday = lessonSections(lessons, 'class', 'k-1a', refs, false)[0]!;
    expect(monday.title).toBe('Segunda');
    expect(monday.rows.map((row) => row.id)).toEqual(['l-early', 'l-late']);
    expect(monday.rows[0]).toMatchObject({
      title: '1º · 07:30–08:20 · Matemática I',
      subtitle: 'Ana Teste',
    });
    expect(monday.rows[1]!.subtitle).toBe('Ana Teste · até 18/12');
  });

  it('shows the inactive lessons on request and the class when listing by teacher', () => {
    const shown = lessonSections(lessons, 'teacher', 'u-ana', refs, true);
    expect(shown[0]!.rows.map((row) => row.id)).toContain('l-off');
    expect(shown[0]!.rows[0]!.subtitle).toBe('1º Ano Alfa');
    expect(shown[1]!.rows.map((row) => row.id)).toEqual(['l-tue']);
  });
});

describe('lessonSpec', () => {
  const spec = lessonSpec({});

  it('asks for every choice when creating', () => {
    expect(Object.keys(spec.validate(spec.empty, 'create')).sort()).toEqual([
      'classId',
      'courseId',
      'offeringId',
      'teacherId',
      'timeSlotId',
      'weekday',
    ]);
  });

  it('rejects an end before the start and sends only the validity on an edit', () => {
    expect(
      spec.validate({ ...spec.empty, validFrom: '2026-10-20', validUntil: '2026-10-10' }, 'edit'),
    ).toEqual({ validUntil: t.timetable.errors.untilBeforeFrom });
    expect(spec.toChanges({ validUntil: null, teacherId: 'x' }, false)).toEqual({
      validUntil: null,
      isActive: false,
    });
  });
});
