import type {
  CalendarEvent,
  CalendarEventChanges,
  CalendarEventInput,
  CalendarEventType,
  Weekday,
} from '@/domain/models/academic';
import type { YearMonth } from '@/domain/time/month-grid';
import { isSaturday, validateEventDates } from '@/domain/validation/calendar-form';
import type { DayAvailability } from '@/presentation/components';
import { formatDayMonth } from '@/presentation/format/date-time';
import { matchesQuery } from '@/presentation/format/text-search';
import { messageForCode, t } from '@/presentation/i18n';
import type {
  CatalogFormSpec,
  FieldErrors,
} from '@/presentation/screens/catalog/useCatalogFormModel';

export const MAX_DESCRIPTION = 120;

export type CalendarFilter = 'ALL' | CalendarEventType;

export type EventValues = {
  type: CalendarEventType;
  start: string | null;
  end: string | null;
  description: string;
  follows: Weekday | null;
};

function covers(event: CalendarEvent, date: string): boolean {
  return event.startDate <= date && date <= event.endDate;
}

export function eventTitle(event: Pick<CalendarEvent, 'type' | 'startDate' | 'endDate'>): string {
  const when =
    event.startDate === event.endDate
      ? formatDayMonth(event.startDate)
      : `${formatDayMonth(event.startDate)} – ${formatDayMonth(event.endDate)}`;
  return `${when} · ${t.calendar.type[event.type]}`;
}

export function eventSubtitle(event: CalendarEvent): string {
  return event.type === 'SCHOOL_SATURDAY' && event.followsWeekday
    ? `${event.description} · ${t.calendar.follows(t.calendar.weekdaysLong[event.followsWeekday])}`
    : event.description;
}

export function yearEvents(
  events: readonly CalendarEvent[],
  year: number,
  filter: CalendarFilter,
  showInactive: boolean,
  query = '',
): CalendarEvent[] {
  return events
    .filter((event) => event.startDate.slice(0, 4) <= String(year))
    .filter((event) => event.endDate.slice(0, 4) >= String(year))
    .filter((event) => filter === 'ALL' || event.type === filter)
    .filter((event) => showInactive || event.isActive)
    .filter((event) => matchesQuery(query, event.description))
    .sort((a, b) => a.startDate.localeCompare(b.startDate));
}

export function eventDayState(
  type: CalendarEventType,
  events: readonly CalendarEvent[],
  selfId: string | null,
): (date: string) => DayAvailability {
  const others = events.filter((event) => event.isActive && event.id !== selfId);
  const saturdayOn = (date: string) =>
    others.find((event) => event.type === 'SCHOOL_SATURDAY' && covers(event, date));
  return (date) => {
    const saturday = saturdayOn(date);
    if (type !== 'SCHOOL_SATURDAY') {
      return saturday
        ? { kind: 'unavailable', reason: t.calendar.saturdayTaken(saturday.description) }
        : { kind: 'available' };
    }
    if (!isSaturday(date)) {
      return { kind: 'unavailable', reason: t.calendar.onlySaturdaysReason };
    }
    if (saturday) {
      return { kind: 'unavailable', reason: t.calendar.saturdayTaken(saturday.description) };
    }
    const blocking = others.find(
      (event) => event.type !== 'SCHOOL_SATURDAY' && covers(event, date),
    );
    return blocking
      ? {
          kind: 'holiday',
          reason: t.calendar.holidayReason(t.calendar.type[blocking.type], blocking.description),
        }
      : { kind: 'available' };
  };
}

export function isRanged(values: Pick<EventValues, 'type' | 'start' | 'end'>): boolean {
  return (
    values.type === 'RECESS' ||
    (values.type === 'HOLIDAY' && values.end !== null && values.end !== values.start)
  );
}

