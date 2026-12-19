import { fireEvent, render, screen } from '@testing-library/react-native';

import type { CalendarEvent } from '@/domain/models/academic';
import type { Substitution } from '@/domain/models/substitution';
import { NO_FILTERS } from '@/domain/policies/substitution-filters';
import { timeText } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { makeSubstitution } from '@/test-utils/catalog';

import { WeekScreen, type WeekScreenProps } from '../WeekScreen';

const week = { start: '2026-10-12', end: '2026-10-18' } as const;

function slot(order: number, startTime: string, endTime: string) {
  return {
    id: `s${order}`,
    name: `${order}º`,
    shift: 'MORNING' as const,
    startTime,
    endTime,
    order,
  };
}

const confirmed = makeSubstitution({
  id: 'confirmed',
  status: 'CONFIRMED',
  date: '2026-10-13',
  requesterName: 'Ana Teste',
  substituteId: 'u-bia',
  substituteName: 'Bia Teste',
  timeSlots: [slot(2, '08:20', '09:10'), slot(3, '09:10', '10:00')],
});
const waiting = makeSubstitution({
  id: 'waiting',
  status: 'WAITING_CONFIRMATION',
  date: '2026-10-14',
  requesterName: 'Cris Teste',
  substituteId: 'u-me',
  substituteName: 'Eu Teste',
});
const undefinedSubstitute = makeSubstitution({
  id: 'open',
  status: 'PENDING_SUBSTITUTE',
  date: '2026-10-14',
  substituteId: null,
  substituteName: null,
  timeSlots: [slot(1, '07:30', '08:20')],
});

function holiday(overrides: Partial<CalendarEvent> = {}): CalendarEvent {
  return {
    id: 'e-1',
    isActive: true,
    version: 1,
    type: 'HOLIDAY',
    startDate: '2026-10-15',
    endDate: '2026-10-15',
    description: 'Feriado fictício',
    followsWeekday: null,
    ...overrides,
  };
}

async function show(overrides: Partial<WeekScreenProps> = {}) {
  const props: WeekScreenProps = {
    state: { status: 'ready', items: [], fromCache: false },
    events: [],
    week,
    isCurrentWeek: true,
    onMoveWeek: jest.fn(),
    onCurrentWeek: jest.fn(),
    onPickDate: jest.fn(),
    today: '2026-10-13',
    awaiting: [],
    toReview: [],
    filters: NO_FILTERS,
    labels: {},
    meId: 'u-me',
    isAdmin: false,
    onChangeFilters: jest.fn(),
    onOpenFilters: jest.fn(),
    offline: false,
    onOpen: jest.fn(),
    onNew: jest.fn(),
    onRetry: jest.fn(),
    ...overrides,
  };
  await render(<WeekScreen {...props} />);
  return { props };
}

const ready = (items: Substitution[]) => ({ status: 'ready' as const, items, fromCache: false });

