package com.arturferreto.subdoc.notification.adapter.firestore;

import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.await;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.timestamp;

import com.arturferreto.subdoc.identity.application.port.DeviceRegistry;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.application.port.DeviceStore;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.WriteBatch;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

@Component
class FirestoreDevices implements DeviceStore, DeviceRegistry {

  static final String DEVICES = "devices";

  private static final int MAX_IN = 30;

  private final Firestore firestore;

  FirestoreDevices(Firestore firestore) {
    this.firestore = firestore;
  }

  @Override
  public void register(Device device, String platform, String appVersion, Instant now) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("user_id", device.userId().value());
    doc.put("fcm_token", device.fcmToken());
    doc.put("platform", platform);
    doc.put("app_version", appVersion);
    doc.put("updated_at", timestamp(now));
    await(ref(device.installationId()).set(doc));
  }

  @Override
  public void unregister(String installationId, UserId userId) {
    deleteIf(installationId, doc -> userId.value().equals(doc.getString("user_id")));
  }

  @Override
  public Map<UserId, List<Device>> of(Collection<UserId> userIds) {
    List<String> ids = userIds.stream().map(UserId::value).toList();
    Map<UserId, List<Device>> byUser = new HashMap<>();
    for (int i = 0; i < ids.size(); i += MAX_IN) {
      for (QueryDocumentSnapshot doc :
          await(
              firestore
                  .collection(DEVICES)
                  .whereIn("user_id", ids.subList(i, Math.min(i + MAX_IN, ids.size())))
                  .get())) {
        UserId owner = new UserId(doc.getString("user_id"));
        byUser
            .computeIfAbsent(owner, key -> new ArrayList<>())
            .add(
                new Device(
                    doc.getId(), owner, doc.getString("fcm_token"), doc.getString("app_version")));
      }
    }
    return byUser;
  }

  @Override
  public void removeStale(Device device) {
    deleteIf(device.installationId(), doc -> device.fcmToken().equals(doc.getString("fcm_token")));
  }

  @Override
  public void removeAllOf(UserId userId) {
    List<QueryDocumentSnapshot> devices =
        await(firestore.collection(DEVICES).whereEqualTo("user_id", userId.value()).get())
            .getDocuments();
    if (devices.isEmpty()) {
      return;
    }
    WriteBatch batch = firestore.batch();
    devices.forEach(device -> batch.delete(device.getReference()));
    await(batch.commit());
  }

  private void deleteIf(String installationId, Predicate<DocumentSnapshot> condition) {
    await(
        firestore.runTransaction(
            tx -> {
              DocumentSnapshot doc = await(tx.get(ref(installationId)));
              if (doc.exists() && condition.test(doc)) {
                tx.delete(doc.getReference());
              }
              return null;
            }));
  }

  private DocumentReference ref(String installationId) {
    return firestore.collection(DEVICES).document(installationId);
  }
}
