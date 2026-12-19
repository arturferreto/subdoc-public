import type { ImportRowsPage } from '@/data/repositories/import-repository';
import type { SaveResult } from '@/data/repositories/academic-repository';
import type { Dashboard, DashboardPending } from '@/domain/models/dashboard';
import type { DashboardQuery } from '@/data/repositories/dashboard-repository';
import type { LiveListListener } from '@/data/repositories/live-list';
import type { NotificationPageListener } from '@/data/repositories/notification-repository';
import type {
  AcademicTerm,
  CalendarEvent,
  CatalogItem,
  Course,
  DirectoryTeacher,
  SchoolClass,
  Subject,
  SubjectOffering,
  TeachingSchedule,
  TimeSlot,
} from '@/domain/models/academic';
import type {
  SubstitutionListener,
  WeekListener,
} from '@/data/repositories/substitution-repository';
import type { Achievements } from '@/domain/models/achievement';
import type { LeaveCreated, LeaveLessonResult, LeavePeriod, NewLeave } from '@/domain/models/leave';
import type { AppNotification } from '@/domain/models/notification';
import type {
  Candidate,
  DraftValidation,
  HistoryPage,
  Release,
  ScheduleOccurrence,
  Substitution,
} from '@/domain/models/substitution';

export function makeCourse(overrides: Partial<Course> = {}): Course {
  return {
    id: 'c-inf',
    name: 'Curso Técnico Alfa',
    acronym: 'ALFA',
    isActive: true,
    version: 1,
    ...overrides,
  };
}

export function makeClass(overrides: Partial<SchoolClass> = {}): SchoolClass {
  return {
    id: 'k-1a',
    courseId: 'c-inf',
    courseName: 'Curso Técnico Alfa',
    name: '1º Ano Alfa',
    year: 2026,
    semester: null,
    isActive: true,
    version: 1,
    ...overrides,
  };
}

export function makeSubject(overrides: Partial<Subject> = {}): Subject {
  return { id: 's-mat', name: 'Matemática I', isActive: true, version: 1, ...overrides };
}

export function makeOffering(overrides: Partial<SubjectOffering> = {}): SubjectOffering {
  return {
    id: 'k-1a__s-mat',
    classId: 'k-1a',
    subjectId: 's-mat',
    courseId: 'c-inf',
    className: '1º Ano Alfa',
    subjectName: 'Matemática I',
    isActive: true,
    version: 1,
    ...overrides,
  };
}

export function makeTeacher(overrides: Partial<DirectoryTeacher> = {}): DirectoryTeacher {
  return {
    id: 'u-ana',
    name: 'Ana Teste',
    email: 'ana@school.example',
    isActive: true,
    hasSchedule: true,
    ...overrides,
  };
}

export function emptyAcademicRepositories() {
  return {
    courses: fakeCatalogRepository<Course>().repository,
    classes: fakeCatalogRepository<SchoolClass>().repository,
    subjects: fakeCatalogRepository<Subject>().repository,
    offerings: fakeCatalogRepository<SubjectOffering>().repository,
    teacherDirectory: fakeCatalogRepository<DirectoryTeacher & CatalogItem>().repository,
    timeSlots: fakeCatalogRepository<TimeSlot>().repository,
    academicTerms: fakeCatalogRepository<AcademicTerm>().repository,
    calendarEvents: fakeCatalogRepository<CalendarEvent>().repository,
    teachingSchedules: fakeCatalogRepository<TeachingSchedule>().repository,
    substitutions: fakeSubstitutionRepository(),
    notifications: fakeNotificationRepository(),
    exports: {
      count: jest.fn(async (): Promise<number> => 0),
      csv: jest.fn(async () => ({ fileName: 'substituicoes.csv', content: '' })),
    },
    dashboard: fakeDashboardRepository(),
    imports: {
      start: jest.fn(),
      get: jest.fn(),
      rows: jest.fn(async (): Promise<ImportRowsPage> => ({ items: [], nextCursor: null })),
      confirm: jest.fn(),
      template: jest.fn(async () => ({ fileName: 'modelo.csv', content: '' })),
    },
    achievements: fakeAchievementRepository(),
    leaves: fakeLeaveRepository(),
  };
}

