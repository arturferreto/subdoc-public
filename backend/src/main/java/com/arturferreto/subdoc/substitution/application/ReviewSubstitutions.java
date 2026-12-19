package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.maintenance.domain.Selector.Field;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.application.RequesterChecks.ReviewProblem;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ReviewSubstitutions {

  static final Duration BUDGET = Duration.ofSeconds(10);

  private static final Logger log = LoggerFactory.getLogger(ReviewSubstitutions.class);

  private static final List<String> EVERY_WEEKDAY =
      Arrays.stream(DayOfWeek.values()).map(DayOfWeek::name).toList();

  private final SubstitutionStore store;
  private final Clock clock;
  private final RequesterChecks checks;

  public ReviewSubstitutions(SubstitutionStore store, AcademicStore academic, Clock clock) {
    this.store = store;
    this.clock = clock;
    this.checks = new RequesterChecks(store, academic, clock);
  }

  record Outcome(long flagged, boolean done) {}

  public long process(MaintenanceTask task) {
    return process(task, BUDGET).flagged();
  }

  Outcome process(MaintenanceTask task, Duration budget) {
    long deadline = System.nanoTime() + budget.toNanos();
    long flagged = 0;
    boolean failed = false;
    for (Substitution s : selected(task.selectors())) {
      if (System.nanoTime() >= deadline) {
        return new Outcome(flagged, false);
      }
      try {
        flagged += revalidate(s.id(), task.createdById()) ? 1 : 0;
      } catch (RuntimeException e) {
        log.error("Substitution {} not revalidated by task {}", s.id(), task.id(), e);
        failed = true;
      }
    }
    if (!failed) {
      store.save(task.done(flagged));
    }
    return new Outcome(flagged, !failed);
  }

  public long count(List<Selector> selectors) {
    return selected(selectors).size();
  }

  private List<Substitution> selected(List<Selector> selectors) {
    return store.findOpenFrom(LocalDate.now(clock)).stream()
        .filter(s -> selectors.stream().anyMatch(selector -> matches(selector, s)))
        .toList();
  }

  private static boolean matches(Selector selector, Substitution s) {
    return dates(s).stream()
            .anyMatch(
                date ->
                    (selector.from() == null || !date.isBefore(selector.from()))
                        && (selector.to() == null || !date.isAfter(selector.to())))
        && selector.criteria().entrySet().stream()
            .allMatch(c -> values(c.getKey(), s).stream().anyMatch(c.getValue()::contains));
  }

  private static List<LocalDate> dates(Substitution s) {
    return s.classSwap() == null ? List.of(s.date()) : List.of(s.date(), s.classSwap().date());
  }

  private static List<String> values(Field field, Substitution s) {
    ClassSwap swap = s.classSwap();
    List<LessonRef> lessons =
        swap == null ? List.of(s.lesson()) : List.of(s.lesson(), swap.lesson());
    return switch (field) {
      case PARTICIPANT -> s.participantIds().stream().map(UserId::value).toList();
      case REQUESTER -> List.of(s.requester().id().value());
      case COURSE -> List.of(s.lesson().courseId().value());
      case CLASS -> List.of(s.lesson().classId().value());
      case SUBJECT -> lessons.stream().map(lesson -> lesson.subjectId().value()).toList();
      case OFFERING -> lessons.stream().map(lesson -> lesson.offeringId().value()).toList();
      case TIME_SLOT ->
          (swap == null
                  ? s.timeSlots().stream()
                  : Stream.concat(s.timeSlots().stream(), swap.timeSlots().stream()))
              .map(slot -> slot.timeSlotId().value())
              .toList();
      case WEEKDAY ->
          dates(s).stream()
              .flatMap(
                  date ->
                      date.getDayOfWeek() == DayOfWeek.SATURDAY
                          ? EVERY_WEEKDAY.stream()
                          : Stream.of(date.getDayOfWeek().name()))
              .toList();
    };
  }

  private boolean revalidate(SubstitutionId id, UserId actor) {
    LocalDate today = LocalDate.now(clock);
    return store.inTransaction(
        tx -> {
          Substitution current = tx.substitution(id).orElse(null);
          if (current == null
              || !current.isOpen()
              || current.lastDate().isBefore(today)
              || (current.review() != null && current.review().sticky())) {
            return false;
          }
          Map<String, ScheduleLock> locks = new HashMap<>();
          current.emptyLocks().forEach(empty -> locks.put(empty.id(), tx.scheduleLock(empty)));
          Optional<ReviewProblem> problem = checks.reviewProblemOf(current, locks);
          Instant now = clock.instant();
          if (problem.isPresent()) {
            Substitution flagged =
                current.flagged(problem.get().reason(), problem.get().side(), now);
            if (flagged == current) {
              return false;
            }
            List<Notification> notifications =
                Outbox.of(tx, actor, NotificationPolicy.reviewRequired(flagged), clock);
            tx.save(flagged);
            tx.add(SubstitutionEvent.reviewRequired(flagged, actor));
            notifications.forEach(tx::add);
            return true;
          }
          if (current.review() != null) {
            Substitution resolved = current.resolved();
            tx.save(resolved);
            tx.add(SubstitutionEvent.reviewResolved(resolved, actor, now));
          }
          return false;
        });
  }
}
