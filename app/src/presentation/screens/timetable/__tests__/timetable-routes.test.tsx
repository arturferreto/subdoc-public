import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Stack } from 'expo-router';
import { renderRouter } from 'expo-router/testing-library';
import { Text } from 'react-native';

import type { LiveListListener } from '@/data/repositories/live-list';
import type { UserRepository } from '@/data/repositories/user-repository';
import { ApiError } from '@/domain/errors';
import { ImportRouteStub } from '@/test-utils/routes';
import type {
  Course,
  DirectoryTeacher,
  SchoolClass,
  Subject,
  SubjectOffering,
  TeachingSchedule,
  TimeSlot,
} from '@/domain/models/academic';
import { ToastProvider } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import {
  emptyAcademicRepositories,
  fakeCatalogRepository,
  makeClass,
  makeCourse,
  makeLesson,
  makeOffering,
  makeSubject,
  makeTeacher,
} from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { EditLessonRoute, NewLessonRoute, TimetableRoute } from '../timetable-routes';

jest.mock('@/firebase', () => ({}));
jest.mock('@/domain/time/month-grid', () => ({
  ...jest.requireActual('@/domain/time/month-grid'),
  todayIn: () => '2026-10-14',
}));

const slot: TimeSlot = {
  id: 'slot-1',
  name: '1º período',
  shift: 'MORNING',
  startTime: '07:30',
  endTime: '08:20',
  order: 1,
  isActive: true,
  version: 1,
};

function setup(role: 'ADMIN' | 'TEACHER', lessons: TeachingSchedule[] = [makeLesson()]) {
  const state: SessionState = {
    status: 'signedIn',
    me: makeMe({ id: 'u-admin', role }),
    offline: false,
    notificationPrompt: false,
  };
  const service = {
    getState: () => state,
    subscribe: () => () => undefined,
    handleApiError: jest.fn(() => false),
  } as unknown as SessionService;
  const repos = {
    teachingSchedules: fakeCatalogRepository<TeachingSchedule>(lessons),
    courses: fakeCatalogRepository<Course>([makeCourse()]),
    classes: fakeCatalogRepository<SchoolClass>([makeClass()]),
    subjects: fakeCatalogRepository<Subject>([makeSubject()]),
    offerings: fakeCatalogRepository<SubjectOffering>([makeOffering()]),
    teacherDirectory: fakeCatalogRepository<DirectoryTeacher & { version: number }>([
      { ...makeTeacher(), version: 1 },
    ]),
    timeSlots: fakeCatalogRepository<TimeSlot>([slot]),
  };
  const routes = {
    _layout: () => (
      <SessionProvider service={service}>
        <RepositoriesProvider
          repositories={{
            users: {} as UserRepository,
            ...emptyAcademicRepositories(),
            teachingSchedules: repos.teachingSchedules.repository,
            courses: repos.courses.repository,
            classes: repos.classes.repository,
            subjects: repos.subjects.repository,
            offerings: repos.offerings.repository,
            teacherDirectory: repos.teacherDirectory.repository,
            timeSlots: repos.timeSlots.repository,
          }}
        >
          <ToastProvider>
            <Stack />
          </ToastProvider>
        </RepositoriesProvider>
      </SessionProvider>
    ),
    index: () => <Text>home</Text>,
    history: () => <Text>history</Text>,
    'management/timetable/index': TimetableRoute,
    'management/timetable/new': NewLessonRoute,
    'management/timetable/[id]': EditLessonRoute,
    'management/import': ImportRouteStub,
  };
  return { repos, routes };
}

describe('ADM-09 guard', () => {
  it.each(['/management/timetable', '/management/timetable/new', '/management/timetable/l-1'])(
    'shows "Sem permissão" to a TEACHER on %s without opening a listener',
    async (url) => {
      const { repos, routes } = setup('TEACHER');
      await renderRouter(routes, { initialUrl: url });

      expect(screen.getByText(t.states.noPermissionTitle)).toBeOnTheScreen();
      expect(repos.teachingSchedules.repository.watchAll).not.toHaveBeenCalled();
      expect(repos.offerings.repository.watchAll).not.toHaveBeenCalled();
    },
  );
});

