import { useFocusEffect, useRouter } from 'expo-router';
import CalendarDays from 'lucide-react-native/icons/calendar-days';
import TriangleAlert from 'lucide-react-native/icons/triangle-alert';
import { useCallback, useState } from 'react';
import { ActivityIndicator, FlatList, Pressable, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import type { AppNotification } from '@/domain/models/notification';
import {
  AppText,
  HeaderTextButton,
  OfflineBanner,
  StateBlock,
  useToast,
} from '@/presentation/components';
import { useNotifications } from '@/presentation/hooks/useNotifications';
import { t } from '@/presentation/i18n';
import { notificationRoute } from '@/presentation/navigation/routes';
import { NotificationIcon } from '@/presentation/notifications/notification-icons';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';

import { formatNotificationTime } from './notification-time';

const texts = t.notifications;

function useMinuteClock(): Date {
  const [now, setNow] = useState(() => new Date());
  useFocusEffect(
    useCallback(() => {
      setNow(new Date());
      const timer = setInterval(() => setNow(new Date()), 60_000);
      return () => clearInterval(timer);
    }, []),
  );
  return now;
}

function RowSkeleton() {
  return (
    <View style={styles.skeleton}>
      <View style={styles.skeletonIcon} />
      <View style={styles.texts}>
        <View style={[styles.bar, styles.barTitle]} />
        <View style={[styles.bar, styles.barMeta]} />
      </View>
    </View>
  );
}

function NotificationRow({
  item,
  now,
  onPress,
}: {
  item: AppNotification;
  now: Date;
  onPress: () => void;
}) {
  const time = item.createdAt ? formatNotificationTime(item.createdAt, now) : t.push.now;
  const unread = !item.isRead;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={[unread ? texts.unread : null, item.title, item.message, time]
        .filter(Boolean)
        .join('. ')}
      accessibilityHint={t.push.openHint}
      onPress={onPress}
      style={({ pressed }) => [styles.row, unread && styles.unread, pressed && styles.pressed]}
    >
      <View style={styles.icon}>
        <NotificationIcon
          type={item.type}
          size={theme.size.icon.md}
          color={theme.color.action.primary}
        />
      </View>
      <View style={styles.texts}>
        <AppText variant={unread ? 'bodyStrong' : 'bodyMd'} numberOfLines={2}>
          {item.title}
        </AppText>
        <AppText variant="bodySm" tone="secondary" numberOfLines={1}>
          {item.message}
        </AppText>
        <AppText variant="caption" tone="tertiary">
          {time}
        </AppText>
      </View>
      {unread ? <View style={styles.dot} /> : null}
    </Pressable>
  );
}

