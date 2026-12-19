import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Linking } from 'react-native';

import { useSessionService, useSessionState } from '@/presentation/session/SessionContext';
import { appConfig } from '@/services/config';
import { useIsOnline } from '@/services/connectivity';
import { requestNotificationPermission } from '@/services/notifications';

import { AccessDeniedScreen } from './AccessDeniedScreen';
import { AccessDisabledScreen } from './AccessDisabledScreen';
import { LoginScreen } from './LoginScreen';
import { NotificationPermissionScreen } from './NotificationPermissionScreen';
import { UpdateRequiredScreen } from './UpdateRequiredScreen';

export function LoginRoute() {
  const state = useSessionState();
  const session = useSessionService();
  const online = useIsOnline();
  const router = useRouter();
  const signingIn = state.status === 'signedOut' && state.signingIn;

  return (
    <LoginScreen
      signingIn={signingIn}
      error={state.status === 'signedOut' ? state.error : null}
      online={online}
      allowedEmailDomain={appConfig.allowedEmailDomain}
      campusName={appConfig.campusName}
      appVersion={appConfig.appVersion}
      onSignIn={() => void session.signIn()}
      onEmulatorSignIn={
        appConfig.firebaseEmulatorHost
          ? (email) => void session.signInWithEmulatorEmail(email)
          : undefined
      }
      onOpenDiagnostics={
        appConfig.diagnosticsEnabled ? () => router.push('/diagnostics') : undefined
      }
    />
  );
}

export function AccessDeniedRoute() {
  const state = useSessionState();
  const session = useSessionService();
  const online = useIsOnline();
  if (state.status !== 'denied') {
    return null;
  }
  return (
    <AccessDeniedScreen
      reason={state.reason}
      email={state.email}
      allowedEmailDomain={appConfig.allowedEmailDomain}
      campusName={appConfig.campusName}
      online={online}
      busy={false}
      onUseAnotherAccount={() => void session.signIn()}
      onRetry={() => void session.signIn()}
    />
  );
}

export function AccessDisabledRoute() {
  const session = useSessionService();
  const [busy, setBusy] = useState(false);
  return (
    <AccessDisabledScreen
      busy={busy}
      onSignOut={() => {
        setBusy(true);
        void session.signOut().finally(() => setBusy(false));
      }}
    />
  );
}

export function UpdateRequiredRoute() {
  return (
    <UpdateRequiredScreen
      downloadUrl={appConfig.apkDownloadUrl}
      onDownload={(url) => void Linking.openURL(url)}
    />
  );
}

export function NotificationPermissionRoute() {
  const session = useSessionService();
  const [busy, setBusy] = useState(false);
  return (
    <NotificationPermissionScreen
      busy={busy}
      onEnable={() => {
        setBusy(true);
        void requestNotificationPermission()
          .catch(() => false)
          .finally(() => {
            setBusy(false);
            void session.dismissNotificationPrompt();
          });
      }}
      onLater={() => void session.dismissNotificationPrompt()}
    />
  );
}
