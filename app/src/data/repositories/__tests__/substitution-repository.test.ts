import { createApiClient } from '@/data/api/client';
import { ApiError } from '@/domain/errors';
import {
  getDocumentOnce,
  getLatestFromServer,
  subscribeToDocument,
  subscribeToQuery,
  type DocumentListener,
} from '@/firebase';

import { NO_FILTERS } from '@/domain/policies/substitution-filters';

import { createSubstitutionRepository } from '../substitution-repository';

jest.mock('@/firebase', () => ({
  subscribeToDocument: jest.fn(),
  subscribeToQuery: jest.fn(),
  getDocumentOnce: jest.fn(),
  getLatestFromServer: jest.fn(),
}));

const timestamp = (iso: string) => ({ toDate: () => new Date(iso) });

const document = {
  requester_id: 'u-ana',
  requester_name: 'Ana Teste',
  substitute_teacher_id: null,
  substitute_teacher_name: null,
  created_by_id: 'u-ana',
  created_by_name: 'Ana Teste',
  updated_by_id: 'u-ana',
  subject_offering_id: 'k-2a__s-mat',
  course_id: 'c-alfa',
  course_name: 'Curso Técnico Alfa',
  course_acronym: 'ALFA',
  class_id: 'k-2a',
  class_name: '2º Ano Alfa',
  class_year: 2026,
  class_semester: null,
  subject_id: 's-mat',
  subject_name: 'Matemática II',
  substitution_date: '2026-10-14',
  time_slots: [
    {
      time_slot_id: 's3',
      name: '3º',
      shift: 'MORNING',
      start_time: '09:10',
      end_time: '10:00',
      order: 3,
    },
    {
      time_slot_id: 's2',
      name: '2º',
      shift: 'MORNING',
      start_time: '08:20',
      end_time: '09:10',
      order: 2,
    },
  ],
  time_slot_ids: ['s3', 's2'],
  start_time: '08:20',
  end_time: '10:00',
  substitution_type: 'ACTIVITY_APPLICATION',
  status: 'PENDING_SUBSTITUTE',
  has_activity_declaration: true,
  activity_declared_by_id: 'u-ana',
  activity_declared_at: timestamp('2026-10-13T10:58:00Z'),
  class_swap: null,
  participant_ids: ['u-ana'],
  week_starts: ['2026-10-12'],
  version: 1,
  review_required: false,
  dependents: [],
  origin: 'APP',
  created_at: timestamp('2026-10-13T10:58:00Z'),
  updated_at: timestamp('2026-10-13T10:58:00Z'),
  reopened_at: null,
  reopened_by_id: null,
  reopened_by_name: null,
  cancelled_at: null,
  cancelled_by_id: null,
  cancelled_by_name: null,
  cancellation_reason: null,
  cancellation_reason_code: null,
};

