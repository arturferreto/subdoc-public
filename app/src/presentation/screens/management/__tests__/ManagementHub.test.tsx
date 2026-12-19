import { fireEvent, render, screen } from '@testing-library/react-native';

import type { ManagedUser } from '@/domain/models/user';
import { t } from '@/presentation/i18n';
import { makeClass, makeCourse } from '@/test-utils/catalog';

import type { OverviewState } from '../HubOverview';
import { ManagementHub, type ManagementHubProps } from '../ManagementScreen';

jest.mock('@/firebase', () => ({}));

function user(id: string, isActive: boolean): ManagedUser {
  return {
    id,
    name: id,
    email: `${id}@school.example`,
    role: 'TEACHER',
    isActive,
    photoUrl: null,
    lastLoginAt: null,
    linked: false,
    version: 1,
  };
}

const loading: ManagementHubProps = {
  usersState: { status: 'loading' },
  coursesState: { status: 'loading' },
  classesState: { status: 'loading' },
  subjectsState: { status: 'loading' },
  overview: { status: 'loading' },
  onOpen: jest.fn(),
  onOpenPending: jest.fn(),
  onOpenDashboard: jest.fn(),
  onRetryOverview: jest.fn(),
};

const ready = (
  overrides: Partial<Extract<OverviewState, { status: 'ready' }>> = {},
): OverviewState => ({
  status: 'ready',
  pending: {
    withoutSubstitute: 3,
    overdue: 2,
    reviewRequired: 1,
    nextWithoutSubstitute: { date: '2026-10-14', startTime: '19:00' },
  },
  termMissing: false,
  summary: {
    semester: 2,
    count: 48,
    trend: { change: 12, text: '+12% vs. 1º semestre' },
    requesters: 17,
    activeTeachers: 54,
  },
  ...overrides,
});
const texts = t.management;

describe('ManagementHub, Pendências and the summary (M8, C-22)', () => {
  it('lists what is pending and opens the history on each line', async () => {
    const onOpenPending = jest.fn();
    await render(<ManagementHub {...loading} overview={ready()} onOpenPending={onOpenPending} />);

    expect(screen.getByText(texts.withoutSubstitute(3))).toBeOnTheScreen();
    expect(screen.getByText('A próxima é qua, 14/10 às 19:00')).toBeOnTheScreen();
    expect(screen.getByText(texts.overdue(2))).toBeOnTheScreen();
    expect(screen.getByText(texts.reviewRequired(1))).toBeOnTheScreen();

    await fireEvent.press(screen.getByTestId('pending-without-substitute'));
    await fireEvent.press(screen.getByTestId('pending-overdue'));
    await fireEvent.press(screen.getByTestId('pending-review'));
    expect(onOpenPending.mock.calls).toEqual([['pending'], ['overdue'], ['review']]);
  });

  it('shows the semester in two numbers and opens the dashboard', async () => {
    const onOpenDashboard = jest.fn();
    await render(
      <ManagementHub {...loading} overview={ready()} onOpenDashboard={onOpenDashboard} />,
    );

    expect(screen.getByText(texts.summary(2))).toBeOnTheScreen();
    expect(screen.getByText('48')).toBeOnTheScreen();
    expect(screen.getByText('+12% vs. 1º semestre')).toBeOnTheScreen();
    expect(screen.getByText(texts.ofActive(54))).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('open-dashboard'));
    expect(onOpenDashboard).toHaveBeenCalled();
  });

  it('drops the lines with nothing to do, and the section with none', async () => {
    await render(
      <ManagementHub
        {...loading}
        overview={ready({
          pending: {
            withoutSubstitute: 0,
            overdue: 2,
            reviewRequired: 0,
            nextWithoutSubstitute: null,
          },
        })}
      />,
    );
    expect(screen.queryByText(texts.withoutSubstitute(0))).toBeNull();
    expect(screen.getByText(texts.overdue(2))).toBeOnTheScreen();

    await render(
      <ManagementHub
        {...loading}
        overview={ready({
          pending: {
            withoutSubstitute: 0,
            overdue: 0,
            reviewRequired: 0,
            nextWithoutSubstitute: null,
          },
        })}
      />,
    );
    expect(screen.queryByText(texts.pending)).toBeNull();
  });

  it('asks for the semester dates when none is set from today on', async () => {
    const onOpen = jest.fn();
    await render(
      <ManagementHub
        {...loading}
        overview={ready({ termMissing: true, summary: null })}
        onOpen={onOpen}
      />,
    );

    await fireEvent.press(screen.getByTestId('pending-term'));
    expect(onOpen).toHaveBeenCalledWith('terms');
    expect(screen.queryByText(texts.summary(null))).toBeNull();
    expect(screen.getByTestId('open-dashboard')).toBeOnTheScreen();
  });

  it('shows skeletons while loading and a retry when the summary fails', async () => {
    await render(<ManagementHub {...loading} />);
    expect(screen.getByLabelText(texts.pendingLoading)).toBeOnTheScreen();

    const onRetryOverview = jest.fn();
    await render(
      <ManagementHub
        {...loading}
        overview={{ status: 'error' }}
        onRetryOverview={onRetryOverview}
      />,
    );
    expect(screen.getByText(texts.overviewError)).toBeOnTheScreen();
    expect(screen.getByTestId('open-users')).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: texts.overviewRetry }));
    expect(onRetryOverview).toHaveBeenCalled();
  });
});

