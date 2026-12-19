import { Stack, useLocalSearchParams, useRouter } from 'expo-router';
import type { LucideIcon } from 'lucide-react-native';
import CalendarCheck from 'lucide-react-native/icons/calendar-check';
import CalendarDays from 'lucide-react-native/icons/calendar-days';
import PartyPopper from 'lucide-react-native/icons/party-popper';
import Pause from 'lucide-react-native/icons/pause';
import { useState } from 'react';
import { ActivityIndicator, ScrollView, StyleSheet, View } from 'react-native';

import type { CalendarEvent, CalendarEventType, Weekday } from '@/domain/models/academic';
import { monthOf, todayIn } from '@/domain/time/month-grid';
import {
  AppText,
  Button,
  DateField,
  FilterChips,
  HeaderTextButton,
  ListCard,
  ListRow,
  OfflineBanner,
  SegmentedControl,
  StateBlock,
  StateScreen,
  SwitchRow,
  TextField,
  useToast,
  YearSwitcher,
} from '@/presentation/components';
import { useLiveList, type LiveListState } from '@/presentation/hooks/useLiveList';
import { t } from '@/presentation/i18n';
import { canAccessManagement } from '@/presentation/navigation/guards';
import { CatalogFormScreen } from '@/presentation/screens/catalog/CatalogFormScreen';
import { useHighlight } from '@/presentation/screens/catalog/routes';
import {
  useCatalogFormModel,
  type CatalogFormModel,
} from '@/presentation/screens/catalog/useCatalogFormModel';
import { NoPermissionScreen } from '@/presentation/screens/users/routes';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe, useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { flaggedHistory } from '@/presentation/navigation/routes';
import { useIsOnline } from '@/services/connectivity';

import { YEAR_RANGE, yearParam } from './years';
import {
  eventDayState,
  eventLegend,
  isRanged,
  eventSpec,
  eventSubtitle,
  eventTitle,
  MAX_DESCRIPTION,
  yearEvents,
  type CalendarFilter,
  type EventValues,
} from './calendar';

const typeIcons: Record<CalendarEventType, LucideIcon> = {
  HOLIDAY: PartyPopper,
  RECESS: Pause,
  SCHOOL_SATURDAY: CalendarCheck,
};

const FILTERS: readonly CalendarFilter[] = ['ALL', 'HOLIDAY', 'RECESS', 'SCHOOL_SATURDAY'];
const TYPES: readonly CalendarEventType[] = ['HOLIDAY', 'RECESS', 'SCHOOL_SATURDAY'];
const WEEKDAYS: readonly Weekday[] = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'];

export interface CalendarScreenProps {
  state: LiveListState<CalendarEvent>;
  year: number;
  onYearChange: (year: number) => void;
  filter: CalendarFilter;
  onFilterChange: (filter: CalendarFilter) => void;
  showInactive: boolean;
  onShowInactiveChange: (value: boolean) => void;
  offline: boolean;
  highlightId: string | null;
  onOpen: (id: string) => void;
  onAdd: () => void;
  onRetry: () => void;
}