export function eventSpec(
  year: number,
): CatalogFormSpec<CalendarEvent, EventValues, CalendarEventInput, CalendarEventChanges> {
  const conflict = { field: 'start' as const, message: t.calendar.conflict };
  const duplicate = messageForCode('DUPLICATE_RESOURCE');
  return {
    empty: { type: 'HOLIDAY', start: null, end: null, description: '', follows: null },
    valuesOf: (event) => ({
      type: event.type,
      start: event.startDate,
      end: event.endDate,
      description: event.description,
      follows: event.followsWeekday,
    }),
    validate(values) {
      const dates = validateEventDates(
        isRanged(values) ? 'RECESS' : values.type,
        values.start,
        values.end,
        year,
      );
      const errors: FieldErrors<EventValues> = {};
      const message = (error: string | undefined) =>
        error === 'required'
          ? t.catalog.errors.required
          : error === 'out-of-year'
            ? t.calendar.errors.outOfYear(year)
            : error === 'end-out-of-range'
              ? t.calendar.errors.endTooFar
              : error === 'end-before-start'
                ? t.calendar.errors.endBeforeStart
                : error === 'not-saturday'
                  ? t.calendar.errors.notSaturday
                  : null;
      const start = message(dates.start);
      const end = message(dates.end);
      if (start) errors.start = start;
      if (end) errors.end = end;
      const description = values.description.trim();
      if (!description) errors.description = t.catalog.errors.required;
      else if ([...description].length > MAX_DESCRIPTION) {
        errors.description = t.catalog.errors.tooLong(MAX_DESCRIPTION);
      }
      if (values.type === 'SCHOOL_SATURDAY' && !values.follows) {
        errors.follows = t.catalog.errors.required;
      }
      return errors;
    },
    toInput: (values) => ({
      type: values.type,
      startDate: values.start ?? '',
      endDate: (isRanged(values) ? values.end : values.start) ?? '',
      description: values.description,
      followsWeekday: values.type === 'SCHOOL_SATURDAY' ? values.follows : null,
    }),
    toChanges(changed, isActive) {
      return {
        ...(changed.start ? { startDate: changed.start } : {}),
        ...(changed.end ? { endDate: changed.end } : {}),
        ...(changed.description !== undefined ? { description: changed.description } : {}),
        ...(changed.follows !== undefined ? { followsWeekday: changed.follows } : {}),
        ...(isActive !== undefined ? { isActive } : {}),
      };
    },
    fieldError(apiField, code) {
      switch (apiField) {
        case 'start_date':
          return {
            field: 'start',
            message:
              code === 'SCHOOL_SATURDAY_NOT_SATURDAY'
                ? t.calendar.errors.notSaturday
                : t.calendar.errors.outOfYear(year),
          };
        case 'end_date':
          return {
            field: 'end',
            message:
              code === 'START_NOT_BEFORE_END'
                ? t.calendar.errors.endBeforeStart
                : t.calendar.errors.endTooFar,
          };
        case 'description':
          return { field: 'description', message: t.catalog.errors.tooLong(MAX_DESCRIPTION) };
        case 'follows_weekday':
          return { field: 'follows', message: t.catalog.errors.required };
        default:
          return null;
      }
    },
    problemField: (code) => (code === 'ACADEMIC_TERM_CONFLICT' ? conflict : null),
    nameOf: (values) => values.description.trim(),
    duplicateOf: () => null,
    duplicateField: 'start',
    texts: {
      ...t.calendar,
      duplicateField: duplicate,
      duplicate,
      duplicateOf: () => duplicate,
      duplicateOfInactive: () => duplicate,
    },
  };
}

export function eventLegend(
  type: CalendarEventType,
  events: readonly CalendarEvent[],
  selfId: string | null,
): (month: YearMonth) => readonly string[] {
  return ({ year, month }) => {
    const first = `${year}-${String(month).padStart(2, '0')}-01`;
    const last = `${year}-${String(month).padStart(2, '0')}-31`;
    const lines = events
      .filter((event) => event.isActive && event.id !== selfId)
      .filter((event) => event.startDate <= last && event.endDate >= first)
      .sort((a, b) => a.startDate.localeCompare(b.startDate))
      .map((event) =>
        t.calendar.legendLine(
          eventTitle(event).split(' · ')[0]!,
          t.calendar.type[event.type],
          event.description,
        ),
      );
    return type === 'SCHOOL_SATURDAY' ? [t.calendar.legendStruck, ...lines] : lines;
  };
}
