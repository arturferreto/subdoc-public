package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.LeaveNotices.Notice;
import com.arturferreto.subdoc.substitution.domain.LeaveRef;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class LeaveOutbox {

  private LeaveOutbox() {}

  static List<Notification> of(
      SubstitutionTransaction tx, UserId actor, LeaveRef leave, List<Notice> notices, Clock clock) {
    return of(tx, actor, leave, notices, clock, null);
  }

  static List<Notification> of(
      SubstitutionTransaction tx,
      UserId actor,
      LeaveRef leave,
      List<Notice> notices,
      Clock clock,
      List<String> batch) {
    List<UserId> admins =
        notices.stream().anyMatch(notice -> notice.to() == null) ? tx.activeAdmins() : List.of();
    Instant now = clock.instant();
    Map<UserId, Notification> first = new LinkedHashMap<>();
    for (Notice notice : notices) {
      for (UserId to : notice.to() == null ? admins : List.of(notice.to())) {
        if (to.equals(actor)
            || first.containsKey(to)
            || (notice.to() != null && !tx.teacher(to).map(Teacher::active).orElse(false))) {
          continue;
        }
        List<String> lessons = notice.lessons().stream().map(s -> s.id().value()).toList();
        first.put(
            to,
            Notification.of(
                    to,
                    lessons.getFirst(),
                    notice.type(),
                    notice.title(),
                    notice.message(),
                    now,
                    clock.getZone())
                .withId(
                    Notification.leaveNoticeId(
                        notice.type(), leave.id(), to, batch == null ? lessons : batch))
                .inLeave(leave.id()));
      }
    }
    Set<String> existing =
        tx.existingNotifications(first.values().stream().map(Notification::id).toList());
    return first.values().stream().filter(n -> !existing.contains(n.id())).toList();
  }
}
