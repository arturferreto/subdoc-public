import { useCallback, useEffect, useState } from 'react';

import { UNREAD_CAP, type AppNotification } from '@/domain/models/notification';
import { useRepositories } from '@/presentation/session/RepositoriesContext';

export const NOTIFICATIONS_PAGE = 20;

interface Page {
  size: number;
  items: AppNotification[];
  fromCache: boolean;
  more: boolean;
}

export function useNotifications(userId: string) {
  const { notifications } = useRepositories();
  const [size, setSize] = useState(NOTIFICATIONS_PAGE);
  const [attempt, setAttempt] = useState(0);
  const [page, setPage] = useState<Page | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(
    () =>
      notifications.watchPage(userId, size, {
        onData: (items, fromCache, more) => {
          setPage({ size, items, fromCache, more });
          setFailed(false);
        },
        onError: () => setFailed(true),
      }),
    [notifications, userId, size, attempt],
  );

  const loadMore = useCallback(() => {
    if (page?.more && !failed && page.size === size) setSize(size + NOTIFICATIONS_PAGE);
  }, [page, failed, size]);

  const retry = useCallback(() => {
    setFailed(false);
    setAttempt((value) => value + 1);
  }, []);

  return {
    items: page?.items ?? null,
    fromCache: page?.fromCache ?? false,
    more: page?.more ?? false,
    loadingMore: page !== null && page.size < size && !failed,
    failed,
    loadMore,
    retry,
  };
}

export function useUnreadCount(userId: string | undefined): number {
  const { notifications } = useRepositories();
  const [count, setCount] = useState(0);

  useEffect(() => {
    if (!userId) return undefined;
    return notifications.watchUnread(userId, { onData: setCount, onError: () => setCount(0) });
  }, [notifications, userId]);

  return userId ? count : 0;
}

export function unreadBadge(count: number): number | string | undefined {
  if (count === 0) return undefined;
  return count >= UNREAD_CAP ? '99+' : count;
}
