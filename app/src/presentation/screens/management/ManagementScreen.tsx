import { useRouter } from 'expo-router';
import CalendarClock from 'lucide-react-native/icons/calendar-clock';
import CalendarDays from 'lucide-react-native/icons/calendar-days';
import CalendarRange from 'lucide-react-native/icons/calendar-range';
import Clock from 'lucide-react-native/icons/clock';
import Download from 'lucide-react-native/icons/download';
import GraduationCap from 'lucide-react-native/icons/graduation-cap';
import Layers from 'lucide-react-native/icons/layers';
import School from 'lucide-react-native/icons/school';
import Upload from 'lucide-react-native/icons/upload';
import Users from 'lucide-react-native/icons/users';
import { ScrollView, StyleSheet } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { AppText, ListCard, ListRow, SectionHeader } from '@/presentation/components';
import type { HistoryPreset } from '@/domain/policies/substitution-filters';
import { todayIn } from '@/domain/time/month-grid';
import { useLiveList, type LiveListState } from '@/presentation/hooks/useLiveList';
import { useNow } from '@/presentation/hooks/useNow';
import { useUsers, type UsersState } from '@/presentation/hooks/useUsers';
import { t } from '@/presentation/i18n';
import { canAccessManagement } from '@/presentation/navigation/guards';
import { presetHistory } from '@/presentation/navigation/routes';
import { NoPermissionScreen } from '@/presentation/screens/users/routes';

import { HubOverview, useHubOverview, type OverviewState } from './HubOverview';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';

type Activatable = { isActive: boolean };

export type HubDestination =
  | 'users'
  | 'courses'
  | 'classes'
  | 'subjects'
  | 'timeSlots'
  | 'timetable'
  | 'terms'
  | 'calendar'
  | 'import'
  | 'export';

export interface ManagementHubProps {
  usersState: UsersState;
  coursesState: LiveListState<Activatable>;
  classesState: LiveListState<Activatable>;
  subjectsState: LiveListState<Activatable>;
  overview: OverviewState;
  onOpen: (destination: HubDestination) => void;
  onOpenPending: (preset: HistoryPreset) => void;
  onOpenDashboard: () => void;
  onRetryOverview: () => void;
}

function usersSummary(state: UsersState): string {
  if (state.status !== 'ready') {
    return t.management.usersHint;
  }
  const active = state.users.filter((user) => user.isActive).length;
  return t.management.usersSummary(active, state.users.length - active);
}

function activeSummary(
  state: LiveListState<Activatable>,
  summary: (n: number) => string,
  hint: string,
): string {
  return state.status === 'ready'
    ? summary(state.items.filter((item) => item.isActive).length)
    : hint;
}

export function ManagementHub({
  usersState,
  coursesState,
  classesState,
  subjectsState,
  overview,
  onOpen,
  onOpenPending,
  onOpenDashboard,
  onRetryOverview,
}: ManagementHubProps) {
  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView contentContainerStyle={styles.content}>
        <AppText variant="titleLg" accessibilityRole="header">
          {t.screens.management}
        </AppText>
        <HubOverview
          state={overview}
          onOpenPending={onOpenPending}
          onOpenTerms={() => onOpen('terms')}
          onOpenDashboard={onOpenDashboard}
          onRetry={onRetryOverview}
        />
        <SectionHeader title={t.management.people} />
        <ListCard>
          <ListRow
            testID="open-users"
            icon={Users}
            title={t.management.users}
            subtitle={usersSummary(usersState)}
            onPress={() => onOpen('users')}
          />
        </ListCard>
        <SectionHeader title={t.management.academicStructure} />
        <ListCard>
          <ListRow
            testID="open-courses"
            icon={GraduationCap}
            title={t.management.courses}
            subtitle={activeSummary(
              coursesState,
              t.management.coursesSummary,
              t.management.coursesHint,
            )}
            onPress={() => onOpen('courses')}
          />
          <ListRow
            testID="open-classes"
            icon={School}
            title={t.management.classes}
            subtitle={activeSummary(
              classesState,
              t.management.classesSummary,
              t.management.classesHint,
            )}
            onPress={() => onOpen('classes')}
          />
          <ListRow
            testID="open-subjects"
            icon={Layers}
            title={t.management.subjects}
            subtitle={activeSummary(
              subjectsState,
              t.management.subjectsSummary,
              t.management.subjectsHint,
            )}
            onPress={() => onOpen('subjects')}
          />
        </ListCard>
        <SectionHeader title={t.management.schedule} />
        <ListCard>
          <ListRow
            testID="open-time-slots"
            icon={Clock}
            title={t.management.timeSlots}
            subtitle={t.management.timeSlotsHint}
            onPress={() => onOpen('timeSlots')}
          />
          <ListRow
            testID="open-timetable"
            icon={CalendarClock}
            title={t.management.timetable}
            subtitle={t.management.timetableHint}
            onPress={() => onOpen('timetable')}
          />
          <ListRow
            testID="open-terms"
            icon={CalendarRange}
            title={t.management.terms}
            subtitle={t.management.termsHint}
            onPress={() => onOpen('terms')}
          />
          <ListRow
            testID="open-calendar"
            icon={CalendarDays}
            title={t.management.calendar}
            subtitle={t.management.calendarHint}
            onPress={() => onOpen('calendar')}
          />
        </ListCard>
        <SectionHeader title={t.management.data} />
        <ListCard>
          <ListRow
            testID="open-import"
            icon={Upload}
            title={t.imports.hubTitle}
            subtitle={t.imports.hubHint}
            onPress={() => onOpen('import')}
          />
          <ListRow
            testID="open-export"
            icon={Download}
            title={t.management.export}
            subtitle={t.management.exportHint}
            onPress={() => onOpen('export')}
          />
        </ListCard>
      </ScrollView>
    </SafeAreaView>
  );
}

const paths = {
  users: '/management/users',
  courses: '/management/courses',
  classes: '/management/classes',
  subjects: '/management/subjects',
  timeSlots: '/management/time-slots',
  timetable: '/management/timetable',
  terms: '/management/terms',
  calendar: '/management/calendar',
  import: '/management/import',
  export: '/management/export',
} as const;

function AdminManagement() {
  const router = useRouter();
  const { users, courses, classes, subjects } = useRepositories();
  const usersList = useUsers(users, true);
  const coursesList = useLiveList(courses, true);
  const classesList = useLiveList(classes, true);
  const subjectsList = useLiveList(subjects, true);
  const overview = useHubOverview(usersList.state, todayIn(useNow()));
  return (
    <ManagementHub
      usersState={usersList.state}
      coursesState={coursesList.state}
      classesState={classesList.state}
      subjectsState={subjectsList.state}
      overview={overview.state}
      onOpen={(destination) => router.push(paths[destination])}
      onOpenPending={(preset) => router.navigate(presetHistory(preset))}
      onOpenDashboard={() => router.push('/management/dashboard')}
      onRetryOverview={overview.retry}
    />
  );
}

export function ManagementScreen() {
  const me = useMe();
  return canAccessManagement(me) ? <AdminManagement /> : <NoPermissionScreen />;
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[3] },
});