describe('ADM-09 list', () => {
  it('offers the import while the grade has no lesson (M-10)', async () => {
    const { routes } = setup('ADMIN', []);
    await renderRouter(routes, { initialUrl: '/management/timetable' });

    expect(screen.getByText(t.timetable.noneTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.imports.importCsv));

    expect(await screen.findByText('import TEACHING_SCHEDULES')).toBeOnTheScreen();
  });

  it('asks for a class first, then lists it by weekday', async () => {
    const { routes } = setup('ADMIN');
    await renderRouter(routes, { initialUrl: '/management/timetable' });

    expect(screen.getByText(t.timetable.pickClassTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('timetable-select'));
    await fireEvent.press(screen.getByTestId('option-k-1a'));

    expect(screen.getByText('Segunda')).toBeOnTheScreen();
    expect(screen.getByText('1º · 07:30–08:20 · Matemática I')).toBeOnTheScreen();
    expect(screen.getByText('Ana Teste')).toBeOnTheScreen();
  });

  it('switches to "Por professor" and lists the classes of the teacher', async () => {
    const { routes } = setup('ADMIN');
    await renderRouter(routes, { initialUrl: '/management/timetable' });

    await fireEvent.press(screen.getByRole('radio', { name: t.timetable.by.teacher }));
    expect(screen.getByText(t.timetable.pickTeacherTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('timetable-select'));
    await fireEvent.press(screen.getByTestId('option-u-ana'));

    expect(screen.getByText('1º Ano Alfa')).toBeOnTheScreen();
  });

  it('says a class has no timetable and offers to add a lesson', async () => {
    const { routes } = setup('ADMIN', []);
    await renderRouter(routes, { initialUrl: '/management/timetable?by=class&id=k-1a' });

    expect(screen.getByText(t.timetable.emptyClassTitle)).toBeOnTheScreen();
    expect(screen.getByText(t.timetable.add)).toBeOnTheScreen();
  });

  it('offers the inactive lessons when all of them are inactive', async () => {
    const { routes } = setup('ADMIN', [makeLesson({ isActive: false })]);
    await renderRouter(routes, { initialUrl: '/management/timetable?by=class&id=k-1a' });

    expect(screen.getByText(t.catalog.allInactiveTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: t.catalog.showInactive }));
    expect(screen.getByTestId('row-l-1')).toBeOnTheScreen();
  });

  it('shows the error state with a support code and retries', async () => {
    const { repos, routes } = setup('ADMIN');
    repos.teachingSchedules.repository.watchAll.mockImplementation(
      (listener: LiveListListener<TeachingSchedule>) => {
        listener.onError('PERMISSION_DENIED');
        return jest.fn();
      },
    );
    await renderRouter(routes, { initialUrl: '/management/timetable' });

    expect(screen.getByText('ERR-TIMETABLE-PERMISSION_DENIED')).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.states.retry));
    expect(repos.teachingSchedules.repository.watchAll.mock.calls.length).toBeGreaterThan(1);
  });
});

async function fillNewLesson() {
  await fireEvent.press(screen.getByTestId('lesson-teacher'));
  await fireEvent.press(screen.getByTestId('option-u-ana'));
  await fireEvent.press(screen.getByTestId('lesson-course'));
  await fireEvent.press(screen.getByTestId('option-c-inf'));
  await fireEvent.press(screen.getByTestId('lesson-class'));
  await fireEvent.press(screen.getByTestId('option-k-1a'));
  await fireEvent.press(screen.getByTestId('lesson-offering'));
  await fireEvent.press(screen.getByTestId('option-k-1a__s-mat'));
  await fireEvent.press(screen.getByTestId('lesson-weekday'));
  await fireEvent.press(screen.getByTestId('option-MONDAY'));
  await fireEvent.press(screen.getByTestId('lesson-slot'));
  await fireEvent.press(screen.getByTestId('option-slot-1'));
}

