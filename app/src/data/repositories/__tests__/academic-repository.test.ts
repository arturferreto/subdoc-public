import { createApiClient } from '@/data/api/client';
import { ApiError } from '@/domain/errors';
import { subscribeToCollection, type CollectionListener } from '@/firebase';

import {
  createAcademicTermRepository,
  createCalendarEventRepository,
  createClassRepository,
  createCourseRepository,
  createOfferingRepository,
  createSubjectRepository,
  createTeacherDirectoryRepository,
  createTeachingScheduleRepository,
  createTimeSlotRepository,
} from '../academic-repository';

jest.mock('@/firebase', () => ({ subscribeToCollection: jest.fn() }));

const audit = {
  is_active: true,
  created_at: '2026-10-14T10:00:00Z',
  updated_at: '2026-10-14T10:00:00Z',
  version: 2,
};

function setup(status: number, body: unknown) {
  const requests: Request[] = [];
  const fetchMock = jest.fn(async (input: Request) => {
    requests.push(input);
    return new Response(JSON.stringify(body), {
      status,
      headers: {
        'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json',
      },
    });
  });
  const client = createApiClient({
    baseUrl: 'https://api.test',
    appVersion: '0.1.0',
    getIdToken: async () => 'token',
    fetch: fetchMock as unknown as typeof globalThis.fetch,
  });
  return { client, requests };
}

describe('course repository', () => {
  it('creates a course with trimmed texts and returns its id', async () => {
    const { client, requests } = setup(201, {
      id: 'c1',
      name: 'Curso Alfa',
      acronym: 'ALFA',
      ...audit,
    });

    const id = await createCourseRepository(client).create({
      name: '  Curso Alfa ',
      acronym: ' ALFA ',
    });

    expect(id).toEqual({ id: 'c1' });
    expect(requests[0]?.method).toBe('POST');
    expect(requests[0]?.url).toBe('https://api.test/v1/courses');
    expect(await requests[0]?.json()).toEqual({ name: 'Curso Alfa', acronym: 'ALFA' });
  });

  it('patches only the changed fields as merge-patch with If-Match', async () => {
    const { client, requests } = setup(200, { id: 'c1', name: 'X', acronym: 'X', ...audit });

    await createCourseRepository(client).update('c1', 4, { acronym: ' BETA ' });

    const request = requests[0]!;
    expect(request.method).toBe('PATCH');
    expect(request.url).toBe('https://api.test/v1/courses/c1');
    expect(request.headers.get('Content-Type')).toBe('application/merge-patch+json');
    expect(request.headers.get('If-Match')).toBe('"4"');
    expect(await request.json()).toEqual({ acronym: 'BETA' });
  });

  it('deactivates with is_active only', async () => {
    const { client, requests } = setup(200, { id: 'c1', name: 'X', acronym: 'X', ...audit });

    await createCourseRepository(client).update('c1', 4, { isActive: false });

    expect(await requests[0]?.json()).toEqual({ is_active: false });
  });

  it('reads the number of future substitutions that use the course (P40)', async () => {
    const { client, requests } = setup(200, { future_substitutions_count: 3 });

    expect(await createCourseRepository(client).deactivationImpact('c1')).toBe(3);
    expect(requests[0]?.url).toBe('https://api.test/v1/courses/c1/deactivation-impact');
  });

  it('turns a 409 DUPLICATE_RESOURCE into an ApiError with the code', async () => {
    const { client } = setup(409, {
      type: 'urn:subdoc:problem:duplicate-resource',
      title: 'Duplicado',
      status: 409,
      code: 'DUPLICATE_RESOURCE',
    });

    await expect(
      createCourseRepository(client).create({ name: 'A', acronym: 'A' }),
    ).rejects.toEqual(expect.objectContaining({ status: 409, code: 'DUPLICATE_RESOURCE' }));
    await expect(
      createCourseRepository(client).create({ name: 'A', acronym: 'A' }),
    ).rejects.toBeInstanceOf(ApiError);
  });

  it('maps the documents of the listener and skips the malformed ones', () => {
    const warn = jest.spyOn(console, 'warn').mockImplementation(() => undefined);
    const subscribe = jest.mocked(subscribeToCollection);
    let firestoreListener: CollectionListener | undefined;
    subscribe.mockImplementation((path, listener) => {
      expect(path).toBe('courses');
      firestoreListener = listener;
      return () => undefined;
    });
    const onData = jest.fn();
    const { client } = setup(200, {});

    createCourseRepository(client).watchAll({ onData, onError: jest.fn() });
    firestoreListener?.onData(
      [
        {
          id: 'c1',
          fields: {
            name: 'Curso Alfa',
            acronym: 'ALFA',
            is_active: true,
            version: 1,
            created_by_id: 'u-admin',
          },
        },
        { id: 'broken', fields: { name: 'Sem sigla', is_active: true, version: 1 } },
      ],
      true,
    );

    expect(onData).toHaveBeenCalledWith(
      [{ id: 'c1', name: 'Curso Alfa', acronym: 'ALFA', isActive: true, version: 1 }],
      true,
    );
    warn.mockRestore();
  });
});

