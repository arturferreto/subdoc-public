package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy.Notice;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Outbox {

  private record Key(UserId to, SubstitutionId about) {}

  private Outbox() {}

  static List<Notification> of(
      SubstitutionTransaction tx, UserId actor, List<Notice> notices, Clock clock) {
    List<UserId> admins =
        notices.stream().anyMatch(notice -> notice.to() == null) ? tx.activeAdmins() : List.of();
    Map<Key, Notice> first = new LinkedHashMap<>();
    for (Notice notice : notices) {
      for (UserId to : notice.to() == null ? admins : List.of(notice.to())) {
        if (!to.equals(actor)) {
          first.putIfAbsent(new Key(to, notice.substitutionId()), notice);
        }
      }
    }
    Map<UserId, Boolean> active = new HashMap<>();
    admins.forEach(admin -> active.put(admin, true));
    Instant now = clock.instant();
    return first.entrySet().stream()
        .filter(
            entry ->
                active.computeIfAbsent(
                    entry.getKey().to(), id -> tx.teacher(id).map(Teacher::active).orElse(false)))
        .map(
            entry ->
                Notification.of(
                    entry.getKey().to(),
                    entry.getValue().substitutionId().value(),
                    entry.getValue().type(),
                    entry.getValue().title(),
                    entry.getValue().message(),
                    now,
                    clock.getZone()))
        .toList();
  }
}
