import { useRouter } from 'expo-router';

import { useNotificationsAllowed } from '@/presentation/hooks/useNotificationsAllowed';
import { useSessionService, useSessionState } from '@/presentation/session/SessionContext';
import { appConfig } from '@/services/config';
import { openNotificationSettings } from '@/services/push';

import { AchievementsCard } from './AchievementsCard';
import { ProfileScreen } from './ProfileScreen';

export function ProfileRoute() {
  const state = useSessionState();
  const session = useSessionService();
  const router = useRouter();
  const notificationsAllowed = useNotificationsAllowed();
  if (state.status !== 'signedIn') {
    return null;
  }
  return (
    <ProfileScreen
      me={state.me}
      appVersion={appConfig.appVersion}
      offline={state.offline}
      onSignOut={() => session.signOut()}
      notificationsAllowed={notificationsAllowed}
      onOpenNotificationSettings={openNotificationSettings}
      onOpenTerms={() => router.push('/terms')}
      achievements={<AchievementsCard />}
      onOpenDiagnostics={
        appConfig.diagnosticsEnabled ? () => router.push('/diagnostics') : undefined
      }
    />
  );
}