export function CalendarScreen({
  state,
  year,
  onYearChange,
  filter,
  onFilterChange,
  showInactive,
  onShowInactiveChange,
  offline,
  highlightId,
  onOpen,
  onAdd,
  onRetry,
}: CalendarScreenProps) {
  if (state.status === 'error') {
    return (
      <View style={styles.screen}>
        <StateBlock
          kind="error"
          title={t.states.errorTitle}
          code={`ERR-CALENDAR-${state.code}`}
          actionLabel={t.states.retry}
          onAction={onRetry}
        />
      </View>
    );
  }
  const all = state.status === 'ready' ? yearEvents(state.items, year, 'ALL', true) : [];
  const shown = state.status === 'ready' ? yearEvents(state.items, year, filter, showInactive) : [];

  function body() {
    if (state.status === 'loading') {
      return (
        <View style={styles.loading} accessibilityLiveRegion="polite">
          <ActivityIndicator color={theme.color.action.primary} />
          <AppText variant="bodySm" tone="secondary">
            {t.states.loading}
          </AppText>
        </View>
      );
    }
    if (all.length === 0) {
      return (
        <StateBlock
          kind="empty"
          icon={CalendarDays}
          title={t.calendar.emptyTitle(year)}
          description={t.calendar.emptyText}
          actions={<Button compact label={t.calendar.add} onPress={onAdd} disabled={offline} />}
        />
      );
    }
    if (shown.length === 0) {
      return (
        <StateBlock
          kind="empty"
          title={t.calendar.noResultsTitle}
          actionLabel={t.calendar.filters.ALL}
          onAction={() => onFilterChange('ALL')}
        />
      );
    }
    return (
      <ListCard>
        {shown.map((event) => (
          <ListRow
            key={event.id}
            testID={`event-${event.id}`}
            icon={typeIcons[event.type]}
            title={eventTitle(event)}
            subtitle={eventSubtitle(event)}
            inactive={!event.isActive}
            inactiveLabel={t.catalog.inactive}
            highlighted={event.id === highlightId}
            onPress={() => onOpen(event.id)}
          />
        ))}
      </ListCard>
    );
  }

  return (
    <View style={styles.screen}>
      {offline ? <OfflineBanner /> : null}
      <ScrollView contentContainerStyle={styles.content}>
        <YearSwitcher
          year={year}
          onChange={onYearChange}
          previousLabel={t.terms.previousYear}
          nextLabel={t.terms.nextYear}
          min={YEAR_RANGE.min}
          max={YEAR_RANGE.max}
        />
        {all.length > 0 ? (
          <>
            <FilterChips
              label={t.calendar.typeLabel}
              options={FILTERS.map((value) => ({ value, label: t.calendar.filters[value] }))}
              value={filter}
              onChange={onFilterChange}
            />
            <SwitchRow
              testID="show-inactive"
              label={t.catalog.showInactive}
              value={showInactive}
              onValueChange={onShowInactiveChange}
            />
          </>
        ) : null}
        {body()}
      </ScrollView>
    </View>
  );
}

export function CalendarRoute() {
  const me = useMe();
  const router = useRouter();
  const online = useIsOnline();
  const allowed = canAccessManagement(me);
  const { calendarEvents } = useRepositories();
  const { state, retry } = useLiveList(calendarEvents, allowed);
  const highlightId = useHighlight();
  const params = useLocalSearchParams<{ year?: string }>();
  const [filter, setFilter] = useState<CalendarFilter>('ALL');
  const [showInactive, setShowInactive] = useState(false);
  if (!allowed) return <NoPermissionScreen />;

  const year = yearParam(params.year);
  const openNew = () =>
    router.push({ pathname: '/management/calendar/new', params: { year: String(year) } });

  return (
    <>
      <Stack.Screen
        options={{
          title: t.calendar.title(year),
          headerRight: () => (
            <HeaderTextButton label={`+ ${t.calendar.add}`} onPress={openNew} disabled={!online} />
          ),
        }}
      />
      <CalendarScreen
        state={state}
        year={year}
        onYearChange={(next) => router.setParams({ year: String(next) })}
        filter={filter}
        onFilterChange={setFilter}
        showInactive={showInactive}
        onShowInactiveChange={setShowInactive}
        offline={!online}
        highlightId={highlightId}
        onOpen={(id) => router.push({ pathname: '/management/calendar/[id]', params: { id } })}
        onAdd={openNew}
        onRetry={retry}
      />
    </>
  );
}