describe('class repository', () => {
  const classDto = {
    id: 'k1',
    course_id: 'c1',
    course_name: 'Curso Alfa',
    name: '1º Ano',
    year: 2026,
    semester: null,
    ...audit,
  };

  it('creates a class with course, year and an annual semester', async () => {
    const { client, requests } = setup(201, classDto);

    await createClassRepository(client).create({
      courseId: 'c1',
      name: ' 1º Ano ',
      year: 2026,
      semester: null,
    });

    expect(await requests[0]?.json()).toEqual({
      course_id: 'c1',
      name: '1º Ano',
      year: 2026,
      semester: null,
    });
  });

  it('sends semester null when the class becomes annual and never sends the course', async () => {
    const { client, requests } = setup(200, classDto);

    await createClassRepository(client).update('k1', 2, { semester: null, year: 2027 });

    expect(await requests[0]?.json()).toEqual({ semester: null, year: 2027 });
  });

  it('maps a class document without semester as annual', () => {
    const subscribe = jest.mocked(subscribeToCollection);
    let firestoreListener: CollectionListener | undefined;
    subscribe.mockImplementation((_path, listener) => {
      firestoreListener = listener;
      return () => undefined;
    });
    const onData = jest.fn();
    const { client } = setup(200, {});

    createClassRepository(client).watchAll({ onData, onError: jest.fn() });
    firestoreListener?.onData(
      [
        {
          id: 'k1',
          fields: {
            course_id: 'c1',
            course_name: 'Curso Alfa',
            name: '1º Ano',
            year: 2026,
            is_active: false,
            version: 3,
          },
        },
      ],
      false,
    );

    expect(onData).toHaveBeenCalledWith(
      [
        {
          id: 'k1',
          courseId: 'c1',
          courseName: 'Curso Alfa',
          name: '1º Ano',
          year: 2026,
          semester: null,
          isActive: false,
          version: 3,
        },
      ],
      false,
    );
  });
});

describe('subject repository', () => {
  it('creates and renames a subject', async () => {
    const created = setup(201, { id: 's1', name: 'Matemática I', ...audit });
    expect(
      await createSubjectRepository(created.client).create({ name: ' Matemática I ' }),
    ).toEqual({ id: 's1' });
    expect(await created.requests[0]?.json()).toEqual({ name: 'Matemática I' });

    const renamed = setup(200, { id: 's1', name: 'Matemática II', ...audit });
    await createSubjectRepository(renamed.client).update('s1', 2, { name: 'Matemática II' });
    expect(renamed.requests[0]?.url).toBe('https://api.test/v1/subjects/s1');
    expect(await renamed.requests[0]?.json()).toEqual({ name: 'Matemática II' });
  });
});

