import { callWithoutBody } from '@/data/api/call';
import type { ApiClient } from '@/data/api/client';
import { toNotification } from '@/data/firestore/notification-doc';
import { UNREAD_CAP, type AppNotification } from '@/domain/models/notification';
import { subscribeToQuery, updateDocument } from '@/firebase';

const VALID_ID = /^[A-Za-z0-9_-]{1,64}$/;

export interface NotificationPageListener {
  onData: (items: AppNotification[], fromCache: boolean, more: boolean) => void;
  onError: (code: string) => void;
}

export interface NotificationRepository {
  watchPage(userId: string, size: number, listener: NotificationPageListener): () => void;
  watchUnread(
    userId: string,
    listener: { onData: (count: number) => void; onError: (code: string) => void },
  ): () => void;
  markRead(id: string): Promise<void>;
  markAllRead(): Promise<void>;
}

export function createNotificationRepository(client: ApiClient): NotificationRepository {
  return {
    watchPage(userId, size, listener) {
      return subscribeToQuery(
        'notifications',
        [{ field: 'user_id', op: '==', value: userId }],
        {
          onData: (documents, fromCache) => {
            const items = documents
              .slice(0, size)
              .map((document) => toNotification(document.id, document.fields))
              .filter((item): item is AppNotification => item !== null);
            listener.onData(items, fromCache, documents.length > size);
          },
          onError: listener.onError,
        },
        { orderByDesc: 'created_at', limit: size + 1, metadataChanges: true },
      );
    },

    watchUnread(userId, listener) {
      return subscribeToQuery(
        'notifications',
        [
          { field: 'user_id', op: '==', value: userId },
          { field: 'is_read', op: '==', value: false },
        ],
        { onData: (documents) => listener.onData(documents.length), onError: listener.onError },
        { limit: UNREAD_CAP },
      );
    },

    async markRead(id) {
      if (!VALID_ID.test(id)) return;
      await updateDocument(`notifications/${id}`, { is_read: true }, ['read_at']);
    },

    async markAllRead() {
      await callWithoutBody((signal) => client.POST('/v1/notifications/read-all', { signal }));
    },
  };
}
