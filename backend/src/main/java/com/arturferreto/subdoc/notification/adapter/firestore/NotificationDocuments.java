package com.arturferreto.subdoc.notification.adapter.firestore;

import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.instant;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.timestamp;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Delivery;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentSnapshot;
import java.util.HashMap;
import java.util.Map;

public final class NotificationDocuments {

  public static final String NOTIFICATIONS = "notifications";

  private NotificationDocuments() {}

  public static Map<String, Object> fields(Notification notification) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("user_id", notification.userId().value());
    doc.put("substitution_id", notification.substitutionId());
    doc.put("type", notification.type().name());
    doc.put("title", notification.title());
    doc.put("message", notification.message());
    doc.put("is_read", false);
    doc.put("read_at", null);
    doc.put("created_at", timestamp(notification.createdAt()));
    doc.put("expires_at", timestamp(notification.expiresAt()));
    doc.put("delivery", delivery(notification.delivery()));
    doc.put("achievement_code", notification.achievementCode());
    doc.put("leave_id", notification.leaveId());
    return doc;
  }

  @SuppressWarnings("unchecked")
  static Notification notification(DocumentSnapshot doc) {
    Map<String, Object> delivery = (Map<String, Object>) doc.get("delivery");
    return new Notification(
        doc.getId(),
        new UserId(doc.getString("user_id")),
        doc.getString("substitution_id"),
        NotificationType.valueOf(doc.getString("type")),
        doc.getString("title"),
        doc.getString("message"),
        instant(doc.getTimestamp("created_at")),
        instant(doc.getTimestamp("expires_at")),
        new Delivery(
            Delivery.PushStatus.valueOf((String) delivery.get("push_status")),
            ((Number) delivery.get("attempts")).intValue(),
            instant((Timestamp) delivery.get("next_attempt_at")),
            (String) delivery.get("last_error_code")),
        doc.getString("achievement_code"),
        doc.getString("leave_id"));
  }

  static Map<String, Object> delivery(Delivery delivery) {
    Map<String, Object> map = new HashMap<>();
    map.put("push_status", delivery.pushStatus().name());
    map.put("attempts", delivery.attempts());
    map.put("next_attempt_at", timestamp(delivery.nextAttemptAt()));
    map.put("last_error_code", delivery.lastErrorCode());
    return map;
  }
}