describe('offering repository (B2)', () => {
  const offeringDto = {
    id: 'k1__s1',
    class_id: 'k1',
    subject_id: 's1',
    course_id: 'c1',
    class_name: '1º Ano',
    subject_name: 'Física',
    ...audit,
  };

  it('offers a subject to a class and returns the deterministic id', async () => {
    const { client, requests } = setup(201, offeringDto);

    expect(
      await createOfferingRepository(client).create({ classId: 'k1', subjectId: 's1' }),
    ).toEqual({ id: 'k1__s1' });
    expect(requests[0]?.url).toBe('https://api.test/v1/subject-offerings');
    expect(await requests[0]?.json()).toEqual({ class_id: 'k1', subject_id: 's1' });
  });

  it('changes only is_active of an offering, with If-Match', async () => {
    const { client, requests } = setup(200, offeringDto);

    await createOfferingRepository(client).update('k1__s1', 5, { isActive: false });

    expect(requests[0]?.url).toBe('https://api.test/v1/subject-offerings/k1__s1');
    expect(requests[0]?.headers.get('If-Match')).toBe('"5"');
    expect(await requests[0]?.json()).toEqual({ is_active: false });
  });

  it('sends nothing for an empty change', async () => {
    const { client, requests } = setup(200, offeringDto);

    await createOfferingRepository(client).update('k1__s1', 5, {});

    expect(requests).toHaveLength(0);
  });

  it('maps teacher_directory to the picker fields', () => {
    const subscribe = jest.mocked(subscribeToCollection);
    let firestoreListener: CollectionListener | undefined;
    subscribe.mockImplementation((path, listener) => {
      expect(path).toBe('teacher_directory');
      firestoreListener = listener;
      return () => undefined;
    });
    const onData = jest.fn();

    createTeacherDirectoryRepository().watchAll({ onData, onError: jest.fn() });
    firestoreListener?.onData(
      [
        {
          id: 'u1',
          fields: {
            name: 'Ana Teste',
            email: 'ana@school.example',
            is_active: true,
            photo_url: null,
            can_substitute: true,
            has_schedule: true,
          },
        },
      ],
      false,
    );

    expect(onData).toHaveBeenCalledWith(
      [
        {
          id: 'u1',
          name: 'Ana Teste',
          email: 'ana@school.example',
          isActive: true,
          hasSchedule: true,
        },
      ],
      false,
    );
  });
});

describe('time slot, semester and calendar repositories (B3)', () => {
  const slotDto = {
    id: 'slot-1',
    name: '1º Período',
    shift: 'MORNING',
    start_time: '07:30',
    end_time: '08:20',
    order: 1,
    ...audit,
  };

  it('creates a time slot with HH:mm times', async () => {
    const { client, requests } = setup(201, slotDto);

    await createTimeSlotRepository(client).create({
      name: ' 1º Período ',
      shift: 'MORNING',
      startTime: '07:30',
      endTime: '08:20',
      order: 1,
    });

    expect(await requests[0]?.json()).toEqual({
      name: '1º Período',
      shift: 'MORNING',
      start_time: '07:30',
      end_time: '08:20',
      order: 1,
    });
  });

  it('follows the new slot when changing the times of one in use (S-22)', async () => {
    const { client, requests } = setup(201, { ...slotDto, id: 'slot-2', start_time: '07:40' });

    const result = await createTimeSlotRepository(client).update('slot-1', 3, {
      startTime: '07:40',
    });

    expect(result).toEqual({ id: 'slot-2' });
    expect(await requests[0]?.json()).toEqual({ start_time: '07:40' });
  });

  it('creates a semester with its deterministic id and patches only the dates', async () => {
    const created = setup(201, {
      id: '2026_2',
      year: 2026,
      semester: 2,
      start_date: '2026-07-27',
      end_date: '2026-12-18',
      ...audit,
    });
    expect(
      await createAcademicTermRepository(created.client).create({
        year: 2026,
        semester: 2,
        startDate: '2026-07-27',
        endDate: '2026-12-18',
      }),
    ).toEqual({ id: '2026_2' });

    const updated = setup(200, {});
    await createAcademicTermRepository(updated.client).update('2026_2', 1, {
      endDate: '2026-12-20',
    });
    expect(updated.requests[0]?.url).toBe('https://api.test/v1/academic-terms/2026_2');
    expect(await updated.requests[0]?.json()).toEqual({ end_date: '2026-12-20' });
  });

  it('reads how many substitutions a calendar save flagged (M-12)', async () => {
    const event = {
      id: 'ev-1',
      type: 'HOLIDAY',
      start_date: '2026-11-20',
      end_date: '2026-11-20',
      description: 'Feriado',
      follows_weekday: null,
      ...audit,
    };
    const created = setup(201, { calendar_event: event, review_flagged_count: 2 });

    expect(
      await createCalendarEventRepository(created.client).create({
        type: 'HOLIDAY',
        startDate: '2026-11-20',
        endDate: '2026-11-20',
        description: ' Feriado ',
        followsWeekday: null,
      }),
    ).toEqual({ id: 'ev-1', reviewFlaggedCount: 2 });
    expect(await created.requests[0]?.json()).toEqual({
      type: 'HOLIDAY',
      start_date: '2026-11-20',
      end_date: '2026-11-20',
      description: 'Feriado',
      follows_weekday: null,
    });
  });

  it('maps calendar documents and drops a Saturday without follows_weekday as null', () => {
    const subscribe = jest.mocked(subscribeToCollection);
    let firestoreListener: CollectionListener | undefined;
    subscribe.mockImplementation((path, listener) => {
      expect(path).toBe('calendar_events');
      firestoreListener = listener;
      return () => undefined;
    });
    const onData = jest.fn();
    const { client } = setup(200, {});

    createCalendarEventRepository(client).watchAll({ onData, onError: jest.fn() });
    firestoreListener?.onData(
      [
        {
          id: 'ev-1',
          fields: {
            type: 'SCHOOL_SATURDAY',
            start_date: '2026-10-24',
            end_date: '2026-10-24',
            description: 'Reposição',
            follows_weekday: 'MONDAY',
            is_active: true,
            version: 1,
          },
        },
      ],
      false,
    );

    expect(onData).toHaveBeenCalledWith(
      [
        {
          id: 'ev-1',
          type: 'SCHOOL_SATURDAY',
          startDate: '2026-10-24',
          endDate: '2026-10-24',
          description: 'Reposição',
          followsWeekday: 'MONDAY',
          isActive: true,
          version: 1,
        },
      ],
      false,
    );
  });
});