describe('ADM-09 form', () => {
  it('creates a lesson with no validity limit and goes back with a toast', async () => {
    const { repos, routes } = setup('ADMIN', []);
    repos.teachingSchedules.repository.create.mockResolvedValue({ id: 'l-new' });
    await renderRouter(routes, { initialUrl: '/management/timetable/new' });

    await fillNewLesson();
    await fireEvent.press(screen.getByTestId('catalog-save'));

    await waitFor(() =>
      expect(repos.teachingSchedules.repository.create).toHaveBeenCalledWith({
        teacherId: 'u-ana',
        offeringId: 'k-1a__s-mat',
        timeSlotId: 'slot-1',
        weekday: 'MONDAY',
        validFrom: null,
        validUntil: null,
      }),
    );
    expect(await screen.findByText(t.timetable.toastSaved)).toBeOnTheScreen();
  });

  it('requires every choice before sending', async () => {
    const { repos, routes } = setup('ADMIN', []);
    await renderRouter(routes, { initialUrl: '/management/timetable/new' });

    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(repos.teachingSchedules.repository.create).not.toHaveBeenCalled();
    expect(screen.getAllByText(t.catalog.errors.required).length).toBeGreaterThan(0);
  });

  it('shows the conflict panel with no way to save anyway (M-11)', async () => {
    const { repos, routes } = setup('ADMIN', []);
    repos.teachingSchedules.repository.create.mockRejectedValue(
      new ApiError(
        409,
        'TEACHING_SCHEDULE_CONFLICT',
        null,
        [],
        [
          {
            side: 'TEACHER',
            teacher_name: 'Ana Teste',
            class_name: '2º Ano Alfa',
            subject_name: 'Física',
            weekday: 'MONDAY',
            time_slot_name: '1º período',
            start_time: '07:30',
            end_time: '08:20',
          },
        ],
      ),
    );
    await renderRouter(routes, { initialUrl: '/management/timetable/new' });

    await fillNewLesson();
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(
      await screen.findByText(/Ana Teste já tem aula de Física na turma 2º Ano Alfa/),
    ).toBeOnTheScreen();
    expect(screen.getByText(/Um professor não pode estar em dois lugares/)).toBeOnTheScreen();
    expect(screen.getByText(t.timetable.pickAnother)).toBeOnTheScreen();
    expect(screen.queryByText(/continuar/i)).toBeNull();
  });

  it('reports the substitutions flagged for review (M-12)', async () => {
    const { repos, routes } = setup('ADMIN', []);
    repos.teachingSchedules.repository.create.mockResolvedValue({
      id: 'l-new',
      reviewFlaggedCount: 3,
    });
    await renderRouter(routes, { initialUrl: '/management/timetable/new' });

    await fillNewLesson();
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(await screen.findByText(t.catalog.flaggedText(3))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.catalog.close));
    expect(await screen.findByText(t.timetable.toastSaved)).toBeOnTheScreen();
  });

  it('locks the lesson on edit and sends only the validity (B4)', async () => {
    const { repos, routes } = setup('ADMIN', [makeLesson({ validUntil: '2026-12-18' })]);
    await renderRouter(routes, { initialUrl: '/management/timetable/l-1' });

    expect(await screen.findByTestId('lesson-teacher')).toBeDisabled();
    expect(screen.getByTestId('lesson-offering')).toBeDisabled();
    expect(screen.getByTestId('lesson-slot')).toBeDisabled();
    await fireEvent.press(screen.getByTestId('lesson-valid-until-clear'));
    await fireEvent.press(screen.getByTestId('catalog-save'));

    await waitFor(() =>
      expect(repos.teachingSchedules.repository.update).toHaveBeenCalledWith('l-1', 1, {
        validUntil: null,
      }),
    );
  });

  it('asks for the impact before deactivating and reports the flagged count', async () => {
    const { repos, routes } = setup('ADMIN');
    repos.teachingSchedules.repository.deactivationImpact.mockResolvedValue(2);
    repos.teachingSchedules.repository.update.mockResolvedValue({
      id: 'l-1',
      reviewFlaggedCount: 2,
    });
    await renderRouter(routes, { initialUrl: '/management/timetable/l-1' });

    await fireEvent.press(await screen.findByText(t.timetable.deactivate));
    expect(await screen.findByText(t.timetable.deactivateImpact(2))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.catalog.deactivateConfirm));

    expect(await screen.findByText(t.catalog.flaggedText(2))).toBeOnTheScreen();
    expect(repos.teachingSchedules.repository.update).toHaveBeenCalledWith('l-1', 1, {
      isActive: false,
    });
  });

  it('keeps the form open with the version banner on a 412', async () => {
    const { repos, routes } = setup('ADMIN', [makeLesson({ validUntil: '2026-12-18' })]);
    repos.teachingSchedules.repository.update.mockRejectedValue(
      new ApiError(412, 'VERSION_MISMATCH'),
    );
    await renderRouter(routes, { initialUrl: '/management/timetable/l-1' });

    await fireEvent.press(await screen.findByTestId('lesson-valid-until-clear'));
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(await screen.findByText(t.catalog.versionMismatch)).toBeOnTheScreen();
  });
});

describe('ADM-09 navigation back (I-1, S-1)', () => {
  it('returns to the class of an edited lesson with the row highlighted', async () => {
    const { repos, routes } = setup('ADMIN', [makeLesson({ validUntil: '2026-12-18' })]);
    repos.teachingSchedules.repository.update.mockResolvedValue({ id: 'l-1' });
    await renderRouter(routes, { initialUrl: '/management/timetable?by=class&id=k-1a' });

    await fireEvent.press(screen.getByTestId('row-l-1'));
    await fireEvent.press(await screen.findByTestId('lesson-valid-until-clear'));
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(await screen.findByText('Segunda')).toBeOnTheScreen();
    expect(screen.queryByText(t.timetable.pickClassTitle)).toBeNull();
  });

  it('starts a new lesson on the class being viewed', async () => {
    const { repos, routes } = setup('ADMIN', []);
    repos.teachingSchedules.repository.create.mockResolvedValue({ id: 'l-new' });
    await renderRouter(routes, { initialUrl: '/management/timetable/new?by=class&id=k-1a' });

    await waitFor(() => expect(screen.getByTestId('lesson-offering')).toBeEnabled());
    await fireEvent.press(screen.getByTestId('lesson-offering'));
    expect(screen.getByTestId('option-k-1a__s-mat')).toBeOnTheScreen();
  });
});