describe('WeekScreen (SUB-01)', () => {
  it('shows the week range and the new-substitution action', async () => {
    const { props } = await show();
    expect(screen.getByText('12 – 18 out. 2026')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('new-substitution'));
    expect(props.onNew).toHaveBeenCalled();
  });

  it('moves one week back or forward, with no "Semana atual" on the current week (§43, D4)', async () => {
    const { props } = await show();
    expect(screen.queryByText(t.week.currentWeek)).not.toBeOnTheScreen();

    await fireEvent.press(screen.getByLabelText(t.week.previousWeek));
    await fireEvent.press(screen.getByLabelText(t.week.nextWeek));
    expect(props.onMoveWeek).toHaveBeenNthCalledWith(1, -1);
    expect(props.onMoveWeek).toHaveBeenNthCalledWith(2, 1);
  });

  it('picks a date from the range, past ones included (§43)', async () => {
    const { props } = await show();
    await fireEvent.press(screen.getByTestId('week-range'));
    expect(screen.getByText(t.calendarSheet.title)).toBeOnTheScreen();

    await fireEvent.press(screen.getByLabelText(t.calendarSheet.previousMonth));
    await fireEvent.press(screen.getByTestId('day-2026-09-01'));
    await fireEvent.press(screen.getByText(t.calendarSheet.confirm));
    expect(props.onPickDate).toHaveBeenCalledWith('2026-09-01');
    expect(screen.queryByText(t.calendarSheet.title)).toBeNull();
  });

  it('offers "Semana atual" on another week (§43, D4)', async () => {
    const { props } = await show({
      week: { start: '2026-10-19', end: '2026-10-25' },
      isCurrentWeek: false,
    });
    expect(screen.getByText('19 – 25 out. 2026')).toBeOnTheScreen();
    expect(screen.getByText(t.week.currentWeek)).toBeOnTheScreen();

    await fireEvent.press(screen.getByLabelText('Voltar para a semana atual'));
    expect(props.onCurrentWeek).toHaveBeenCalled();
  });

  it('shows a swap on both of its days, the swap lesson as "Aula da troca" (S-15)', async () => {
    const swap = makeSubstitution({
      id: 'swap',
      status: 'CONFIRMED',
      type: 'CLASS_SWAP',
      date: '2026-10-13',
      substituteId: 'u-bia',
      substituteName: 'Bia Teste',
      classSwap: {
        offeringId: 'k-2a__s-fis',
        subjectId: 's-fis',
        subjectName: 'Física I',
        date: '2026-10-16',
        timeSlots: [slot(4, '10:20', '11:10')],
      },
    });
    const { props } = await show({ state: ready([swap]) });

    expect(screen.getByText('Ter, 13/10 · 08:20–09:10')).toBeOnTheScreen();
    expect(screen.getByText('Aula da troca · Sex, 16/10 · 10:20–11:10')).toBeOnTheScreen();
    await fireEvent.press(
      screen.getByLabelText(
        t.week.swapCardLabel(
          'Ana Teste',
          'Bia Teste',
          'Sex, 16/10',
          '10:20–11:10',
          'Confirmada',
          false,
        ),
      ),
    );
    expect(props.onOpen).toHaveBeenCalledWith('swap');
  });

  it('filters the swap-lesson card by the swap subject, the one it shows (§50)', async () => {
    const swap = makeSubstitution({
      id: 'swap',
      status: 'CONFIRMED',
      type: 'CLASS_SWAP',
      date: '2026-10-13',
      subjectId: 's-mat',
      substituteId: 'u-bia',
      substituteName: 'Bia Teste',
      classSwap: {
        offeringId: 'k-2a__s-fis',
        subjectId: 's-fis',
        subjectName: 'Física I',
        date: '2026-10-16',
        timeSlots: [slot(4, '10:20', '11:10')],
      },
    });
    await show({ state: ready([swap]), filters: { ...NO_FILTERS, subjectId: 's-fis' } });

    expect(screen.getByTestId('substitution-swap-swap')).toBeOnTheScreen();
    expect(screen.queryByTestId('substitution-swap')).toBeNull();
    expect(screen.queryByText('TERÇA · 13/10')).toBeNull();
  });

  it('shows the loading state', async () => {
    await show({ state: { status: 'loading' } });
    expect(screen.getByText(t.states.loading)).toBeOnTheScreen();
  });

  it('shows the error with a retry', async () => {
    const { props } = await show({ state: { status: 'error', code: 'firestore/unavailable' } });
    expect(screen.getByText('ERR-WEEK-firestore/unavailable')).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.states.retry));
    expect(props.onRetry).toHaveBeenCalled();
  });

  it('shows the empty state with the action to create one', async () => {
    const { props } = await show();
    expect(screen.getByText(t.week.emptyTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getAllByText(t.screens.newSubstitution)[0]!);
    expect(props.onNew).toHaveBeenCalled();
  });

  it('shows the offline banner', async () => {
    await show({ offline: true });
    expect(screen.getByText(t.offline.banner)).toBeOnTheScreen();
  });

  it('groups by day, marks today and opens a card', async () => {
    const { props } = await show({ state: ready([waiting, undefinedSubstitute, confirmed]) });
    expect(screen.getByText('TERÇA · 13/10')).toBeOnTheScreen();
    expect(screen.getByText(t.week.today)).toBeOnTheScreen();
    expect(screen.getByText('QUARTA · 14/10')).toBeOnTheScreen();
    expect(screen.getByText('Ter, 13/10 · 08:20–10:00')).toBeOnTheScreen();
    expect(screen.getByText(t.week.noSubstitute)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('substitution-confirmed'));
    expect(props.onOpen).toHaveBeenCalledWith('confirmed');
  });

  it('marks a card with "Revisão necessária", also for screen readers (M-12)', async () => {
    await show({ state: ready([{ ...confirmed, reviewRequired: true }]) });
    expect(screen.getByText(t.review.badge)).toBeOnTheScreen();
    expect(screen.getByTestId('substitution-confirmed')).toHaveAccessibleName(
      /Confirmada, Revisão necessária/,
    );
  });

  it('leaves out the strips when nothing waits for the user', async () => {
    await show({ state: ready([confirmed]) });
    expect(screen.queryByText(t.week.answerNow)).toBeNull();
    expect(screen.queryByText(t.week.reviewNow)).toBeNull();
  });

  it('counts what waits for the user in every week and opens the oldest (M6-6)', async () => {
    const lastWeek = { ...waiting, id: 'last-week', date: '2026-10-07' };
    const { props } = await show({
      state: ready([confirmed, waiting]),
      awaiting: [lastWeek, waiting],
    });
    expect(screen.getByText(t.week.awaiting(2))).toBeOnTheScreen();
    expect(screen.getByTestId('substitution-waiting')).toHaveAccessibleName(/aguarda sua resposta/);
    await fireEvent.press(screen.getByText(t.week.answerNow));
    expect(props.onOpen).toHaveBeenCalledWith('last-week');
  });

  it('counts the requests that need a review, in any week (M-12, M6-6)', async () => {
    const flagged = { ...confirmed, id: 'flagged', date: '2026-10-28', reviewRequired: true };
    const { props } = await show({ toReview: [flagged] });
    expect(screen.getByText(t.week.toReview(1))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.week.reviewNow));
    expect(props.onOpen).toHaveBeenCalledWith('flagged');
  });

  it('narrows to "Minhas" and back to "Todas" (§49)', async () => {
    const { props } = await show({ state: ready([confirmed, waiting]) });
    await fireEvent.press(screen.getByText(t.week.mine));
    expect(props.onChangeFilters).toHaveBeenCalledWith({ ...NO_FILTERS, teacherId: 'u-me' });
  });

  it('lists only the substitutions of the user under "Minhas"', async () => {
    const mine = { ...confirmed, id: 'mine', participantIds: ['u-me', 'u-bia'] };
    await show({
      state: ready([confirmed, mine]),
      filters: { ...NO_FILTERS, teacherId: 'u-me' },
    });
    expect(screen.getByRole('radio', { name: t.week.mine })).toBeChecked();
    expect(screen.getByTestId('substitution-mine')).toBeOnTheScreen();
    expect(screen.queryByTestId('substitution-confirmed')).toBeNull();
    expect(screen.getByText(t.week.filters(0))).toBeOnTheScreen();
  });

  it('shows the applied filters as chips that remove themselves', async () => {
    const filters = { ...NO_FILTERS, courseId: 'c-alfa', statuses: ['CONFIRMED'] as const };
    const { props } = await show({
      state: ready([confirmed, undefinedSubstitute]),
      filters: { ...filters, statuses: [...filters.statuses] },
      labels: { course: 'Curso Técnico Alfa' },
    });
    expect(screen.getByText(t.week.filters(2))).toBeOnTheScreen();
    expect(screen.getByTestId('substitution-confirmed')).toBeOnTheScreen();
    expect(screen.queryByTestId('substitution-open')).toBeNull();

    await fireEvent.press(screen.getByLabelText(t.week.removeFilter('Curso Técnico Alfa')));
    expect(props.onChangeFilters).toHaveBeenCalledWith({
      ...NO_FILTERS,
      statuses: ['CONFIRMED'],
    });
    await fireEvent.press(screen.getByTestId('open-filters'));
    expect(props.onOpenFilters).toHaveBeenCalled();
  });

  it('says when nothing of the week matches the filters, with "Limpar filtros"', async () => {
    const { props } = await show({
      state: ready([confirmed]),
      filters: { ...NO_FILTERS, statuses: ['COMPLETED'] },
    });
    expect(screen.getByText(t.week.filteredTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.week.clearFilters));
    expect(props.onChangeFilters).toHaveBeenCalledWith(NO_FILTERS);
  });

  it('marks an open one with a past date as "Data passada" only for an ADMIN (R-05, M6-1)', async () => {
    const late = { ...waiting, id: 'late', date: '2026-10-12' };
    await show({ state: ready([late]), today: '2026-10-13' });
    expect(screen.queryByText(t.week.overdue)).toBeNull();

    await show({ state: ready([late]), today: '2026-10-13', isAdmin: true });
    expect(screen.getByText(t.week.overdue)).toBeOnTheScreen();
    expect(screen.getByTestId('substitution-late')).toHaveAccessibleName(/Data passada/);
  });

  it('names a deactivated teacher with "(cadastro inativo)", also for screen readers (§8)', async () => {
    await show({ state: ready([confirmed]), inactiveIds: new Set(['u-bia']) });
    expect(screen.getByText('Ana Teste → Bia Teste (cadastro inativo)')).toBeOnTheScreen();
    expect(screen.getByTestId('substitution-confirmed')).toHaveAccessibleName(
      /para Bia Teste \(cadastro inativo\)/,
    );
  });

  it('says when push is off, with "Ativar" and a "×" that hides it (M7-5)', async () => {
    const notificationsOff = { onEnable: jest.fn(), onDismiss: jest.fn() };
    await show({ notificationsOff });
    expect(screen.getByText(t.push.offText)).toBeOnTheScreen();

    await fireEvent.press(screen.getByText(t.push.enable));
    expect(notificationsOff.onEnable).toHaveBeenCalled();
    await fireEvent.press(screen.getByLabelText(t.push.dismiss));
    expect(notificationsOff.onDismiss).toHaveBeenCalled();
  });

  it('writes the calendar notes of the week', async () => {
    await show({
      events: [
        holiday(),
        holiday({
          id: 'e-2',
          type: 'SCHOOL_SATURDAY',
          startDate: '2026-10-17',
          endDate: '2026-10-17',
          description: 'Reposição',
          followsWeekday: 'MONDAY',
        }),
      ],
    });
    expect(screen.getByText('Qui, 15/10: Feriado · Feriado fictício')).toBeOnTheScreen();
    expect(
      screen.getByText('Sáb, 17/10: Sábado letivo · segue a grade de segunda'),
    ).toBeOnTheScreen();
  });
});

describe('timeText', () => {
  it('lists up to two ranges and counts the rest', () => {
    const slots = [slot(1, '07:30', '08:20'), slot(3, '09:10', '10:00'), slot(4, '10:20', '11:10')];
    expect(timeText({ timeSlots: slots.slice(1) })).toBe('09:10–10:00 · 10:20–11:10');
    expect(timeText({ timeSlots: slots })).toBe('07:30–08:20 +2 períodos');
  });
});
