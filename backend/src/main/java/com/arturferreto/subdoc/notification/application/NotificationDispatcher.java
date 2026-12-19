package com.arturferreto.subdoc.notification.application;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.application.port.DeviceStore;
import com.arturferreto.subdoc.notification.application.port.DeviceStore.Device;
import com.arturferreto.subdoc.notification.application.port.NotificationStore;
import com.arturferreto.subdoc.notification.application.port.PushSender;
import com.arturferreto.subdoc.notification.application.port.PushSender.Outcome;
import com.arturferreto.subdoc.notification.application.port.PushSender.Push;
import com.arturferreto.subdoc.notification.application.port.PushSender.Result;
import com.arturferreto.subdoc.notification.domain.AppVersion;
import com.arturferreto.subdoc.notification.domain.Delivery;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class NotificationDispatcher {

  public record Resent(long sent, long failed) {}

  static final Duration BUDGET = Duration.ofSeconds(2);

  static final Duration RESEND_BUDGET = Duration.ofSeconds(10);

  private static final int RESEND_BATCH = 100;

  private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);

  private final DeviceStore devices;
  private final PushSender sender;
  private final NotificationStore store;
  private final Clock clock;

  public NotificationDispatcher(
      DeviceStore devices, PushSender sender, NotificationStore store, Clock clock) {
    this.devices = devices;
    this.sender = sender;
    this.store = store;
    this.clock = clock;
  }

  public void dispatch(List<Notification> notifications) {
    if (notifications.isEmpty()) {
      return;
    }
    try {
      send(notifications, BUDGET);
    } catch (RuntimeException e) {
      log.warn("Push of {} notification(s) left for the tick", notifications.size(), e);
    }
  }

  public Resent resendDue() {
    List<Notification> due = store.findDue(clock.instant(), RESEND_BATCH);
    if (due.isEmpty()) {
      return new Resent(0, 0);
    }
    try {
      Collection<Delivery> deliveries = send(due, RESEND_BUDGET).values();
      long sent =
          deliveries.stream().filter(d -> d.pushStatus() == Delivery.PushStatus.SENT).count();
      long failed =
          deliveries.stream()
              .filter(
                  d ->
                      d.pushStatus() == Delivery.PushStatus.PENDING
                          || d.pushStatus() == Delivery.PushStatus.FAILED)
              .count();
      return new Resent(sent, failed);
    } catch (RuntimeException e) {
      log.warn("Resend of {} notification(s) left for the next tick", due.size(), e);
      return new Resent(0, 0);
    }
  }

  private Map<String, Delivery> send(List<Notification> notifications, Duration budget) {
    long start = System.nanoTime();
    Map<UserId, List<Device>> byUser =
        devices.of(notifications.stream().map(Notification::userId).distinct().toList());
    List<Push> pushes = new ArrayList<>();
    List<Notification> owners = new ArrayList<>();
    List<Device> targets = new ArrayList<>();
    for (Notification notification : notifications) {
      for (Device device : byUser.getOrDefault(notification.userId(), List.of())) {
        if (notification.type() == NotificationType.SUBSTITUTE_NEEDED
            && !AppVersion.atLeast(device.appVersion(), AppVersion.VOLUNTEER)) {
          continue;
        }
        pushes.add(push(notification, device));
        owners.add(notification);
        targets.add(device);
      }
    }
    List<Result> results;
    try {
      results =
          pushes.isEmpty()
              ? List.of()
              : sender.send(pushes, budget.minusNanos(System.nanoTime() - start));
    } catch (RuntimeException e) {
      log.warn("FCM did not answer {} push(es)", pushes.size(), e);
      results = Collections.nCopies(pushes.size(), new Result(Outcome.FAILED, "UNAVAILABLE"));
    }
    Map<String, List<Result>> byNotification = new HashMap<>();
    for (int i = 0; i < results.size(); i++) {
      byNotification
          .computeIfAbsent(owners.get(i).id(), id -> new ArrayList<>())
          .add(results.get(i));
      if (results.get(i).outcome() == Outcome.INVALID_TOKEN) {
        removeStale(targets.get(i));
      }
    }
    Map<String, Delivery> deliveries = new LinkedHashMap<>();
    for (Notification notification : notifications) {
      deliveries.put(
          notification.id(),
          next(notification.delivery(), byNotification.getOrDefault(notification.id(), List.of())));
    }
    store.saveDeliveries(deliveries);
    return deliveries;
  }

  private Delivery next(Delivery delivery, List<Result> results) {
    if (results.stream().anyMatch(result -> result.outcome() == Outcome.SENT)) {
      return delivery.sent();
    }
    return results.stream()
        .filter(result -> result.outcome() == Outcome.FAILED)
        .findFirst()
        .map(failure -> delivery.failed(failure.errorCode(), clock.instant()))
        .orElseGet(delivery::skipped);
  }

  private void removeStale(Device device) {
    try {
      devices.removeStale(device);
    } catch (RuntimeException e) {
      log.warn("Stale device {} not removed", device.installationId(), e);
    }
  }

  private static Push push(Notification notification, Device device) {
    Map<String, String> data = new HashMap<>();
    data.put("notification_id", notification.id());
    data.put("substitution_id", notification.substitutionId());
    data.put("type", notification.type().name());
    data.put("recipient_id", notification.userId().value());
    if (notification.achievementCode() != null) {
      data.put("achievement_code", notification.achievementCode());
    }
    if (notification.leaveId() != null) {
      data.put("leave_id", notification.leaveId());
    }
    return new Push(device.fcmToken(), notification.title(), notification.message(), data);
  }
}