describe('substitution repository reads (SUB-02)', () => {
  const repository = () =>
    createSubstitutionRepository(
      createApiClient({
        baseUrl: 'https://api.test',
        appVersion: '0',
        getIdToken: async () => 't',
      }),
    );

  it('maps the live document with the slots by start time', () => {
    let firestore: DocumentListener | undefined;
    jest.mocked(subscribeToDocument).mockImplementation((path, listener) => {
      expect(path).toBe('substitutions/sub-1');
      firestore = listener;
      return () => undefined;
    });
    const onData = jest.fn();

    repository().watch('sub-1', { onData, onError: jest.fn() });
    firestore?.onData(document);

    expect(onData).toHaveBeenCalledWith(
      expect.objectContaining({
        id: 'sub-1',
        status: 'PENDING_SUBSTITUTE',
        type: 'ACTIVITY_APPLICATION',
        substituteId: null,
        participantIds: ['u-ana'],
        createdAt: new Date('2026-10-13T10:58:00Z'),
        timeSlots: [
          expect.objectContaining({ id: 's2', shift: 'MORNING' }),
          expect.objectContaining({ id: 's3' }),
        ],
      }),
    );
  });

  it('maps the swap side of a CLASS_SWAP, with its slots by start time (M5)', () => {
    let firestore: DocumentListener | undefined;
    jest.mocked(subscribeToDocument).mockImplementation((_path, listener) => {
      firestore = listener;
      return () => undefined;
    });
    const onData = jest.fn();
    const slot = (id: string, start: string, end: string) => ({
      time_slot_id: id,
      name: id,
      shift: 'MORNING',
      start_time: start,
      end_time: end,
      order: 1,
    });

    repository().watch('sub-1', { onData, onError: jest.fn() });
    firestore?.onData({
      ...document,
      substitution_type: 'CLASS_SWAP',
      class_swap: {
        swap_teacher_id: 'u-bia',
        swap_teacher_name: 'Bia Teste',
        swap_subject_offering_id: 'k-2a__s-fis',
        swap_course_id: 'c-alfa',
        swap_course_name: 'Curso Técnico Alfa',
        swap_class_id: 'k-2a',
        swap_class_name: '2º Ano Alfa',
        swap_class_year: 2026,
        swap_subject_id: 's-fis',
        swap_subject_name: 'Física I',
        swap_date: '2026-10-16',
        swap_time_slots: [slot('s5', '11:10', '12:00'), slot('s4', '10:20', '11:10')],
        swap_start_time: '10:20',
        swap_end_time: '12:00',
        created_at: timestamp('2026-10-13T10:58:00Z'),
        updated_at: timestamp('2026-10-13T10:58:00Z'),
      },
    });
    firestore?.onData(document);

    expect(onData.mock.calls.map(([s]) => s.classSwap)).toEqual([
      {
        offeringId: 'k-2a__s-fis',
        subjectId: 's-fis',
        subjectName: 'Física I',
        date: '2026-10-16',
        timeSlots: [
          expect.objectContaining({ id: 's4', startTime: '10:20' }),
          expect.objectContaining({ id: 's5' }),
        ],
      },
      null,
    ]);
  });

  it('maps the dependents of a swap with C-13 (P41 (a)), ignoring the fields out of the contract', () => {
    let firestore: DocumentListener | undefined;
    jest.mocked(subscribeToDocument).mockImplementation((_path, listener) => {
      firestore = listener;
      return () => undefined;
    });
    const onData = jest.fn();

    repository().watch('sub-1', { onData, onError: jest.fn() });
    firestore?.onData({
      ...document,
      dependents: [
        {
          substitution_id: 'sub-2',
          teacher_name: 'Bia Teste',
          teacher_id: 'u-bia',
          side: 'MAIN',
          requester_id: 'u-hen',
          requester_name: 'Henrique Teste',
          substitute_id: 'u-bia',
          substitute_name: 'Bia Teste',
          substitution_date: '2026-10-16',
          start_time: '10:20',
          end_time: '11:10',
          class_name: '3º Ano Beta',
          status: 'CONFIRMED',
        },
        {
          substitution_id: 'sub-3',
          teacher_name: 'Cris Teste',
          requester_id: 'u-cris',
          requester_name: 'Cris Teste',
          substitute_id: null,
          substitute_name: null,
          substitution_date: '2026-10-16',
          start_time: '10:20',
          end_time: '11:10',
          class_name: '1º Ano Beta',
          status: 'CANCELLED',
        },
      ],
    });
    firestore?.onData(document);

    expect(onData.mock.calls.map(([s]) => s.dependents)).toEqual([
      [
        {
          substitutionId: 'sub-2',
          teacherName: 'Bia Teste',
          date: '2026-10-16',
          startTime: '10:20',
          endTime: '11:10',
          className: '3º Ano Beta',
          requesterId: 'u-hen',
          requesterName: 'Henrique Teste',
          substituteId: 'u-bia',
          substituteName: 'Bia Teste',
          status: 'CONFIRMED',
        },
      ],
      [],
    ]);
  });

  it('maps the review mark of B4, absent in older documents (M-12)', () => {
    let firestore: DocumentListener | undefined;
    jest.mocked(subscribeToDocument).mockImplementation((_path, listener) => {
      firestore = listener;
      return () => undefined;
    });
    const onData = jest.fn();
    const { review_required: _gone, ...older } = document;

    repository().watch('sub-1', { onData, onError: jest.fn() });
    firestore?.onData({ ...document, review_required: true, review_reason_code: 'NON_SCHOOL_DAY' });
    firestore?.onData(older);

    expect(onData.mock.calls.map(([s]) => [s.reviewRequired, s.reviewReasonCode])).toEqual([
      [true, 'NON_SCHOOL_DAY'],
      [false, null],
    ]);
  });

  it('maps the origin of an imported record, and reads any other or none as the app (P19)', () => {
    let firestore: DocumentListener | undefined;
    jest.mocked(subscribeToDocument).mockImplementation((_path, listener) => {
      firestore = listener;
      return () => undefined;
    });
    const onData = jest.fn();

    repository().watch('sub-1', { onData, onError: jest.fn() });
    firestore?.onData({ ...document, origin: 'IMPORT' });
    firestore?.onData({ ...document, origin: 'SOMETHING_NEW' });
    firestore?.onData(document);

    expect(onData.mock.calls.map(([s]) => s.origin)).toEqual(['IMPORT', 'APP', 'APP']);
  });

  it('reads a malformed leave as none, so the lesson stays in the week (V-04)', () => {
    let firestore: DocumentListener | undefined;
    jest.mocked(subscribeToDocument).mockImplementation((_path, listener) => {
      firestore = listener;
      return () => undefined;
    });
    const onData = jest.fn();

    repository().watch('sub-1', { onData, onError: jest.fn() });
    firestore?.onData({ ...document, leave: { id: 7 } });

    expect(onData).toHaveBeenCalledWith(expect.objectContaining({ leave: null }));
  });

  it('maps the automatic cancellation of B5: no reason, the code (M-13)', () => {
    let firestore: DocumentListener | undefined;
    jest.mocked(subscribeToDocument).mockImplementation((_path, listener) => {
      firestore = listener;
      return () => undefined;
    });
    const onData = jest.fn();

    repository().watch('sub-1', { onData, onError: jest.fn() });
    firestore?.onData({
      ...document,
      status: 'CANCELLED',
      cancelled_at: timestamp('2026-10-13T19:20:00Z'),
      cancellation_reason: null,
      cancellation_reason_code: 'REQUESTER_DEACTIVATED',
    });

    expect(onData).toHaveBeenCalledWith(
      expect.objectContaining({
        status: 'CANCELLED',
        cancellationReason: null,
        cancellationReasonCode: 'REQUESTER_DEACTIVATED',
        cancelledByName: null,
      }),
    );
  });

  it('reads a missing or malformed document as not found', () => {
    let firestore: DocumentListener | undefined;
    jest.mocked(subscribeToDocument).mockImplementation((_path, listener) => {
      firestore = listener;
      return () => undefined;
    });
    const onData = jest.fn();

    repository().watch('sub-1', { onData, onError: jest.fn() });
    firestore?.onData(null);
    firestore?.onData({ ...document, status: 'UNKNOWN' });

    expect(onData.mock.calls).toEqual([[null], [null]]);
  });

  it('never builds a path from an id with a slash (ARQ-07)', async () => {
    const onData = jest.fn();
    jest.mocked(subscribeToDocument).mockClear();

    repository().watch('a/b', { onData, onError: jest.fn() });

    expect(onData).toHaveBeenCalledWith(null);
    expect(subscribeToDocument).not.toHaveBeenCalled();
    expect(await repository().justification('../x')).toBeNull();
  });

  it('gets the justification from private/details (M-02)', async () => {
    jest.mocked(getDocumentOnce).mockResolvedValue({
      justification: 'Formação.',
      reader_ids: ['u-ana'],
    });

    expect(await repository().justification('sub-1')).toBe('Formação.');
    expect(getDocumentOnce).toHaveBeenCalledWith('substitutions/sub-1/private/details');
  });

  const release = (overrides: Record<string, unknown> = {}) => ({
    id: 'r1',
    fields: {
      kind: 'WITHDRAWN',
      teacher_id: 'u-bia',
      teacher_name: 'Bia Teste',
      reason: 'Banca no mesmo horário.',
      released_at: timestamp('2026-10-13T12:00:00Z'),
      acted_by_id: null,
      acted_by_name: null,
      reader_ids: ['u-ana', 'u-bia'],
      ...overrides,
    },
  });

  it('asks the server for the newest release with the teacher in reader_ids (P35, R2-ARQ-05)', async () => {
    jest.mocked(getLatestFromServer).mockResolvedValue(release());

    expect(await repository().lastRelease('sub-1', 'u-ana')).toEqual({
      kind: 'WITHDRAWN',
      teacherId: 'u-bia',
      teacherName: 'Bia Teste',
      reason: 'Banca no mesmo horário.',
      releasedAt: new Date('2026-10-13T12:00:00Z'),
      actedByName: null,
    });
    expect(getLatestFromServer).toHaveBeenCalledWith(
      'substitutions/sub-1/releases',
      [{ field: 'reader_ids', op: 'array-contains', value: 'u-ana' }],
      'released_at',
    );
  });

  it('asks without the filter for an ADMIN; none, or a malformed one, is null', async () => {
    jest.mocked(getLatestFromServer).mockResolvedValueOnce(null);
    expect(await repository().lastRelease('sub-1', null)).toBeNull();
    expect(getLatestFromServer).toHaveBeenLastCalledWith(
      'substitutions/sub-1/releases',
      [],
      'released_at',
    );

    jest.mocked(getLatestFromServer).mockResolvedValueOnce(release({ kind: 'OTHER' }));
    expect(await repository().lastRelease('sub-1', null)).toBeNull();
    expect(await repository().lastRelease('../x', null)).toBeNull();
  });
});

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
  return { repository: createSubstitutionRepository(client), requests };
}

