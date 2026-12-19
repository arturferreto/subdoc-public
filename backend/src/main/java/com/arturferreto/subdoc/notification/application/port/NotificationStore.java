package com.arturferreto.subdoc.notification.application.port;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Delivery;
import com.arturferreto.subdoc.notification.domain.Notification;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public interface NotificationStore {

  void saveDeliveries(Map<String, Delivery> byNotificationId);

  List<Notification> findDue(Instant now, int limit);

  void markAllRead(UserId userId, Instant now);
}
