import { useRouter } from 'expo-router';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { AccessibilityInfo, PanResponder, Pressable, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { AppText } from '@/presentation/components';
import { useScreenReader } from '@/presentation/hooks/useScreenReader';
import { notificationRoute } from '@/presentation/navigation/routes';
import { t } from '@/presentation/i18n';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { theme } from '@/presentation/theme';
import {
  firstTime,
  notePushOpened,
  onForegroundPush,
  onOpenedPush,
  openingPush,
  readPush,
  type PushView,
} from '@/services/push';

import { NotificationIcon } from './notification-icons';

const BANNER_MS = 6_000;

function PushBanner({
  push,
  onOpen,
  onDismiss,
}: {
  push: PushView;
  onOpen: () => void;
  onDismiss: () => void;
}) {
  const insets = useSafeAreaInsets();
  const screenReader = useScreenReader();
  useEffect(() => {
    if (screenReader !== false) return undefined;
    const timer = setTimeout(onDismiss, BANNER_MS);
    return () => clearTimeout(timer);
  }, [push, onDismiss, screenReader]);
  useEffect(() => {
    AccessibilityInfo.announceForAccessibility(`${push.title}. ${push.body}`);
  }, [push]);
  const swipe = useMemo(
    () =>
      PanResponder.create({
        onMoveShouldSetPanResponder: (_event, gesture) => gesture.dy < -8,
        onPanResponderRelease: (_event, gesture) => {
          if (gesture.dy < -24) onDismiss();
        },
      }),
    [onDismiss],
  );

  return (
    <View style={[styles.wrap, { top: insets.top + theme.space[2] }]} {...swipe.panHandlers}>
      <Pressable
        testID="push-banner"
        accessibilityRole="button"
        accessibilityLabel={`${push.title}. ${push.body}`}
        accessibilityHint={t.push.openHint}
        accessibilityActions={[{ name: 'dismiss', label: t.push.dismissBanner }]}
        onAccessibilityAction={(event) => {
          if (event.nativeEvent.actionName === 'dismiss') onDismiss();
        }}
        onPress={onOpen}
        style={({ pressed }) => [styles.banner, pressed && styles.pressed]}
      >
        <View style={styles.icon}>
          <NotificationIcon
            type={push.type}
            size={theme.size.icon.md}
            color={theme.color.action.primary}
          />
        </View>
        <View style={styles.text}>
          <View style={styles.titleRow}>
            <AppText variant="bodyStrong" numberOfLines={2} style={styles.title}>
              {push.title}
            </AppText>
            <AppText variant="caption" tone="secondary">
              {t.push.now}
            </AppText>
          </View>
          <AppText variant="bodySm" tone="secondary" numberOfLines={2}>
            {push.body}
          </AppText>
        </View>
      </Pressable>
    </View>
  );
}

export function PushOverlay({ meId }: { meId: string }) {
  const router = useRouter();
  const { notifications } = useRepositories();
  const [shown, setShown] = useState<PushView | null>(null);

  const open = useCallback(
    (push: PushView) => {
      setShown(null);
      notePushOpened();
      void notifications.markRead(push.notificationId).catch(() => undefined);
      router.push(notificationRoute(push));
    },
    [notifications, router],
  );
  const dismiss = useCallback(() => setShown(null), []);

  useEffect(() => {
    const stopForeground = onForegroundPush((message) => {
      const push = readPush(message, meId);
      if (push && firstTime(push.notificationId)) setShown(push);
    });
    const stopOpened = onOpenedPush((message) => {
      const push = readPush(message, meId);
      if (push) open(push);
    });
    void openingPush()
      .then((message) => {
        const push = message && readPush(message, meId);
        if (push && firstTime(`opening:${push.notificationId}`)) open(push);
      })
      .catch(() => undefined);
    return () => {
      stopForeground();
      stopOpened();
    };
  }, [meId, open]);

  return shown ? <PushBanner push={shown} onOpen={() => open(shown)} onDismiss={dismiss} /> : null;
}

const styles = StyleSheet.create({
  wrap: { position: 'absolute', left: theme.space[2], right: theme.space[2] },
  banner: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    padding: theme.space[3],
    borderRadius: theme.radius.lg,
    backgroundColor: theme.color.bg.surface,
    ...theme.elevation[3],
  },
  pressed: { backgroundColor: theme.color.bg.surfacePressed },
  icon: {
    width: 40,
    height: 40,
    borderRadius: 20,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: theme.color.action.primarySubtle,
  },
  text: { flex: 1, gap: 2 },
  titleRow: { flexDirection: 'row', alignItems: 'flex-start', gap: theme.space[2] },
  title: { flex: 1 },
});