const input = {
  requesterId: null,
  offeringId: 'k-2a__s-mat',
  date: '2026-10-14',
  timeSlotIds: ['s2', 's3'],
  justification: '  Formação fora do campus.  ',
};

describe('search (the history, M6 B1)', () => {
  const summary = {
    id: 'sub-9',
    requester_id: 'u-ana',
    requester_name: 'Ana Teste',
    substitute_teacher_id: null,
    substitute_teacher_name: null,
    substitution_date: '2026-10-05',
    start_time: '07:30',
    end_time: '08:20',
    time_slots: [
      {
        time_slot_id: 's1',
        name: '1º',
        shift: 'MORNING',
        start_time: '07:30',
        end_time: '08:20',
        order: 1,
      },
    ],
    status: 'CANCELLED',
    substitution_type: 'ACTIVITY_APPLICATION',
    review_required: false,
    version: 3,
  };

  it('sends every filter in the query, the statuses repeated, and maps the page', async () => {
    const { repository, requests } = setup(200, { items: [summary], next_cursor: 'c-2' });

    const page = await repository.search(
      {
        ...NO_FILTERS,
        dateFrom: '2026-09-13',
        dateTo: '2026-10-13',
        teacherId: 'u-ana',
        courseId: 'c-alfa',
        classId: 'k-2a',
        subjectId: 's-mat',
        statuses: ['CONFIRMED', 'CANCELLED'],
        type: 'CLASS_SWAP',
        reviewOnly: true,
        overdueOnly: true,
      },
      'c-1',
    );

    const url = new URL(requests[0]!.url);
    expect(url.pathname).toBe('/v1/substitutions');
    expect(Object.fromEntries(url.searchParams)).toEqual({
      date_from: '2026-09-13',
      date_to: '2026-10-13',
      teacher_id: 'u-ana',
      course_id: 'c-alfa',
      class_id: 'k-2a',
      subject_id: 's-mat',
      status: 'CANCELLED',
      substitution_type: 'CLASS_SWAP',
      overdue: 'true',
      review_required: 'true',
      cursor: 'c-1',
      limit: '20',
      group_leaves: 'true',
    });
    expect(url.searchParams.getAll('status')).toEqual(['CONFIRMED', 'CANCELLED']);
    expect(page).toEqual({
      items: [
        {
          id: 'sub-9',
          requesterId: 'u-ana',
          requesterName: 'Ana Teste',
          substituteId: null,
          substituteName: null,
          date: '2026-10-05',
          timeSlots: [
            {
              id: 's1',
              name: '1º',
              shift: 'MORNING',
              startTime: '07:30',
              endTime: '08:20',
              order: 1,
            },
          ],
          status: 'CANCELLED',
          type: 'ACTIVITY_APPLICATION',
          reviewRequired: false,
          leave: null,
        },
      ],
      nextCursor: 'c-2',
    });
  });

  it('maps the leave of a lesson with the counts of the whole leave (D8, C-34)', async () => {
    const { repository } = setup(200, {
      items: [
        {
          ...summary,
          leave: {
            id: 'lv-1',
            start_date: '2026-11-02',
            end_date: '2026-11-07',
            lesson_count: 7,
            status_counts: {
              pending_substitute: 0,
              waiting_confirmation: 0,
              confirmed: 0,
              completed: 6,
              cancelled: 1,
            },
          },
        },
      ],
      next_cursor: null,
    });

    const page = await repository.search(NO_FILTERS, null);

    expect(page.items[0]!.leave).toEqual({
      id: 'lv-1',
      startDate: '2026-11-02',
      endDate: '2026-11-07',
      lessonCount: 7,
      statusCounts: {
        PENDING_SUBSTITUTE: 0,
        WAITING_CONFIRMATION: 0,
        CONFIRMED: 0,
        COMPLETED: 6,
        CANCELLED: 1,
      },
    });
  });

  it('leaves out what is not filtered, and ends on a null cursor (C-17)', async () => {
    const { repository, requests } = setup(200, { items: [], next_cursor: null });

    expect(await repository.search(NO_FILTERS, null)).toEqual({ items: [], nextCursor: null });
    expect(requests[0]!.url).toBe('https://api.test/v1/substitutions?limit=20&group_leaves=true');
  });
});

