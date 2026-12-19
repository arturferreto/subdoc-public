import { useRouter } from 'expo-router';
import { useState } from 'react';

import { NO_FILTERS } from '@/domain/policies/substitution-filters';
import { weekEvents } from '@/domain/policies/week-agenda';
import { todayIn } from '@/domain/time/month-grid';
import { addWeeks, weekOf, type Week } from '@/domain/time/week';
import { useActionStrips } from '@/presentation/hooks/useActionStrips';
import { useInactive } from '@/presentation/hooks/useInactive';
import { useNotificationsOffStrip } from '@/presentation/hooks/useNotificationsAllowed';
import { useNow } from '@/presentation/hooks/useNow';
import { useLiveList } from '@/presentation/hooks/useLiveList';
import { useWeekSubstitutions } from '@/presentation/hooks/useWeekSubstitutions';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe } from '@/presentation/session/SessionContext';
import { FiltersSheet, type FilterLabels } from '@/presentation/screens/filters/FiltersSheet';
import { RecordChoiceSheet } from '@/presentation/screens/leave/RecordChoiceSheet';
import { useIsOnline } from '@/services/connectivity';
import { openNotificationSettings } from '@/services/push';

import { WeekScreen } from './WeekScreen';

export function WeekRoute() {
  const me = useMe();
  const router = useRouter();
  const online = useIsOnline();
  const { calendarEvents } = useRepositories();
  const now = useNow();
  const current = weekOf(now);
  const [picked, setPicked] = useState<Week | null>(null);
  const week = picked ?? current;
  const { state, retry } = useWeekSubstitutions(week.start);
  const { awaiting, toReview } = useActionStrips(me?.id ?? '');
  const show = (target: Week) => setPicked(target.start === current.start ? null : target);
  const [filters, setFilters] = useState(NO_FILTERS);
  const [labels, setLabels] = useState<FilterLabels>({});
  const [filtering, setFiltering] = useState(false);
  const [choosing, setChoosing] = useState(false);
  const isAdmin = me?.role === 'ADMIN';
  const inactive = useInactive();
  const notificationsOff = useNotificationsOffStrip();
  const { state: events } = useLiveList(calendarEvents, true);

  return (
    <>
      <WeekScreen
        state={state}
        events={events.status === 'ready' ? weekEvents(events.items, week) : []}
        week={week}
        isCurrentWeek={week.start === current.start}
        onMoveWeek={(amount) => show(addWeeks(week, amount))}
        onCurrentWeek={() => setPicked(null)}
        onPickDate={(date) => show(weekOf(new Date(`${date}T12:00:00Z`)))}
        today={todayIn(now)}
        awaiting={awaiting}
        toReview={toReview}
        filters={filters}
        labels={labels}
        meId={me?.id ?? ''}
        isAdmin={isAdmin}
        onChangeFilters={setFilters}
        onOpenFilters={() => setFiltering(true)}
        inactiveIds={inactive.teachers}
        notificationsOff={
          notificationsOff.shown
            ? { onEnable: openNotificationSettings, onDismiss: notificationsOff.dismiss }
            : null
        }
        offline={!online}
        onOpen={(id) => router.push({ pathname: '/substitutions/[id]', params: { id } })}
        onNew={() => setChoosing(true)}
        onRetry={retry}
      />
      {filtering ? (
        <FiltersSheet
          value={filters}
          scope="week"
          today={todayIn(now)}
          isAdmin={isAdmin}
          onApply={(next, nextLabels) => {
            setFilters(next);
            setLabels(nextLabels);
            setFiltering(false);
          }}
          onClose={() => setFiltering(false)}
        />
      ) : null}
      {choosing ? <RecordChoiceSheet isAdmin={isAdmin} onClose={() => setChoosing(false)} /> : null}
    </>
  );
}