export function fakeSubstitutionRepository(
  occurrences: ScheduleOccurrence[] = [],
  substitution: Substitution | null = null,
  release: Release | null = null,
) {
  return {
    occurrences: jest.fn(async (): Promise<ScheduleOccurrence[]> => occurrences),
    create: jest.fn(async (): Promise<{ id: string }> => ({ id: 'sub-new' })),
    watch: jest.fn((_id: string, listener: SubstitutionListener) => {
      listener.onData(substitution);
      return () => undefined;
    }),
    watchWeek: jest.fn((_monday: string, listener: WeekListener) => {
      listener.onData(substitution ? [substitution] : [], false);
      return () => undefined;
    }),
    watchAwaiting: jest.fn((_teacherId: string, listener: WeekListener) => {
      listener.onData([], false);
      return () => undefined;
    }),
    watchToReview: jest.fn((_teacherId: string, listener: WeekListener) => {
      listener.onData([], false);
      return () => undefined;
    }),
    watchLeave: jest.fn((_leaveId: string, listener: WeekListener) => {
      listener.onData([], false);
      return () => undefined;
    }),
    search: jest.fn(async (): Promise<HistoryPage> => ({ items: [], nextCursor: null })),
    candidates: jest.fn(async (): Promise<Candidate[]> => []),
    validate: jest.fn(async (): Promise<DraftValidation> => ({ conflicts: [], fieldErrors: [] })),
    justification: jest.fn(async (): Promise<string | null> => 'Formação fora do campus.'),
    cancel: jest.fn(async (): Promise<void> => undefined),
    reopen: jest.fn(async () => ({ substituteDropped: false })),
    update: jest.fn(async () => ({ requiresReconfirmation: false })),
    changeSubstitute: jest.fn(async (): Promise<void> => undefined),
    accept: jest.fn(async (): Promise<void> => undefined),
    volunteer: jest.fn(async (): Promise<void> => undefined),
    decline: jest.fn(async (): Promise<void> => undefined),
    withdraw: jest.fn(async (): Promise<void> => undefined),
    lastRelease: jest.fn(async (): Promise<Release | null> => release),
  };
}

export function makeSubstitution(overrides: Partial<Substitution> = {}): Substitution {
  return {
    id: 'sub-1',
    version: 1,
    status: 'PENDING_SUBSTITUTE',
    type: 'ACTIVITY_APPLICATION',
    requesterId: 'u-ana',
    requesterName: 'Ana Teste',
    substituteId: null,
    substituteName: null,
    createdById: 'u-ana',
    createdByName: 'Ana Teste',
    offeringId: 'k-2a__s-mat',
    courseId: 'c-alfa',
    courseName: 'Curso Técnico Alfa',
    classId: 'k-2a',
    className: '2º Ano Alfa',
    subjectId: 's-mat',
    subjectName: 'Matemática II',
    date: '2026-10-14',
    timeSlots: [
      {
        id: 's2',
        name: '2º Período',
        shift: 'MORNING',
        startTime: '08:20',
        endTime: '09:10',
        order: 2,
      },
    ],
    classSwap: null,
    dependents: [],
    reviewSide: null,
    leave: null,
    activityDeclaredById: 'u-ana',
    participantIds: ['u-ana'],
    createdAt: new Date('2026-10-13T10:58:00Z'),
    updatedAt: new Date('2026-10-13T10:58:00Z'),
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
    ...overrides,
  };
}

export function fakeCatalogRepository<T extends CatalogItem>(items: T[] = []) {
  const unsubscribe = jest.fn();
  const repository = {
    watchAll: jest.fn((listener: LiveListListener<T>) => {
      listener.onData(items, false);
      return unsubscribe;
    }),
    create: jest.fn(async (): Promise<SaveResult> => ({ id: 'new-id' })),
    update: jest.fn(async (id: string): Promise<SaveResult> => ({ id })),
    deactivationImpact: jest.fn(async () => 0),
  };
  return { repository, unsubscribe };
}

export function makeNotification(overrides: Partial<AppNotification> = {}): AppNotification {
  return {
    id: 'n-1',
    substitutionId: 'sub-1',
    type: 'SUBSTITUTE_REQUESTED',
    achievementCode: null,
    leaveId: null,
    title: 'Indicação para substituir',
    message: 'Henrique Teste · Qui, 22/10 · 13:30–15:10 · Física · 1º Ano',
    isRead: false,
    createdAt: new Date('2026-10-13T12:00:00Z'),
    ...overrides,
  };
}

export function fakeNotificationRepository(items: AppNotification[] = [], unread = 0) {
  return {
    watchPage: jest.fn((_userId: string, size: number, listener: NotificationPageListener) => {
      listener.onData(items.slice(0, size), false, items.length > size);
      return () => undefined;
    }),
    watchUnread: jest.fn(
      (
        _userId: string,
        listener: { onData: (count: number) => void; onError: (code: string) => void },
      ) => {
        listener.onData(unread);
        return () => undefined;
      },
    ),
    markRead: jest.fn(async (): Promise<void> => undefined),
    markAllRead: jest.fn(async (): Promise<void> => undefined),
  };
}

export function makeDashboard(overrides: Partial<Dashboard> = {}): Dashboard {
  return {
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
    requestersCount: 2,
    requesters: [
      { teacherId: 'u-ana', teacherName: 'Ana Teste', count: 6 },
      { teacherId: 'u-bia', teacherName: 'Bia Teste', count: 1 },
    ],
    teacher: null,
    bucket: 'MONTH',
    series: [
      { start: '2026-08-03', count: 8 },
      { start: '2026-09-01', count: 14 },
      { start: '2026-10-01', count: 18 },
      { start: '2026-11-01', count: 8 },
      { start: '2026-12-01', count: 0 },
    ],
    ...overrides,
  };
}

