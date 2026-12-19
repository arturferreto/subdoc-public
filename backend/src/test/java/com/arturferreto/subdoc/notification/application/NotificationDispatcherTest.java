package com.arturferreto.subdoc.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.application.port.DeviceStore;
import com.arturferreto.subdoc.notification.application.port.NotificationStore;
import com.arturferreto.subdoc.notification.application.port.PushSender;
import com.arturferreto.subdoc.notification.application.port.PushSender.Outcome;
import com.arturferreto.subdoc.notification.application.port.PushSender.Push;
import com.arturferreto.subdoc.notification.application.port.PushSender.Result;
import com.arturferreto.subdoc.notification.domain.Delivery;
import com.arturferreto.subdoc.notification.domain.Delivery.PushStatus;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NotificationDispatcherTest {

  private static final Instant NOW = Instant.parse("2026-10-14T13:00:00Z");
  private static final ZoneId CAMPUS = ZoneId.of("America/Sao_Paulo");
  private static final UserId ANA = new UserId("ana");
  private static final UserId BIA = new UserId("bia");

  private final Map<UserId, List<DeviceStore.Device>> devices = new HashMap<>();

  private final List<DeviceStore.Device> removed = new ArrayList<>();
  private final Map<String, Delivery> saved = new LinkedHashMap<>();
  private final List<Push> sent = new ArrayList<>();
  private final Map<String, Result> results = new HashMap<>();
  private RuntimeException failure;

  private final DeviceStore deviceStore =
      new DeviceStore() {
        @Override
        public void register(Device device, String platform, String appVersion, Instant now) {}

        @Override
        public void unregister(String installationId, UserId userId) {}

        @Override
        public Map<UserId, List<Device>> of(Collection<UserId> userIds) {
          Map<UserId, List<Device>> found = new HashMap<>();
          userIds.forEach(id -> found.put(id, devices.getOrDefault(id, List.of())));
          return found;
        }

        @Override
        public void removeStale(Device device) {
          removed.add(device);
        }
      };

  private final PushSender sender =
      (pushes, timeout) -> {
        if (failure != null) {
          throw failure;
        }
        assertThat(timeout).isPositive().isLessThanOrEqualTo(Duration.ofSeconds(10));
        sent.addAll(pushes);
        return pushes.stream()
            .map(push -> results.getOrDefault(push.token(), new Result(Outcome.SENT, null)))
            .toList();
      };

  private final NotificationStore store =
      new NotificationStore() {
        @Override
        public void saveDeliveries(Map<String, Delivery> byNotificationId) {
          saved.putAll(byNotificationId);
        }

        @Override
        public void markAllRead(UserId userId, Instant now) {}

        @Override
        public List<Notification> findDue(Instant now, int limit) {
          return due;
        }
      };

  private List<Notification> due = List.of();

  private final NotificationDispatcher dispatcher =
      new NotificationDispatcher(deviceStore, sender, store, Clock.fixed(NOW, CAMPUS));

  private static Notification to(UserId user) {
    return Notification.of(
        user,
        "s1",
        NotificationType.SUBSTITUTE_REQUESTED,
        "Indicação para substituir",
        "João Silva · Qua, 14/10",
        NOW,
        CAMPUS);
  }

  private void device(UserId user, String installation, String token) {
    devices
        .computeIfAbsent(user, id -> new ArrayList<>())
        .add(new DeviceStore.Device(installation, user, token, "1.1.0"));
  }

  @Test
  void aSubstituteNeededNoticeSkipsTheDevicesOnAnAppOlderThanItsButton() {
    device(ANA, "phone", "token-phone");
    devices.get(ANA).add(new DeviceStore.Device("tablet", ANA, "token-tablet", "1.0.0"));
    Notification notification =
        Notification.of(
            ANA,
            "s1",
            NotificationType.SUBSTITUTE_NEEDED,
            "Aula sem substituto no seu horário",
            "João Silva · Qua, 14/10",
            NOW,
            CAMPUS);

    dispatcher.dispatch(List.of(notification, to(ANA)));

    assertThat(sent)
        .extracting(push -> push.data().get("type") + " " + push.token())
        .containsExactlyInAnyOrder(
            "SUBSTITUTE_NEEDED token-phone",
            "SUBSTITUTE_REQUESTED token-phone",
            "SUBSTITUTE_REQUESTED token-tablet");
  }

  @Test
  void aDeviceThatGotItMakesItSentAndThePushCarriesWhatTheAppNeeds() {
    device(ANA, "phone", "token-phone");
    device(ANA, "tablet", "token-tablet");
    results.put("token-tablet", new Result(Outcome.FAILED, "UNAVAILABLE"));
    Notification notification = to(ANA);

    dispatcher.dispatch(List.of(notification));

    assertThat(saved.get(notification.id()))
        .isEqualTo(new Delivery(PushStatus.SENT, 1, null, null));
    assertThat(sent).hasSize(2);
    Push push = sent.getFirst();
    assertThat(push.title()).isEqualTo("Indicação para substituir");
    assertThat(push.body()).isEqualTo("João Silva · Qua, 14/10");
    assertThat(push.data())
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "notification_id", notification.id(),
                "substitution_id", "s1",
                "type", "SUBSTITUTE_REQUESTED",
                "recipient_id", "ana"));
  }

  @Test
  void anAchievementsPushCarriesItsCodeOnlyWhenThereIsOne() {
    device(ANA, "phone", "token-phone");
    Notification one = to(ANA).withAchievementCode("LIFESAVER");
    Notification several = to(ANA);

    dispatcher.dispatch(List.of(one, several));

    assertThat(sent.getFirst().data()).containsEntry("achievement_code", "LIFESAVER");
    assertThat(sent.getLast().data()).doesNotContainKey("achievement_code");
  }

  @Test
  void withoutADeviceItIsSkippedAndAnInvalidTokenIsRemoved() {
    device(BIA, "old-phone", "token-old");
    results.put("token-old", new Result(Outcome.INVALID_TOKEN, "UNREGISTERED"));
    Notification toAna = to(ANA);
    Notification toBia = to(BIA);

    dispatcher.dispatch(List.of(toAna, toBia));

    assertThat(saved.get(toAna.id()).pushStatus()).isEqualTo(PushStatus.SKIPPED);
    assertThat(saved.get(toBia.id()).pushStatus()).isEqualTo(PushStatus.SKIPPED);
    assertThat(removed)
        .containsExactly(new DeviceStore.Device("old-phone", BIA, "token-old", "1.1.0"));
  }

  @Test
  void aFailureWaitsLongerEachTimeAndTheFifthOneIsTheLast() {
    device(ANA, "phone", "token-phone");
    results.put("token-phone", new Result(Outcome.FAILED, "PERMISSION_DENIED"));
    Notification first = to(ANA);
    Notification second = first.with(new Delivery(PushStatus.PENDING, 1, NOW, "UNAVAILABLE"));
    Notification last = first.with(new Delivery(PushStatus.PENDING, 4, NOW, "UNAVAILABLE"));

    dispatcher.dispatch(List.of(first));
    assertThat(saved.get(first.id()))
        .isEqualTo(
            new Delivery(
                PushStatus.PENDING, 1, NOW.plus(Duration.ofMinutes(15)), "PERMISSION_DENIED"));
    dispatcher.dispatch(List.of(second));
    assertThat(saved.get(first.id()).nextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
    dispatcher.dispatch(List.of(last));
    assertThat(saved.get(first.id()))
        .isEqualTo(new Delivery(PushStatus.FAILED, 5, null, "PERMISSION_DENIED"));
  }

  @Test
  void whenFcmDoesNotAnswerItIsAFailedAttemptAndTheCommandGoesOn() {
    device(ANA, "phone", "token-phone");
    failure = new IllegalStateException("FCM did not answer in time");
    Notification notification = to(ANA);

    assertThatCode(() -> dispatcher.dispatch(List.of(notification))).doesNotThrowAnyException();
    assertThat(saved.get(notification.id()))
        .isEqualTo(
            new Delivery(PushStatus.PENDING, 1, NOW.plus(Duration.ofMinutes(15)), "UNAVAILABLE"));
  }

  @Test
  void theTickResendsWhatIsDueAndCountsWhatWasSentAndWhatFailedAgain() {
    device(ANA, "phone", "token-phone");
    device(BIA, "phone", "token-bia");
    results.put("token-bia", new Result(Outcome.FAILED, "UNAVAILABLE"));
    Notification toAna = to(ANA).with(new Delivery(PushStatus.PENDING, 1, NOW, "UNAVAILABLE"));
    Notification toBia = to(BIA).with(new Delivery(PushStatus.PENDING, 2, NOW, "UNAVAILABLE"));
    due = List.of(toAna, toBia);

    assertThat(dispatcher.resendDue()).isEqualTo(new NotificationDispatcher.Resent(1, 1));
    assertThat(saved.get(toAna.id()).pushStatus()).isEqualTo(PushStatus.SENT);
    assertThat(saved.get(toBia.id()))
        .isEqualTo(
            new Delivery(PushStatus.PENDING, 3, NOW.plus(Duration.ofMinutes(60)), "UNAVAILABLE"));
    due = List.of();
    assertThat(dispatcher.resendDue()).isEqualTo(new NotificationDispatcher.Resent(0, 0));
  }
}
