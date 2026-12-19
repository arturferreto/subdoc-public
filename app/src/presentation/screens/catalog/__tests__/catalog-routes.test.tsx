import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Stack } from 'expo-router';
import { renderRouter } from 'expo-router/testing-library';
import { Text } from 'react-native';

import type { UserRepository } from '@/data/repositories/user-repository';
import type { Course, SchoolClass, Subject } from '@/domain/models/academic';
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
  makeSubject,
} from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';
import { ImportRouteStub } from '@/test-utils/routes';

import {
  ClassesListRoute,
  CoursesListRoute,
  EditClassRoute,
  EditCourseRoute,
  EditSubjectRoute,
  HIGHLIGHT_MS,
  NewClassRoute,
  NewCourseRoute,
  NewSubjectRoute,
  SubjectsListRoute,
} from '../routes';

jest.mock('@/firebase', () => ({}));

function signedInAs(role: 'ADMIN' | 'TEACHER'): SessionState {
  return {
    status: 'signedIn',
    me: makeMe({ id: 'u-admin', role }),
    offline: false,
    notificationPrompt: false,
  };
}

function fakeSession(initial: SessionState) {
  let state = initial;
  const listeners = new Set<() => void>();
  const service = {
    getState: () => state,
    subscribe: (listener: () => void) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    handleApiError: jest.fn(() => false),
  } as unknown as SessionService;
  return {
    service,
    set(next: SessionState) {
      state = next;
      listeners.forEach((listener) => listener());
    },
  };
}

function setup(role: 'ADMIN' | 'TEACHER', { empty = false }: { empty?: boolean } = {}) {
  const session = fakeSession(signedInAs(role));
  const courses = fakeCatalogRepository<Course>(
    empty ? [] : [makeCourse({ id: 'c-alfa', name: 'Curso Alfa', acronym: 'ALFA' })],
  );
  const classes = fakeCatalogRepository<SchoolClass>(
    empty
      ? []
      : [makeClass({ id: 'k1', courseId: 'c-alfa', courseName: 'Curso Alfa', name: '1º Ano' })],
  );
  const subjects = fakeCatalogRepository<Subject>([makeSubject({ id: 's1', name: 'Física' })]);
  const routes = {
    _layout: () => (
      <SessionProvider service={session.service}>
        <RepositoriesProvider
          repositories={{
            users: {} as UserRepository,
            ...emptyAcademicRepositories(),
            courses: courses.repository,
            classes: classes.repository,
            subjects: subjects.repository,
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
    'management/courses/index': CoursesListRoute,
    'management/courses/new': NewCourseRoute,
    'management/courses/[id]': EditCourseRoute,
    'management/classes/index': ClassesListRoute,
    'management/classes/new': NewClassRoute,
    'management/classes/[id]': EditClassRoute,
    'management/subjects/index': SubjectsListRoute,
    'management/subjects/new': NewSubjectRoute,
    'management/subjects/[id]': EditSubjectRoute,
    'management/import': ImportRouteStub,
  };
  return { session, courses, classes, subjects, routes };
}

jest.setTimeout(60_000);

describe('academic registers guard', () => {
  it.each([
    '/management/courses',
    '/management/courses/new',
    '/management/courses/c-alfa',
    '/management/classes',
    '/management/classes/new',
    '/management/classes/k1',
    '/management/subjects',
    '/management/subjects/new',
    '/management/subjects/s1',
  ])('shows "Sem permissão" to a TEACHER on %s without opening a listener', async (initialUrl) => {
    const { courses, classes, subjects, routes } = setup('TEACHER');
    await renderRouter(routes, { initialUrl });

    expect(screen.getByText(t.states.noPermissionTitle)).toBeOnTheScreen();
    expect(courses.repository.watchAll).not.toHaveBeenCalled();
    expect(classes.repository.watchAll).not.toHaveBeenCalled();
    expect(subjects.repository.watchAll).not.toHaveBeenCalled();
  });

  it('closes the listeners when the ADMIN is demoted on an open form', async () => {
    const { session, classes, courses, routes } = setup('ADMIN');
    await renderRouter(routes, { initialUrl: '/management/classes/k1' });
    expect(screen.getByDisplayValue('1º Ano')).toBeOnTheScreen();

    await act(async () => session.set(signedInAs('TEACHER')));

    expect(screen.getByText(t.states.noPermissionTitle)).toBeOnTheScreen();
    expect(classes.unsubscribe).toHaveBeenCalled();
    expect(courses.unsubscribe).toHaveBeenCalled();
  });
});

describe('academic registers for an ADMIN', () => {
  beforeEach(() => jest.useFakeTimers());
  afterEach(() => jest.useRealTimers());

  it('lists courses with the active class count', async () => {
    const { routes } = setup('ADMIN');
    await renderRouter(routes, { initialUrl: '/management/courses' });

    expect(screen.getByText('Curso Alfa')).toBeOnTheScreen();
    expect(screen.getByText('ALFA · 1 turma')).toBeOnTheScreen();
  });

  it('opens the form, saves and returns to the list with the toast and the row highlighted', async () => {
    const { subjects, routes } = setup('ADMIN');
    await renderRouter(routes, { initialUrl: '/management/subjects' });

    await fireEvent.press(screen.getByTestId('row-s1'));
    await fireEvent.changeText(await screen.findByTestId('subject-name'), 'Física I');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    await waitFor(() =>
      expect(subjects.repository.update).toHaveBeenCalledWith('s1', 1, {
        name: 'Física I',
        isActive: undefined,
      }),
    );
    expect(await screen.findByTestId('row-s1')).toHaveStyle({
      backgroundColor: '#E6F4EA',
    });
    expect(screen.getByText(t.catalog.toastSaved)).toBeOnTheScreen();

    await act(async () => jest.advanceTimersByTime(HIGHLIGHT_MS));
    expect(screen.getByTestId('row-s1')).not.toHaveStyle({ backgroundColor: '#E6F4EA' });
  });

  it('opens Histórico from the review dialog after a flagged deactivation', async () => {
    const { subjects, routes } = setup('ADMIN');
    subjects.repository.deactivationImpact.mockResolvedValue(2);
    await renderRouter(routes, { initialUrl: '/management/subjects' });

    await fireEvent.press(screen.getByTestId('row-s1'));
    await fireEvent.press(await screen.findByText(t.subjects.deactivate));
    await fireEvent.press(await screen.findByRole('button', { name: t.catalog.deactivateConfirm }));
    await fireEvent.press(await screen.findByText(t.catalog.viewSubstitutions));

    expect(await screen.findByText('history')).toBeOnTheScreen();
    expect(subjects.repository.update).toHaveBeenCalledWith('s1', 1, { isActive: false });
  });

  it('points to Cursos when there is no active course to attach a class to', async () => {
    const { routes } = setup('ADMIN', { empty: true });
    await renderRouter(routes, { initialUrl: '/management/classes' });

    expect(screen.getByText(t.classes.noCoursesText)).toBeOnTheScreen();
    expect(screen.getByText(t.classes.openCourses)).toBeOnTheScreen();
  });

  it('offers the import on an empty register (M-10)', async () => {
    const { routes } = setup('ADMIN', { empty: true });
    await renderRouter(routes, { initialUrl: '/management/courses' });

    expect(screen.getByText(t.courses.emptyText)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.imports.importCsv));

    expect(await screen.findByText('import COURSES')).toBeOnTheScreen();
  });
});