describe('ManagementHub (ADM-00)', () => {
  it('summarizes active and inactive users and opens Usuários', async () => {
    const onOpen = jest.fn();
    await render(
      <ManagementHub
        {...loading}
        usersState={{
          status: 'ready',
          users: [user('a', true), user('b', true), user('c', false)],
          fromCache: false,
        }}
        onOpen={onOpen}
      />,
    );

    expect(screen.getByText('2 ativos · 1 inativo')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('open-users'));
    expect(onOpen).toHaveBeenCalledWith('users');
  });

  it('counts the active records of the academic structure', async () => {
    await render(
      <ManagementHub
        {...loading}
        coursesState={{
          status: 'ready',
          items: [
            makeCourse(),
            makeCourse({ id: 'c2' }),
            makeCourse({ id: 'c3', isActive: false }),
          ],
          fromCache: false,
        }}
        classesState={{ status: 'ready', items: [makeClass()], fromCache: false }}
        subjectsState={{ status: 'ready', items: [], fromCache: false }}
      />,
    );

    expect(screen.getByText('2 cursos')).toBeOnTheScreen();
    expect(screen.getByText('1 turma')).toBeOnTheScreen();
    expect(screen.getByText('0 disciplinas')).toBeOnTheScreen();
    expect(screen.getByText('Estrutura acadêmica')).toBeOnTheScreen();
  });

  it.each([
    ['open-courses', 'courses'],
    ['open-classes', 'classes'],
    ['open-subjects', 'subjects'],
    ['open-time-slots', 'timeSlots'],
    ['open-timetable', 'timetable'],
    ['open-terms', 'terms'],
    ['open-calendar', 'calendar'],
    ['open-import', 'import'],
    ['open-export', 'export'],
  ])('opens %s', async (testID, destination) => {
    const onOpen = jest.fn();
    await render(<ManagementHub {...loading} onOpen={onOpen} />);
    await fireEvent.press(screen.getByTestId(testID));
    expect(onOpen).toHaveBeenCalledWith(destination);
  });

  it('describes each area while the lists load', async () => {
    await render(<ManagementHub {...loading} subjectsState={{ status: 'error', code: 'x' }} />);

    expect(screen.getByText('Quem pode entrar no app e com qual perfil')).toBeOnTheScreen();
    expect(screen.getByText('Nome e sigla')).toBeOnTheScreen();
    expect(screen.getByText('Disciplinas que as turmas podem ofertar')).toBeOnTheScreen();
  });
});
