package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SendStartingSoonReminders {

  static final Duration BUDGET = Duration.ofSeconds(15);

  private static final Logger log = LoggerFactory.getLogger(SendStartingSoonReminders.class);

  private final SubstitutionStore store;
  private final RequesterChecks checks;
  private final Clock clock;

  public SendStartingSoonReminders(SubstitutionStore store, AcademicStore academic, Clock clock) {
    this.store = store;
    this.checks = new RequesterChecks(store, academic, clock);
    this.clock = clock;
  }

  public long run() {
    LocalDate today = LocalDate.now(clock);
    if (!checks.isSchoolDay(today)) {
      return 0;
    }
    long deadline = System.nanoTime() + BUDGET.toNanos();
    long created = 0;
    for (SubstitutionId id : store.findConfirmedOn(today)) {
      if (System.nanoTime() >= deadline) {
        break;
      }
      try {
        created += remind(id, today);
      } catch (RuntimeException e) {
        log.error("Substitution {} not reminded before its lesson", id, e);
      }
    }
    return created;
  }

  private int remind(SubstitutionId id, LocalDate today) {
    Instant now = clock.instant();
    Optional<Substitution> read = store.find(id);
    if (read.isEmpty()
        || NotificationPolicy.startingSoon(read.get(), now, clock.getZone()).isEmpty()) {
      return 0;
    }
    return store.inTransaction(
        tx -> {
          Substitution s = tx.substitution(id).orElse(null);
          if (s == null) {
            return 0;
          }
          List<Notification> reminders =
              Outbox.of(tx, null, NotificationPolicy.startingSoon(s, now, clock.getZone()), clock)
                  .stream()
                  .map(
                      n ->
                          n.withId(
                              Notification.startingSoonId(n.substitutionId(), today, n.userId())))
                  .toList();
          Set<String> sent =
              tx.existingNotifications(reminders.stream().map(Notification::id).toList());
          List<Notification> fresh =
              reminders.stream().filter(n -> !sent.contains(n.id())).toList();
          fresh.forEach(tx::add);
          return fresh.size();
        });
  }
}