describe('substitution repository', () => {
  it('reads the occurrences of a teacher in a date range (M-08)', async () => {
    const { repository, requests } = setup(200, {
      items: [
        {
          date: '2026-10-14',
          subject_offering_id: 'k-2a__s-mat',
          subject_name: 'Matemática II',
          class_id: 'k-2a',
          class_name: '2º Ano Alfa',
          course_id: 'c-alfa',
          course_name: 'Curso Técnico Alfa',
          time_slots: [
            {
              time_slot_id: 's2',
              name: '2º',
              shift: 'MORNING',
              start_time: '08:20',
              end_time: '09:10',
              order: 2,
            },
          ],
        },
      ],
    });

    const items = await repository.occurrences('u-ana', '2026-10-14', '2026-11-10');

    expect(requests[0]?.url).toBe(
      'https://api.test/v1/teachers/u-ana/schedule-occurrences?date_from=2026-10-14&date_to=2026-11-10',
    );
    expect(items).toEqual([
      {
        date: '2026-10-14',
        offeringId: 'k-2a__s-mat',
        subjectName: 'Matemática II',
        classId: 'k-2a',
        className: '2º Ano Alfa',
        courseId: 'c-alfa',
        courseName: 'Curso Técnico Alfa',
        timeSlots: [
          {
            id: 's2',
            name: '2º',
            shift: 'MORNING',
            startTime: '08:20',
            endTime: '09:10',
            order: 2,
          },
        ],
      },
    ]);
  });

  it('creates an activity application without substitute, with the declaration and the key', async () => {
    const { repository, requests } = setup(201, { id: 'sub-1' });

    const result = await repository.create(input, 'key-1');

    expect(result).toEqual({ id: 'sub-1' });
    const request = requests[0]!;
    expect(request.method).toBe('POST');
    expect(request.url).toBe('https://api.test/v1/substitutions');
    expect(request.headers.get('Idempotency-Key')).toBe('key-1');
    expect(await request.json()).toEqual({
      subject_offering_id: 'k-2a__s-mat',
      substitution_date: '2026-10-14',
      time_slot_ids: ['s2', 's3'],
      justification: 'Formação fora do campus.',
      substitution_type: 'ACTIVITY_APPLICATION',
      has_activity_declaration: true,
    });
  });

  const swapSide = {
    teacherId: 'u-bia',
    offeringId: 'k-2a__s-fis',
    date: '2026-10-16',
    timeSlotIds: ['s4'],
  };
  const swapBody = {
    swap_teacher_id: 'u-bia',
    swap_subject_offering_id: 'k-2a__s-fis',
    swap_date: '2026-10-16',
    swap_time_slot_ids: ['s4'],
  };

  it('creates a class swap with its side and no declaration nor substitute (M5, ARQ-16)', async () => {
    const { repository, requests } = setup(201, { id: 'sub-1' });

    await repository.create({ ...input, substituteId: 'u-cris', classSwap: swapSide }, 'key-1');

    expect(await requests[0]!.json()).toEqual({
      subject_offering_id: 'k-2a__s-mat',
      substitution_date: '2026-10-14',
      time_slot_ids: ['s2', 's3'],
      justification: 'Formação fora do campus.',
      substitution_type: 'CLASS_SWAP',
      has_activity_declaration: false,
      class_swap: swapBody,
    });
  });

  it('asks for the swap teachers, their lessons in the class, and checks the swap side (M5)', async () => {
    const { repository, requests } = setup(200, { items: [], conflicts: [] });
    const check = {
      requesterId: null,
      offeringId: 'k-2a__s-mat',
      date: '2026-10-14',
      timeSlotIds: ['s2'],
    };

    await repository.candidates(check, 'SWAP');
    await repository.occurrences('u-bia', '2026-10-14', '2026-11-10', 'k-2a');
    await repository.validate({ ...check, classSwap: swapSide });

    expect((await requests[0]!.json()).mode).toBe('SWAP');
    expect(new URL(requests[1]!.url).searchParams.get('class_id')).toBe('k-2a');
    expect((await requests[2]!.json()).class_swap).toEqual(swapBody);
  });

  it('sends the requester only when an ADMIN registers on behalf of a teacher (§19)', async () => {
    const { repository, requests } = setup(201, { id: 'sub-2' });

    await repository.create({ ...input, requesterId: 'u-bia' }, 'key-2');

    expect(await requests[0]?.json()).toMatchObject({ requester_id: 'u-bia' });
  });

  it('sends the substitute when one is chosen (M4)', async () => {
    const { repository, requests } = setup(201, { id: 'sub-3' });

    await repository.create({ ...input, substituteId: 'u-bia' }, 'key-3');

    expect(await requests[0]?.json()).toMatchObject({ substitute_teacher_id: 'u-bia' });
  });

  it('asks for the candidates of the lesson and maps them (C-09)', async () => {
    const conflict = { code: 'SUBSTITUTE_SCHEDULE_CONFLICT', side: 'MAIN', start_time: '08:20' };
    const { repository, requests } = setup(200, {
      items: [
        { teacher_id: 'u-bia', name: 'Bia', email: 'bia@school.example', available: true },
        {
          teacher_id: 'u-cris',
          name: 'Cris',
          email: 'cris@school.example',
          photo_url: 'https://photo.test/c.jpg',
          available: false,
          reason_code: 'SUBSTITUTE_SCHEDULE_CONFLICT',
          conflict,
        },
      ],
    });

    const result = await repository.candidates({ ...input, requesterId: 'u-ana' });

    expect(requests[0]?.url).toBe('https://api.test/v1/substitutions/candidates');
    expect(await requests[0]?.json()).toEqual({
      mode: 'SUBSTITUTE',
      requester_id: 'u-ana',
      subject_offering_id: 'k-2a__s-mat',
      date: '2026-10-14',
      time_slot_ids: ['s2', 's3'],
    });
    expect(result).toEqual([
      {
        id: 'u-bia',
        name: 'Bia',
        email: 'bia@school.example',
        photoUrl: null,
        available: true,
        conflict: null,
      },
      {
        id: 'u-cris',
        name: 'Cris',
        email: 'cris@school.example',
        photoUrl: 'https://photo.test/c.jpg',
        available: false,
        conflict,
      },
    ]);
  });

  it('validates the draft without writing and maps the outcome', async () => {
    const conflict = { code: 'CLASS_SCHEDULE_CONFLICT', side: 'MAIN' };
    const { repository, requests } = setup(200, {
      valid: false,
      conflicts: [conflict],
      field_errors: [{ field: 'substitution_date', code: 'DATE_IN_PAST', message: 'x' }],
      requires_reconfirmation: false,
    });

    const result = await repository.validate({ ...input, substituteId: null });

    expect(requests[0]?.url).toBe('https://api.test/v1/substitutions/validate');
    expect(await requests[0]?.json()).toEqual({
      subject_offering_id: 'k-2a__s-mat',
      substitution_date: '2026-10-14',
      time_slot_ids: ['s2', 's3'],
      substitute_teacher_id: null,
    });
    expect(result).toEqual({
      conflicts: [conflict],
      fieldErrors: [{ field: 'substitution_date', code: 'DATE_IN_PAST' }],
    });
  });

  it('cancels with the trimmed reason and If-Match (§38)', async () => {
    const { repository, requests } = setup(200, {
      substitution: {},
      requires_reconfirmation: false,
    });

    await repository.cancel('sub-1', 3, '  Aula remarcada. ');

    const request = requests[0]!;
    expect(request.url).toBe('https://api.test/v1/substitutions/sub-1/cancel');
    expect(request.headers.get('If-Match')).toBe('"3"');
    expect(await request.json()).toEqual({ cancellation_reason: 'Aula remarcada.' });
  });

  it('reopens with If-Match and reports a dropped substitute (M-04, P38)', async () => {
    const { repository, requests } = setup(200, {
      substitution: {},
      requires_reconfirmation: false,
      substitute_dropped: true,
    });

    expect(await repository.reopen('sub-1', 4)).toEqual({ substituteDropped: true });
    expect(requests[0]?.url).toBe('https://api.test/v1/substitutions/sub-1/reopen');
    expect(requests[0]?.headers.get('If-Match')).toBe('"4"');
  });

  it('patches only the changed fields, with the declaration and If-Match', async () => {
    const { repository, requests } = setup(200, {
      substitution: {},
      requires_reconfirmation: true,
    });

    const result = await repository.update('sub-1', 5, {
      date: '2026-10-21',
      justification: ' Nova. ',
    });

    const request = requests[0]!;
    expect(request.method).toBe('PATCH');
    expect(request.url).toBe('https://api.test/v1/substitutions/sub-1');
    expect(request.headers.get('If-Match')).toBe('"5"');
    expect(request.headers.get('Content-Type')).toBe('application/merge-patch+json');
    expect(await request.json()).toEqual({
      substitution_date: '2026-10-21',
      justification: 'Nova.',
      has_activity_declaration: true,
    });
    expect(result).toEqual({ requiresReconfirmation: true });
  });

  it('patches a new substitute, or null to remove the current one (§87)', async () => {
    const { repository, requests } = setup(200, {
      substitution: {},
      requires_reconfirmation: false,
    });

    await repository.update('sub-1', 5, { substituteId: 'u-bia' });
    await repository.update('sub-1', 6, { substituteId: null });

    expect(await requests[0]?.json()).toEqual({
      substitute_teacher_id: 'u-bia',
      has_activity_declaration: true,
    });
    expect(await requests[1]?.json()).toEqual({
      substitute_teacher_id: null,
      has_activity_declaration: true,
    });
  });

  it('sets the substitute with PUT, the declaration and If-Match', async () => {
    const { repository, requests } = setup(200, {
      substitution: {},
      requires_reconfirmation: false,
    });

    await repository.changeSubstitute('sub-1', 7, 'u-bia');

    const request = requests[0]!;
    expect(request.method).toBe('PUT');
    expect(request.url).toBe('https://api.test/v1/substitutions/sub-1/substitute');
    expect(request.headers.get('If-Match')).toBe('"7"');
    expect(await request.json()).toEqual({
      substitute_teacher_id: 'u-bia',
      has_activity_declaration: true,
    });
  });

  it('answers with If-Match: accept without a body, decline and withdraw with the trimmed reason', async () => {
    const { repository, requests } = setup(200, {
      substitution: {},
      requires_reconfirmation: false,
    });

    await repository.accept('sub-1', 2);
    await repository.decline('sub-1', 3, '  Banca no mesmo horário. ');
    await repository.withdraw('sub-1', 4, ' Conselho de classe. ');

    expect(requests.map((request) => request.url)).toEqual([
      'https://api.test/v1/substitutions/sub-1/accept',
      'https://api.test/v1/substitutions/sub-1/decline',
      'https://api.test/v1/substitutions/sub-1/withdraw',
    ]);
    expect(requests.map((request) => request.headers.get('If-Match'))).toEqual([
      '"2"',
      '"3"',
      '"4"',
    ]);
    expect(await requests[1]?.json()).toEqual({ decline_reason: 'Banca no mesmo horário.' });
    expect(await requests[2]?.json()).toEqual({ reason: 'Conselho de classe.' });
  });

  it('throws the Problem with its conflicts', async () => {
    const { repository } = setup(409, {
      type: 'urn:subdoc:problem:schedule-conflict',
      title: 'Conflito',
      status: 409,
      code: 'SCHEDULE_CONFLICT',
      conflicts: [{ code: 'CLASS_SCHEDULE_CONFLICT', side: 'MAIN', message: 'x' }],
    });

    const error = await repository.create(input, 'key-3').catch((caught: unknown) => caught);

    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).conflicts).toHaveLength(1);
  });
});