describe('teaching schedule repository (B4)', () => {
  const schedule = {
    id: 'l-1',
    teacher_id: 'u-ana',
    subject_offering_id: 'o-1',
    time_slot_id: 'slot-1',
    weekday: 'MONDAY',
    class_id: 'k-1',
    course_id: 'c-1',
    subject_id: 's-1',
    start_time: '07:30',
    end_time: '08:20',
    ...audit,
  };

  it('creates a lesson and returns the review count', async () => {
    const { client, requests } = setup(201, {
      teaching_schedule: schedule,
      review_flagged_count: 2,
    });

    const result = await createTeachingScheduleRepository(client).create({
      teacherId: 'u-ana',
      offeringId: 'o-1',
      timeSlotId: 'slot-1',
      weekday: 'MONDAY',
      validFrom: null,
      validUntil: '2026-12-18',
    });

    expect(result).toEqual({ id: 'l-1', reviewFlaggedCount: 2 });
    expect(requests[0]!.url).toBe('https://api.test/v1/teaching-schedules');
    expect(await requests[0]!.json()).toEqual({
      teacher_id: 'u-ana',
      subject_offering_id: 'o-1',
      time_slot_id: 'slot-1',
      weekday: 'MONDAY',
      valid_from: null,
      valid_until: '2026-12-18',
    });
  });

  it('patches only the given fields with If-Match', async () => {
    const { client, requests } = setup(200, {
      teaching_schedule: schedule,
      review_flagged_count: 0,
    });

    const result = await createTeachingScheduleRepository(client).update('l-1', 2, {
      validUntil: null,
    });

    expect(result).toEqual({ id: 'l-1', reviewFlaggedCount: 0 });
    expect(requests[0]!.method).toBe('PATCH');
    expect(requests[0]!.headers.get('If-Match')).toBe('"2"');
    expect(await requests[0]!.json()).toEqual({ valid_until: null });
  });

  it('keeps conflicts[] on a 409 TEACHING_SCHEDULE_CONFLICT', async () => {
    const conflict = { side: 'CLASS', teacher_name: 'João Teste', weekday: 'MONDAY' };
    const { client } = setup(409, { code: 'TEACHING_SCHEDULE_CONFLICT', conflicts: [conflict] });

    const failure = await createTeachingScheduleRepository(client)
      .create({
        teacherId: 'u-ana',
        offeringId: 'o-1',
        timeSlotId: 'slot-1',
        weekday: 'MONDAY',
        validFrom: null,
        validUntil: null,
      })
      .catch((error: unknown) => error);

    expect(failure).toBeInstanceOf(ApiError);
    expect((failure as ApiError).conflicts).toEqual([conflict]);
  });

  it('reads the impact of deactivating a lesson', async () => {
    const { client, requests } = setup(200, { future_substitutions_count: 4 });

    expect(await createTeachingScheduleRepository(client).deactivationImpact('l-1')).toBe(4);
    expect(requests[0]!.url).toBe('https://api.test/v1/teaching-schedules/l-1/deactivation-impact');
  });
});
