import { Stack } from 'expo-router';

import { needsTermsAcceptance } from '@/domain/models/terms';
import { useForegroundSessionChecks } from '@/presentation/hooks/useForegroundSessionChecks';
import { useRoleChangeToast } from '@/presentation/hooks/useRoleChangeToast';
import { useSessionReconnect } from '@/presentation/hooks/useSessionReconnect';
import { t } from '@/presentation/i18n';
import { DETAIL_ROUTE } from '@/presentation/navigation/routes';
import { PushOverlay } from '@/presentation/notifications/PushOverlay';
import { AppStartScreen } from '@/presentation/screens/auth/AppStartScreen';
import { useSessionService, useSessionState } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { appConfig } from '@/services/config';
import { useIsOnline } from '@/services/connectivity';

export function RootNavigator() {
  const session = useSessionService();
  const state = useSessionState();
  const signedIn = state.status === 'signedIn';
  const online = useIsOnline();
  useForegroundSessionChecks(session, signedIn);
  useSessionReconnect(session, state, online);
  useRoleChangeToast(signedIn ? state.me.role : null);

  if (state.status === 'checking' || state.status === 'checkFailed' || state.status === 'offline') {
    return (
      <AppStartScreen
        status={state.status}
        supportCode={state.status === 'checkFailed' ? state.supportCode : undefined}
        onRetry={() => void session.retryCheck()}
      />
    );
  }

  const termsPending = signedIn && needsTermsAcceptance(state.me.termsAcceptance);
  const prompting = signedIn && !termsPending && state.notificationPrompt;
  const inApp = signedIn && !termsPending && !state.notificationPrompt;

  return (
    <>
      <Stack
        screenOptions={{
          headerTintColor: theme.color.text.primary,
          headerTitleStyle: { fontFamily: theme.type.title.md.fontFamily },
          headerBackButtonDisplayMode: 'minimal',
          contentStyle: { backgroundColor: theme.color.bg.canvas },
        }}
      >
        <Stack.Protected guard={state.status === 'signedOut'}>
          <Stack.Screen name="(auth)/login" options={{ headerShown: false }} />
        </Stack.Protected>
        <Stack.Protected guard={state.status === 'denied'}>
          <Stack.Screen name="(auth)/access-denied" options={{ headerShown: false }} />
        </Stack.Protected>
        <Stack.Protected guard={state.status === 'disabled'}>
          <Stack.Screen name="(auth)/access-disabled" options={{ headerShown: false }} />
        </Stack.Protected>
        <Stack.Protected guard={state.status === 'updateRequired'}>
          <Stack.Screen name="(auth)/update-required" options={{ headerShown: false }} />
        </Stack.Protected>
        <Stack.Protected guard={termsPending}>
          <Stack.Screen name="(auth)/terms-acceptance" options={{ headerShown: false }} />
        </Stack.Protected>
        <Stack.Protected guard={prompting}>
          <Stack.Screen name="(auth)/notification-permission" options={{ headerShown: false }} />
        </Stack.Protected>
        <Stack.Protected guard={inApp}>
          <Stack.Screen name="(tabs)" options={{ headerShown: false }} />
          <Stack.Screen name="terms" options={{ title: t.termsOfUse.title }} />
          <Stack.Screen
            name="substitutions/new"
            options={{ title: t.screens.newSubstitution, presentation: 'fullScreenModal' }}
          />
          <Stack.Screen name={DETAIL_ROUTE} options={{ title: t.screens.substitutionDetail }} />
          <Stack.Screen name="achievements" options={{ title: t.achievements.title }} />
          <Stack.Screen
            name="leaves/new"
            options={{ title: t.leave.title, presentation: 'fullScreenModal' }}
          />
          <Stack.Screen name="leaves/[id]" options={{ title: t.leave.title }} />
          <Stack.Screen
            name="substitutions/[id]/edit"
            options={{ title: t.screens.editSubstitution, presentation: 'fullScreenModal' }}
          />
          <Stack.Screen name="management/users/index" options={{ title: t.users.title }} />
          <Stack.Screen name="management/users/new" options={{ title: t.users.newTitle }} />
          <Stack.Screen name="management/users/[id]" options={{ title: t.users.editTitle }} />
          <Stack.Screen name="management/courses/index" options={{ title: t.courses.title }} />
          <Stack.Screen name="management/courses/new" options={{ title: t.courses.newTitle }} />
          <Stack.Screen name="management/courses/[id]" options={{ title: t.courses.editTitle }} />
          <Stack.Screen name="management/classes/index" options={{ title: t.classes.title }} />
          <Stack.Screen name="management/classes/new" options={{ title: t.classes.newTitle }} />
          <Stack.Screen name="management/classes/[id]" options={{ title: t.classes.editTitle }} />
          <Stack.Screen name="management/subjects/index" options={{ title: t.subjects.title }} />
          <Stack.Screen name="management/subjects/new" options={{ title: t.subjects.newTitle }} />
          <Stack.Screen name="management/subjects/[id]" options={{ title: t.subjects.editTitle }} />
          <Stack.Screen name="management/time-slots/index" options={{ title: t.timeSlots.title }} />
          <Stack.Screen
            name="management/time-slots/new"
            options={{ title: t.timeSlots.newTitle }}
          />
          <Stack.Screen
            name="management/time-slots/[id]"
            options={{ title: t.timeSlots.editTitle }}
          />
          <Stack.Screen name="management/terms/index" options={{ title: t.terms.title }} />
          <Stack.Screen name="management/terms/[id]" options={{ title: t.terms.title }} />
          <Stack.Screen
            name="management/calendar/index"
            options={{ title: t.calendar.listTitle }}
          />
          <Stack.Screen name="management/calendar/new" options={{ title: t.calendar.newTitle }} />
          <Stack.Screen name="management/calendar/[id]" options={{ title: t.calendar.editTitle }} />
          <Stack.Screen name="management/timetable/index" options={{ title: t.timetable.title }} />
          <Stack.Screen name="management/timetable/new" options={{ title: t.timetable.newTitle }} />
          <Stack.Screen
            name="management/timetable/[id]"
            options={{ title: t.timetable.editTitle }}
          />
          <Stack.Screen name="management/export" options={{ title: t.export.title }} />
          <Stack.Screen name="management/dashboard" options={{ title: t.dashboard.title }} />
          <Stack.Screen name="management/import" options={{ title: t.imports.title }} />
        </Stack.Protected>
        <Stack.Protected guard={appConfig.diagnosticsEnabled}>
          <Stack.Screen name="diagnostics" options={{ title: t.screens.diagnostics }} />
        </Stack.Protected>
      </Stack>
      {inApp ? <PushOverlay meId={state.me.id} /> : null}
    </>
  );
}
