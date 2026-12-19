import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Stack } from 'expo-router';
import { renderRouter } from 'expo-router/testing-library';
import { Text } from 'react-native';

import type { UserRepository } from '@/data/repositories/user-repository';
import type { AcademicTerm, CalendarEvent, TimeSlot } from '@/domain/models/academic';
import { ToastProvider } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import {
  EditTimeSlotRoute,
  NewTimeSlotRoute,
  TimeSlotsListRoute,
} from '@/presentation/screens/catalog/routes';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import { SessionProvider } from '@/presentation/session/SessionContext';
import type { SessionService, SessionState } from '@/services/session';
import { emptyAcademicRepositories, fakeCatalogRepository } from '@/test-utils/catalog';
import { makeMe } from '@/test-utils/fixtures';

import { CalendarRoute, EditCalendarEventRoute, NewCalendarEventRoute } from '../calendar-routes';
import { TermFormRoute, TermsRoute } from '../terms-routes';

jest.mock('@/firebase', () => ({}));
jest.mock('@/domain/time/month-grid', () => ({
  ...jest.requireActual('@/domain/time/month-grid'),
  todayIn: () => '2026-10-14',
}));

const slot: TimeSlot = {
  id: 'slot-1',
  name: '1º Período',
  shift: 'MORNING',
  startTime: '07:30',
  endTime: '08:20',
  order: 1,
  isActive: true,
  version: 3,
};

const firstTerm: AcademicTerm = {
  id: '2026_1',
  year: 2026,
  semester: 1,
  startDate: '2026-02-23',
  endDate: '2026-07-10',
  isActive: true,
  version: 1,
};

const holiday: CalendarEvent = {
  id: 'ev-1',
  type: 'HOLIDAY',
  startDate: '2026-11-20',
  endDate: '2026-11-20',
  description: 'Feriado fictício',
  followsWeekday: null,
  isActive: true,
  version: 1,
};

