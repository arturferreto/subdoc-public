import AsyncStorage from '@react-native-async-storage/async-storage';
import { randomUUID } from 'expo-crypto';
import * as SecureStore from 'expo-secure-store';
import { Linking, Platform } from 'react-native';

import type { DeviceRepository } from '@/data/repositories/device-repository';
import { isAchievementCode, type AchievementCode } from '@/domain/models/achievement';
import {
  getOpeningPush,
  getPushToken,
  pushAllowed,
  subscribeToForegroundPush,
  subscribeToOpenedPush,
  subscribeToPushToken,
  type PushMessage,
} from '@/firebase';

const INSTALLATION_KEY = 'push.installationId.v1';
const OFF_DISMISSED_KEY = 'home.notificationsOffDismissed.v1';
const UNREGISTER_WAIT_MS = 3_000;
const TOKEN_WAIT_MS = 10_000;

function within<T>(promise: Promise<T>, ms: number): Promise<T | null> {
  let timer: ReturnType<typeof setTimeout> | undefined;
  return Promise.race([
    promise,
    new Promise<null>((resolve) => {
      timer = setTimeout(() => resolve(null), ms);
    }),
  ]).finally(() => clearTimeout(timer));
}

export async function installationId(): Promise<string> {
  const saved = await SecureStore.getItemAsync(INSTALLATION_KEY);
  if (saved) return saved;
  const created = randomUUID();
  await SecureStore.setItemAsync(INSTALLATION_KEY, created);
  return created;
}

export interface PushRegistrationDeps {
  devices: DeviceRepository;
  installationId: () => Promise<string>;
  token: () => Promise<string>;
  onTokenRefresh: (listener: (token: string) => void) => () => void;
  platform: 'ANDROID' | 'IOS';
  appVersion: string;
}

export interface PushRegistration {
  start(): Promise<void>;
  stop(): Promise<void>;
}

export function createPushRegistration(deps: PushRegistrationDeps): PushRegistration {
  let unsubscribe: (() => void) | null = null;
  let queue: Promise<void> = Promise.resolve();
  let session = 0;
  let endWait: (() => void) | null = null;
  let id: Promise<string> | null = null;
  const installation = () =>
    (id ??= deps.installationId().catch((error: unknown) => {
      id = null;
      throw error;
    }));
  const run = (task: () => Promise<void>) => {
    const done = queue.then(task, task);
    queue = done.catch(() => undefined);
    return done;
  };

  return {
    start() {
      const mine = session;
      return run(async () => {
        if (mine !== session) return;
        unsubscribe?.();
        const installationId = await installation();
        if (mine !== session) return;
        const register = async (token: string) => {
          if (mine !== session) return;
          await deps.devices
            .register(installationId, token, deps.platform, deps.appVersion)
            .catch(() => undefined);
        };
        unsubscribe = deps.onTokenRefresh((token) => void register(token));
        const pending = deps.token();
        const ended = new Promise<null>((resolve) => {
          endWait = () => resolve(null);
        });
        const token = await within(Promise.race([pending, ended]), TOKEN_WAIT_MS);
        endWait = null;
        if (token !== null) await register(token);
        else
          void pending.then(
            (late) => run(() => register(late)),
            () => undefined,
          );
      });
    },
    stop() {
      session += 1;
      endWait?.();
      unsubscribe?.();
      unsubscribe = null;
      const done = run(async () => {
        await deps.devices.unregister(await installation()).catch(() => undefined);
      });
      return within(done, UNREGISTER_WAIT_MS).then(() => undefined);
    },
  };
}

export function createAppPushRegistration(
  devices: DeviceRepository,
  appVersion: string,
): PushRegistration {
  return createPushRegistration({
    devices,
    installationId,
    token: getPushToken,
    onTokenRefresh: subscribeToPushToken,
    platform: Platform.OS === 'ios' ? 'IOS' : 'ANDROID',
    appVersion,
  });
}

export interface PushView {
  notificationId: string;
  substitutionId: string;
  type: string;
  achievementCode: AchievementCode | null;
  leaveId: string | null;
  title: string;
  body: string;
}

export function readPush(message: PushMessage, meId: string): PushView | null {
  const { notification_id, substitution_id, type, recipient_id, achievement_code, leave_id } =
    message.data;
  if (!notification_id || !substitution_id || !type || recipient_id !== meId) return null;
  return {
    notificationId: notification_id,
    substitutionId: substitution_id,
    type,
    achievementCode: isAchievementCode(achievement_code) ? achievement_code : null,
    leaveId: leave_id || null,
    title: message.title ?? '',
    body: message.body ?? '',
  };
}

let opened = 0;
const openedListeners = new Set<() => void>();

export function notePushOpened(): void {
  opened += 1;
  openedListeners.forEach((listener) => listener());
}

export function subscribeToPushOpened(listener: () => void): () => void {
  openedListeners.add(listener);
  return () => {
    openedListeners.delete(listener);
  };
}

export const pushesOpened = (): number => opened;

const handled = new Set<string>();

export function firstTime(key: string): boolean {
  if (handled.has(key)) return false;
  handled.add(key);
  return true;
}

export type { PushMessage };
export const onForegroundPush = subscribeToForegroundPush;
export const onOpenedPush = subscribeToOpenedPush;
let opening: Promise<PushMessage | null> | undefined;

export function openingPush(): Promise<PushMessage | null> {
  return (opening ??= getOpeningPush());
}

export const notificationsAllowed = pushAllowed;

export async function notificationsOffDismissed(): Promise<boolean> {
  return (await AsyncStorage.getItem(OFF_DISMISSED_KEY)) === '1';
}

export async function dismissNotificationsOff(): Promise<void> {
  await AsyncStorage.setItem(OFF_DISMISSED_KEY, '1');
}

export function openNotificationSettings(): void {
  void Linking.openSettings();
}