export function NotificationsScreen() {
  const me = useMe();
  const userId = me?.id ?? '';
  const router = useRouter();
  const online = useIsOnline();
  const now = useMinuteClock();
  const showToast = useToast();
  const { notifications: repository } = useRepositories();
  const { items, fromCache, more, loadingMore, failed, loadMore, retry } = useNotifications(userId);
  const [marking, setMarking] = useState(false);

  const open = (item: AppNotification) => {
    if (!item.isRead) void repository.markRead(item.id).catch(() => undefined);
    router.push(notificationRoute(item));
  };
  const markAll = async () => {
    setMarking(true);
    try {
      await repository.markAllRead();
    } catch {
      showToast(texts.markAllError, 'error');
    } finally {
      setMarking(false);
    }
  };

  const known = items !== null && !(items.length === 0 && fromCache);
  let body = null;
  if (!known) {
    if (!online) {
      body = (
        <StateBlock
          kind="offline"
          title={t.offline.title}
          description={t.offline.text}
          actionLabel={t.history.retry}
          onAction={retry}
        />
      );
    } else if (failed) {
      body = (
        <StateBlock
          kind="error"
          title={texts.errorTitle}
          description={t.history.errorText}
          actionLabel={t.history.retry}
          onAction={retry}
        />
      );
    } else {
      body = (
        <View accessibilityLabel={texts.loading} accessibilityLiveRegion="polite">
          {[0, 1, 2, 3, 4, 5].map((index) => (
            <RowSkeleton key={index} />
          ))}
        </View>
      );
    }
  } else if (items.length === 0) {
    body = (
      <StateBlock
        kind="empty"
        icon={CalendarDays}
        title={texts.emptyTitle}
        description={texts.emptyText}
      />
    );
  }

  const header = (
    <View style={styles.header}>
      <AppText variant="titleLg" accessibilityRole="header" style={styles.title}>
        {t.screens.notifications}
      </AppText>
      {known && items.length === 0 ? null : (
        <HeaderTextButton
          label={texts.markAll}
          disabled={!online || marking}
          onPress={() => void markAll()}
        />
      )}
    </View>
  );

  const footer = !known ? null : loadingMore ? (
    <View style={styles.footer} accessibilityLiveRegion="polite">
      <ActivityIndicator color={theme.color.action.primary} />
      <AppText variant="bodySm" tone="secondary">
        {t.history.loadingMore}
      </AppText>
    </View>
  ) : failed ? (
    <View style={styles.footer}>
      <TriangleAlert size={theme.size.icon.sm} color={theme.color.text.error} />
      <AppText variant="bodySm" tone="error">
        {t.history.moreError}
      </AppText>
      <Pressable accessibilityRole="button" hitSlop={12} onPress={retry}>
        <AppText variant="labelMd" tone="link" style={styles.link}>
          {t.history.retryMore}
        </AppText>
      </Pressable>
    </View>
  ) : items.length > 0 && !more ? (
    <AppText variant="bodySm" tone="secondary" style={styles.note}>
      {texts.footer}
    </AppText>
  ) : null;

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      {header}
      {!online && known && items.length > 0 ? <OfflineBanner text={texts.offline} /> : null}
      <FlatList
        testID="notifications-list"
        data={body ? [] : items}
        keyExtractor={(item) => item.id}
        ListEmptyComponent={body}
        ListFooterComponent={footer}
        contentContainerStyle={styles.content}
        onEndReached={loadMore}
        onEndReachedThreshold={0.5}
        renderItem={({ item }) => (
          <NotificationRow item={item} now={now} onPress={() => open(item)} />
        )}
      />
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingHorizontal: theme.space[4],
    paddingTop: theme.space[4],
    paddingBottom: theme.space[3],
  },
  title: { flex: 1 },
  content: { flexGrow: 1 },
  row: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: theme.space[3],
    paddingHorizontal: theme.space[4],
    paddingVertical: theme.space[3],
    borderBottomWidth: 1,
    borderBottomColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.canvas,
  },
  unread: { backgroundColor: theme.color.bg.surface },
  pressed: { backgroundColor: theme.color.bg.surfacePressed },
  icon: {
    width: 40,
    height: 40,
    borderRadius: theme.radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: theme.color.action.primarySubtle,
  },
  texts: { flex: 1, gap: theme.space[1] },
  dot: {
    width: 8,
    height: 8,
    marginTop: theme.space[2],
    borderRadius: theme.radius.pill,
    backgroundColor: theme.color.action.primary,
  },
  skeleton: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingHorizontal: theme.space[4],
    paddingVertical: theme.space[3],
  },
  skeletonIcon: {
    width: 40,
    height: 40,
    borderRadius: theme.radius.pill,
    backgroundColor: theme.color.bg.disabled,
  },
  bar: { height: 12, borderRadius: theme.radius.sm, backgroundColor: theme.color.bg.disabled },
  barTitle: { width: '85%', height: 14 },
  barMeta: { width: '60%' },
  footer: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'center',
    gap: theme.space[2],
    paddingVertical: theme.space[4],
  },
  link: { textDecorationLine: 'underline' },
  note: { padding: theme.space[4] },
});