function setup(role: 'ADMIN' | 'TEACHER', data: { terms?: AcademicTerm[] } = {}) {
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
    timeSlots: fakeCatalogRepository<TimeSlot>([slot]),
    academicTerms: fakeCatalogRepository<AcademicTerm>(data.terms ?? [firstTerm]),
    calendarEvents: fakeCatalogRepository<CalendarEvent>([holiday]),
  };
  const routes = {
    _layout: () => (
      <SessionProvider service={service}>
        <RepositoriesProvider
          repositories={{
            users: {} as UserRepository,
            ...emptyAcademicRepositories(),
            timeSlots: repos.timeSlots.repository,
            academicTerms: repos.academicTerms.repository,
            calendarEvents: repos.calendarEvents.repository,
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
    'management/time-slots/index': TimeSlotsListRoute,
    'management/time-slots/new': NewTimeSlotRoute,
    'management/time-slots/[id]': EditTimeSlotRoute,
    'management/terms/index': TermsRoute,
    'management/terms/[id]': TermFormRoute,
    'management/calendar/index': CalendarRoute,
    'management/calendar/new': NewCalendarEventRoute,
    'management/calendar/[id]': EditCalendarEventRoute,
  };
  return { repos, routes };
}

describe('A3 guard', () => {
  it.each([
    '/management/time-slots',
    '/management/time-slots/new',
    '/management/time-slots/slot-1',
    '/management/terms',
    '/management/terms/2026_1',
    '/management/calendar',
    '/management/calendar/new',
    '/management/calendar/ev-1',
  ])('shows "Sem permissão" to a TEACHER on %s without opening a listener', async (url) => {
    const { repos, routes } = setup('TEACHER');
    await renderRouter(routes, { initialUrl: url });

    expect(screen.getByText(t.states.noPermissionTitle)).toBeOnTheScreen();
    expect(repos.timeSlots.repository.watchAll).not.toHaveBeenCalled();
    expect(repos.academicTerms.repository.watchAll).not.toHaveBeenCalled();
    expect(repos.calendarEvents.repository.watchAll).not.toHaveBeenCalled();
  });
});

describe('ADM-08 Horários', () => {
  it('groups by shift and follows the new version after changing the times (S-22)', async () => {
    const { repos, routes } = setup('ADMIN');
    repos.timeSlots.repository.update.mockResolvedValue({ id: 'slot-2' });
    await renderRouter(routes, { initialUrl: '/management/time-slots' });

    expect(screen.getByText('Manhã')).toBeOnTheScreen();
    expect(screen.getByText('07:30–08:20 · ordem 1')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('row-slot-1'));
    await fireEvent.changeText(await screen.findByTestId('slot-start'), '0740');
    expect(screen.getByDisplayValue('07:40')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('catalog-save'));

    await waitFor(() =>
      expect(repos.timeSlots.repository.update).toHaveBeenCalledWith('slot-1', 3, {
        startTime: '07:40',
      }),
    );
    expect(await screen.findByText(t.timeSlots.toastReplaced)).toBeOnTheScreen();
  });

  it('shows "início antes do fim" on Início', async () => {
    const { repos, routes } = setup('ADMIN');
    await renderRouter(routes, { initialUrl: '/management/time-slots/new' });

    await fireEvent.changeText(screen.getByTestId('slot-name'), '4º Período');
    await fireEvent.changeText(screen.getByTestId('slot-start'), '11:10');
    await fireEvent.changeText(screen.getByTestId('slot-end'), '10:20');
    await fireEvent.changeText(screen.getByTestId('slot-order'), '4');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(screen.getByText(t.timeSlots.errors.notBeforeEnd)).toBeOnTheScreen();
    expect(repos.timeSlots.repository.create).not.toHaveBeenCalled();
  });
});

describe('ADM-12 Semestres', () => {
  it('lists both semesters of the year and creates the missing one', async () => {
    const { repos, routes } = setup('ADMIN');
    await renderRouter(routes, { initialUrl: '/management/terms?year=2026' });

    expect(screen.getByText('23/02/2026 – 10/07/2026')).toBeOnTheScreen();
    expect(screen.getByText(t.terms.notConfigured)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('term-2'));

    expect(await screen.findByText(t.terms.startLabel)).toBeOnTheScreen();
    expect(screen.queryByTestId('catalog-active')).toBeNull();
    await fireEvent.press(screen.getByTestId('term-start'));
    expect(screen.getByText('agosto de 2026')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('day-2026-08-03'));
    await fireEvent.press(screen.getByTestId('calendar-confirm'));
    await fireEvent.press(screen.getByTestId('term-end'));
    await fireEvent.press(screen.getByTestId('calendar-next'));
    await fireEvent.press(screen.getByTestId('calendar-next'));
    await fireEvent.press(screen.getByTestId('calendar-next'));
    await fireEvent.press(screen.getByTestId('calendar-next'));
    await fireEvent.press(screen.getByTestId('day-2026-12-18'));
    await fireEvent.press(screen.getByTestId('calendar-confirm'));
    await fireEvent.press(screen.getByTestId('catalog-save'));

    await waitFor(() =>
      expect(repos.academicTerms.repository.create).toHaveBeenCalledWith({
        year: 2026,
        semester: 2,
        startDate: '2026-08-03',
        endDate: '2026-12-18',
      }),
    );
    expect(await screen.findByText(t.terms.toastSaved)).toBeOnTheScreen();
  });

  it('shows the empty state of a year without semesters and moves to a new year', async () => {
    const { routes } = setup('ADMIN', { terms: [] });
    await renderRouter(routes, { initialUrl: '/management/terms?year=2026' });

    expect(screen.getByText(t.terms.emptyTitle(2026))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(`+ ${t.terms.newYear}`));
    expect(await screen.findByText(t.terms.emptyTitle(2027))).toBeOnTheScreen();
  });
});

describe('ADM-13 Calendário', () => {
  it('lists the year with the type filters', async () => {
    const { routes } = setup('ADMIN');
    await renderRouter(routes, { initialUrl: '/management/calendar?year=2026' });

    expect(screen.getByText('20/11 · Feriado')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('chip-RECESS'));
    expect(screen.getByText(t.calendar.noResultsTitle)).toBeOnTheScreen();
  });

  it('shows the review dialog when the save flagged substitutions', async () => {
    const { repos, routes } = setup('ADMIN');
    repos.calendarEvents.repository.create.mockResolvedValue({
      id: 'ev-2',
      reviewFlaggedCount: 2,
    });
    await renderRouter(routes, { initialUrl: '/management/calendar/new?year=2026' });

    await fireEvent.press(screen.getByTestId('event-start'));
    await fireEvent.press(screen.getByTestId('day-2026-10-30'));
    await fireEvent.press(screen.getByTestId('calendar-confirm'));
    await fireEvent.changeText(screen.getByTestId('event-description'), 'Ponte fictícia');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(await screen.findByText(t.catalog.flaggedText(2))).toBeOnTheScreen();
    expect(repos.calendarEvents.repository.create).toHaveBeenCalledWith({
      type: 'HOLIDAY',
      startDate: '2026-10-30',
      endDate: '2026-10-30',
      description: 'Ponte fictícia',
      followsWeekday: null,
    });
    await fireEvent.press(screen.getByText(t.catalog.close));
    expect(await screen.findByText(t.calendar.toastSaved)).toBeOnTheScreen();
  });

  it('lets a school Saturday pick only Saturdays and asks for its timetable', async () => {
    const { repos, routes } = setup('ADMIN');
    await renderRouter(routes, { initialUrl: '/management/calendar/new?year=2026' });

    await fireEvent.press(screen.getByRole('radio', { name: t.calendar.type.SCHOOL_SATURDAY }));
    expect(screen.getByText(t.calendar.saturdaysOnly)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('event-start'));
    expect(screen.getByTestId('day-2026-10-23')).toBeDisabled();
    await fireEvent.press(screen.getByTestId('day-2026-10-24'));
    await fireEvent.press(screen.getByTestId('calendar-confirm'));
    await fireEvent.changeText(screen.getByTestId('event-description'), 'Reposição');
    await fireEvent.press(screen.getByTestId('catalog-save'));
    expect(screen.getByText(t.catalog.errors.required)).toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('radio', { name: 'Seg' }));
    await fireEvent.press(screen.getByTestId('catalog-save'));
    await waitFor(() =>
      expect(repos.calendarEvents.repository.create).toHaveBeenCalledWith({
        type: 'SCHOOL_SATURDAY',
        startDate: '2026-10-24',
        endDate: '2026-10-24',
        description: 'Reposição',
        followsWeekday: 'MONDAY',
      }),
    );
  });

  it('locks the type when editing', async () => {
    const { routes } = setup('ADMIN');
    await renderRouter(routes, { initialUrl: '/management/calendar/ev-1' });

    expect(await screen.findByText(t.calendar.typeLocked)).toBeOnTheScreen();
    expect(screen.getByRole('radio', { name: t.calendar.type.RECESS })).toBeDisabled();
  });
});
