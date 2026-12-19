import {
  AuthorizationStatus,
  getInitialNotification,
  getMessaging,
  getToken,
  hasPermission,
  onMessage,
  onNotificationOpenedApp,
  onTokenRefresh,
} from '@react-native-firebase/messaging';

export interface PushMessage {
  data: Record<string, string>;
  title: string | null;
  body: string | null;
}

interface RawMessage {
  data?: Record<string, unknown>;
  notification?: { title?: string; body?: string };
}

function toPush(message: RawMessage): PushMessage {
  return {
    data: Object.fromEntries(
      Object.entries(message.data ?? {}).filter(
        (entry): entry is [string, string] => typeof entry[1] === 'string',
      ),
    ),
    title: message.notification?.title ?? null,
    body: message.notification?.body ?? null,
  };
}

export function getPushToken(): Promise<string> {
  return getToken(getMessaging());
}

export function subscribeToPushToken(listener: (token: string) => void): () => void {
  return onTokenRefresh(getMessaging(), listener);
}

export async function pushAllowed(): Promise<boolean> {
  const status = await hasPermission(getMessaging());
  return status === AuthorizationStatus.AUTHORIZED || status === AuthorizationStatus.PROVISIONAL;
}

export function subscribeToForegroundPush(listener: (push: PushMessage) => void): () => void {
  return onMessage(getMessaging(), (message) => listener(toPush(message)));
}

export function subscribeToOpenedPush(listener: (push: PushMessage) => void): () => void {
  return onNotificationOpenedApp(getMessaging(), (message) => listener(toPush(message)));
}

export async function getOpeningPush(): Promise<PushMessage | null> {
  const message = await getInitialNotification(getMessaging());
  return message ? toPush(message) : null;
}
