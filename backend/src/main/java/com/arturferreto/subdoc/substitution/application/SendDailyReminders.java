package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SendDailyReminders {

  public record Sent(long created, boolean complete) {}

  static final Duration BUDGET = Duration.ofSeconds(120);

  private static final Logger log = LoggerFactory.getLogger(SendDailyReminders.class);

  private final SubstitutionStore store;
  private final RequesterChecks checks;
  private final Clock clock;
  private final Duration budget;

  public SendDailyReminders(SubstitutionStore store, AcademicStore academic, Clock clock) {
    this(store, academic, clock, BUDGET);
  }

  SendDailyReminders(
      SubstitutionStore store, AcademicStore academic, Clock clock, Duration budget) {
    this.store = store;
    this.checks = new RequesterChecks(store, academic, clock);
    this.clock = clock;
    this.budget = budget;
  }

  public Sent send(LocalDate day) {
    if (!checks.isSchoolDay(day)) {
      return new Sent(0, true);
    }
    long deadline = System.nanoTime() + budget.toNanos();
    long created = 0;
    boolean complete = true;
    for (SubstitutionId id : store.findConfirmedOn(day)) {
      if (System.nanoTime() >= deadline) {
        return new Sent(created, false);
      }
      try {
        created += remind(id, day);
      } catch (RuntimeException e) {
        complete = false;
        log.error("Substitution {} not reminded", id, e);
      }
    }
    return new Sent(created, complete);
  }

  private int remind(SubstitutionId id, LocalDate day) {
    return store.inTransaction(
        tx -> {
          Substitution s = tx.substitution(id).orElse(null);
          if (s == null
              || s.status() != SubstitutionStatus.CONFIRMED
              || !(s.date().equals(day)
                  || (s.classSwap() != null && s.classSwap().date().equals(day)))) {
            return 0;
          }
          List<Notification> reminders =
              Outbox.of(tx, null, NotificationPolicy.reminder(s, day), clock).stream()
                  .map(n -> n.withId(Notification.reminderId(n.substitutionId(), day, n.userId())))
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
