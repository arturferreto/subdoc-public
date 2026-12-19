package com.arturferreto.subdoc.notification.adapter.firestore;

import static com.arturferreto.subdoc.notification.adapter.firestore.NotificationDocuments.NOTIFICATIONS;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.await;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.timestamp;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.application.port.NotificationStore;
import com.arturferreto.subdoc.notification.domain.Delivery;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.WriteBatch;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import org.springframework.stereotype.Component;

@Component
class FirestoreNotificationStore implements NotificationStore {

  private static final int MAX_BATCH = 500;

  private final Firestore firestore;

  FirestoreNotificationStore(Firestore firestore) {
    this.firestore = firestore;
  }

  @Override
  public void saveDeliveries(Map<String, Delivery> byNotificationId) {
    inBatches(
        byNotificationId.keySet().stream()
            .map(id -> firestore.collection(NOTIFICATIONS).document(id))
            .toList(),
        (batch, ref) ->
            batch.update(
                ref,
                "delivery",
                NotificationDocuments.delivery(byNotificationId.get(ref.getId()))));
  }

  @Override
  public List<Notification> findDue(Instant now, int limit) {
    return await(
            firestore
                .collection(NOTIFICATIONS)
                .whereEqualTo("delivery.push_status", Delivery.PushStatus.PENDING.name())
                .whereLessThanOrEqualTo("delivery.next_attempt_at", timestamp(now))
                .orderBy("delivery.next_attempt_at")
                .limit(limit)
                .get())
        .getDocuments()
        .stream()
        .map(NotificationDocuments::notification)
        .toList();
  }

  @Override
  public void markAllRead(UserId userId, Instant now) {
    inBatches(
        await(
                firestore
                    .collection(NOTIFICATIONS)
                    .whereEqualTo("user_id", userId.value())
                    .whereEqualTo("is_read", false)
                    .get())
            .getDocuments()
            .stream()
            .map(QueryDocumentSnapshot::getReference)
            .toList(),
        (batch, ref) -> batch.update(ref, Map.of("is_read", true, "read_at", timestamp(now))));
  }

  private void inBatches(
      List<DocumentReference> refs, BiConsumer<WriteBatch, DocumentReference> write) {
    for (int i = 0; i < refs.size(); i += MAX_BATCH) {
      WriteBatch batch = firestore.batch();
      refs.subList(i, Math.min(i + MAX_BATCH, refs.size()))
          .forEach(ref -> write.accept(batch, ref));
      await(batch.commit());
    }
  }
}