describe('watchWeek', () => {
  it('listens by week_starts and the open statuses, mapping the documents and skipping bad ones', () => {
    const listener = { onData: jest.fn(), onError: jest.fn() };
    jest.mocked(subscribeToQuery).mockImplementation((_path, _filters, l) => {
      l.onData(
        [
          { id: 'ok', fields: document },
          { id: 'bad', fields: { status: 'CONFIRMED' } },
        ],
        true,
      );
      return () => undefined;
    });
    const repository = createSubstitutionRepository(
      createApiClient({
        baseUrl: 'https://api.test',
        appVersion: '0',
        getIdToken: async () => 't',
      }),
    );

    repository.watchWeek('2026-10-12', listener);

    expect(subscribeToQuery).toHaveBeenCalledWith(
      'substitutions',
      [
        { field: 'week_starts', op: 'array-contains', value: '2026-10-12' },
        {
          field: 'status',
          op: 'in',
          value: ['PENDING_SUBSTITUTE', 'WAITING_CONFIRMATION', 'CONFIRMED', 'COMPLETED'],
        },
      ],
      expect.anything(),
    );
    expect(listener.onData).toHaveBeenCalledWith([expect.objectContaining({ id: 'ok' })], true);
  });
});

describe('the strips of every week (M6-6)', () => {
  it('listen with equalities only: no composite index, and the rules let any user read', () => {
    jest.mocked(subscribeToQuery).mockImplementation((_path, _filters, l) => {
      l.onData([{ id: 'ok', fields: document }], false);
      return () => undefined;
    });
    const repository = createSubstitutionRepository(
      createApiClient({
        baseUrl: 'https://api.test',
        appVersion: '0',
        getIdToken: async () => 't',
      }),
    );
    const awaiting = { onData: jest.fn(), onError: jest.fn() };
    const toReview = { onData: jest.fn(), onError: jest.fn() };

    repository.watchAwaiting('u-bia', awaiting);
    repository.watchToReview('u-ana', toReview);

    expect(subscribeToQuery).toHaveBeenCalledWith(
      'substitutions',
      [
        { field: 'substitute_teacher_id', op: '==', value: 'u-bia' },
        { field: 'status', op: '==', value: 'WAITING_CONFIRMATION' },
      ],
      expect.anything(),
    );
    expect(subscribeToQuery).toHaveBeenCalledWith(
      'substitutions',
      [
        { field: 'requester_id', op: '==', value: 'u-ana' },
        { field: 'review_required', op: '==', value: true },
      ],
      expect.anything(),
    );
    expect(awaiting.onData).toHaveBeenCalledWith([expect.objectContaining({ id: 'ok' })], false);
    expect(toReview.onData).toHaveBeenCalledWith([expect.objectContaining({ id: 'ok' })], false);
  });
});