export function fakeDashboardRepository(
  pending: DashboardPending = {
    withoutSubstitute: 0,
    overdue: 0,
    reviewRequired: 0,
    nextWithoutSubstitute: null,
  },
) {
  return {
    read: jest.fn(async (_query: DashboardQuery): Promise<Dashboard> => makeDashboard()),
    pending: jest.fn(async (): Promise<DashboardPending> => pending),
  };
}

export function makeLesson(overrides: Partial<TeachingSchedule> = {}): TeachingSchedule {
  return {
    id: 'l-1',
    teacherId: 'u-ana',
    offeringId: 'k-1a__s-mat',
    timeSlotId: 'slot-1',
    weekday: 'MONDAY',
    validFrom: null,
    validUntil: null,
    classId: 'k-1a',
    courseId: 'c-inf',
    subjectId: 's-mat',
    startTime: '07:30',
    endTime: '08:20',
    isActive: true,
    version: 1,
    ...overrides,
  };
}

export function makeAchievements(overrides: Partial<Achievements> = {}): Achievements {
  const at = (date: string) => new Date(`${date}T18:00:00Z`);
  const base = {
    progress: null,
    shiftsDone: null,
    unlockedBy: null,
    celebrated: true,
    fromHistory: false,
  };
  return {
    totalPeriods: 7,
    level: 'BRONZE',
    levels: [
      { level: 'BRONZE', minPeriods: 5 },
      { level: 'SILVER', minPeriods: 10 },
      { level: 'GOLD', minPeriods: 25 },
      { level: 'DIAMOND', minPeriods: 50 },
    ],
    achievements: [
      { ...base, code: 'FIRST_SUBSTITUTION', unlockedAt: at('2026-10-01') },
      { ...base, code: 'FIRST_SWAP', unlockedAt: null },
      {
        ...base,
        code: 'LEVEL_BRONZE',
        unlockedAt: at('2026-10-09'),
        progress: { current: 5, target: 5 },
      },
      { ...base, code: 'LEVEL_SILVER', unlockedAt: null, progress: { current: 7, target: 10 } },
      { ...base, code: 'LEVEL_GOLD', unlockedAt: null, progress: { current: 7, target: 25 } },
      { ...base, code: 'LEVEL_DIAMOND', unlockedAt: null, progress: { current: 7, target: 50 } },
      {
        ...base,
        code: 'LIFESAVER',
        unlockedAt: at('2026-10-14'),
        unlockedBy: {
          substitutionId: 'sub-14',
          date: '2026-10-14',
          startTime: '13:30',
          endTime: '15:10',
          subjectName: 'Sociologia',
          className: '3º Ano Teste',
        },
      },
      { ...base, code: 'LAST_MINUTE', unlockedAt: null },
      { ...base, code: 'QUICK_RESPONSE', unlockedAt: at('2026-10-07') },
      { ...base, code: 'SUPPORT_NETWORK', unlockedAt: null, progress: { current: 3, target: 5 } },
      { ...base, code: 'MULTI_COURSE', unlockedAt: null, progress: { current: 2, target: 3 } },
      {
        ...base,
        code: 'ALL_SHIFTS',
        unlockedAt: null,
        progress: { current: 2, target: 3 },
        shiftsDone: ['MORNING', 'AFTERNOON'],
      },
      { ...base, code: 'SATURDAY_CLASS', unlockedAt: null },
      { ...base, code: 'PLANNER', unlockedAt: null },
    ],
    ...overrides,
  };
}

export function fakeAchievementRepository() {
  return {
    read: jest.fn(async (): Promise<Achievements> => makeAchievements()),
    celebrate: jest.fn(async (): Promise<void> => undefined),
  };
}

export function fakeLeaveRepository() {
  return {
    period: jest.fn(
      async (_teacherId: string, _from: string, _to: string): Promise<LeavePeriod> => ({
        lessons: [],
        commitments: [],
      }),
    ),
    create: jest.fn(async (_input: NewLeave, _key: string): Promise<LeaveCreated> => ({
      leave: null,
      results: [],
    })),
    accept: jest.fn(
      async (
        _leaveId: string,
        _items: readonly { substitutionId: string; version: number }[],
      ): Promise<LeaveLessonResult[]> => [],
    ),
    cancel: jest.fn(async (_leaveId: string, _reason: string): Promise<LeaveLessonResult[]> => []),
    updateJustification: jest.fn(
      async (_leaveId: string, _justification: string): Promise<LeaveLessonResult[]> => [],
    ),
  };
}