function EventFields({
  model,
  mode,
  year,
  events,
}: {
  model: CatalogFormModel<CalendarEvent, EventValues>;
  mode: 'create' | 'edit';
  year: number;
  events: readonly CalendarEvent[];
}) {
  const { values, errors } = model;
  const today = todayIn();
  const sheet = {
    today,
    texts: t.calendarSheet,
    dayState: eventDayState(values.type, events, model.base?.id ?? null),
    legend: eventLegend(values.type, events, model.base?.id ?? null),
  };
  const opening =
    values.start !== null
      ? monthOf(values.start)
      : today.startsWith(String(year))
        ? monthOf(today)
        : { year, month: 1 };
  const base = model.base;
  const ranged =
    values.type === 'RECESS' ||
    (base !== null && isRanged({ type: base.type, start: base.startDate, end: base.endDate }));
  const setStart = (date: string) => {
    model.setField('start', date);
    if (!ranged) model.setField('end', date);
  };

  return (
    <>
      <View style={styles.group}>
        <AppText variant="labelMd">{t.calendar.typeLabel}</AppText>
        <SegmentedControl<CalendarEventType>
          label={t.calendar.typeLabel}
          value={values.type}
          onChange={(type) => {
            model.setField('type', type);
            if (type !== 'RECESS' && values.start) model.setField('end', values.start);
          }}
          options={TYPES.map((type) => ({
            value: type,
            label: t.calendar.type[type],
            disabled: mode === 'edit' && type !== values.type,
          }))}
        />
        {mode === 'edit' ? (
          <AppText variant="bodySm" tone="secondary">
            {t.calendar.typeLocked}
          </AppText>
        ) : null}
      </View>
      <DateField
        {...sheet}
        testID="event-start"
        label={ranged ? t.calendar.startLabel : t.calendar.dateLabel}
        value={values.start}
        placeholder={t.calendarSheet.placeholder}
        initialMonth={opening}
        onChange={setStart}
        error={errors.start}
        helper={values.type === 'SCHOOL_SATURDAY' ? t.calendar.saturdaysOnly : null}
      />
      {ranged ? (
        <DateField
          {...sheet}
          testID="event-end"
          label={t.calendar.endLabel}
          value={values.end}
          placeholder={t.calendarSheet.placeholder}
          initialMonth={values.end ? monthOf(values.end) : opening}
          onChange={(date) => model.setField('end', date)}
          error={errors.end}
        />
      ) : null}
      {values.type === 'SCHOOL_SATURDAY' ? (
        <View style={styles.group}>
          <AppText variant="labelMd">{t.calendar.followsLabel}</AppText>
          <SegmentedControl<Weekday | ''>
            label={t.calendar.followsLabel}
            value={values.follows ?? ''}
            onChange={(weekday) => model.setField('follows', weekday || null)}
            options={WEEKDAYS.map((weekday) => ({
              value: weekday,
              label: t.calendar.weekdaysShort[weekday],
            }))}
          />
          {errors.follows ? (
            <AppText variant="bodySm" tone="error">
              {errors.follows}
            </AppText>
          ) : null}
        </View>
      ) : null}
      <TextField
        testID="event-description"
        label={t.calendar.descriptionLabel}
        value={values.description}
        onChangeText={(text) => model.setField('description', text)}
        error={errors.description}
        inputProps={{ autoCapitalize: 'sentences', maxLength: MAX_DESCRIPTION }}
      />
    </>
  );
}

function EventFormRoute({ mode, id }: { mode: 'create' | 'edit'; id: string | null }) {
  const me = useMe();
  const router = useRouter();
  const showToast = useToast();
  const session = useSessionService();
  const online = useIsOnline();
  const allowed = canAccessManagement(me);
  const params = useLocalSearchParams<{ year?: string }>();
  const { calendarEvents } = useRepositories();
  const { state, retry } = useLiveList(calendarEvents, allowed);
  const events = state.status === 'ready' ? state.items : [];
  const item = id ? (events.find((event) => event.id === id) ?? null) : null;
  const year = item ? Number(item.startDate.slice(0, 4)) : yearParam(params.year);
  const spec = eventSpec(year);
  const model = useCatalogFormModel({
    mode,
    item,
    items: events,
    spec,
    repository: calendarEvents,
    onDone: (toast, savedId) => {
      router.dismissTo({
        pathname: '/management/calendar',
        params: { year: String(year), ...(savedId ? { highlight: savedId } : {}) },
      });
      if (toast) showToast(toast);
    },
    onOpenExisting: () => undefined,
    onSessionError: (error) => session.handleApiError(error),
  });

  if (!allowed) return <NoPermissionScreen />;
  if (mode === 'edit') {
    if (state.status === 'error') {
      return (
        <StateScreen
          kind="error"
          title={t.states.errorTitle}
          code={`ERR-CALENDAR-${state.code}`}
          actionLabel={t.states.retry}
          onAction={retry}
        />
      );
    }
    if (state.status === 'ready' && !item) {
      return <StateScreen kind="empty" title={t.catalog.notFoundTitle} />;
    }
    if (!model.base) return <StateScreen kind="empty" title={t.states.loading} />;
  }

  return (
    <CatalogFormScreen
      mode={mode}
      model={model}
      name={model.base?.description ?? ''}
      texts={t.calendar}
      offline={!online}
      onViewFlagged={() => router.navigate(flaggedHistory())}
    >
      <EventFields model={model} mode={mode} year={year} events={events} />
    </CatalogFormScreen>
  );
}

export function NewCalendarEventRoute() {
  return <EventFormRoute mode="create" id={null} />;
}

export function EditCalendarEventRoute() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return <EventFormRoute mode="edit" id={id ?? null} />;
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[3], flexGrow: 1 },
  group: { gap: theme.space[2] },
  loading: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingVertical: theme.space[6],
    justifyContent: 'center',
  },
});
