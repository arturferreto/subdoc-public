package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.DependentRef;
import com.arturferreto.subdoc.substitution.domain.LockEntry;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy.Notice;
import com.arturferreto.subdoc.substitution.domain.ReviewReasonCode;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.ScheduleSide;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CascadeDeactivation {

  public record Impact(
      long requesterOpen,
      long requesterPastKept,
      long substituteOpen,
      long substitutePastKept,
      long dependentsFlagged) {}

  private static final Logger log = LoggerFactory.getLogger(CascadeDeactivation.class);

  private final SubstitutionStore store;
  private final Clock clock;

  public CascadeDeactivation(SubstitutionStore store, Clock clock) {
    this.store = store;
    this.clock = clock;
  }

  public Impact impactOf(UserId user) {
    Instant now = clock.instant();
    long requesterOpen = 0;
    long requesterKept = 0;
    long substituteOpen = 0;
    long substituteKept = 0;
    long dependentsFlagged = 0;
    for (Substitution s : store.findOpenOf(user)) {
      boolean started = started(s, now);
      if (!started) {
        dependentsFlagged +=
            DependencyIndex.live(s, store::find).dependents().stream()
                .map(ref -> store.find(ref.substitutionId()))
                .filter(dependent -> dependent.isPresent() && dependent.get().isOpen())
                .filter(dependent -> !dependent.get().participantIds().contains(user))
                .count();
      }
      if (s.requester().id().equals(user)) {
        requesterOpen += started ? 0 : 1;
        requesterKept += started ? 1 : 0;
      } else {
        substituteOpen += started ? 0 : 1;
        substituteKept += started ? 1 : 0;
      }
    }
    return new Impact(
        requesterOpen, requesterKept, substituteOpen, substituteKept, dependentsFlagged);
  }

  public void process(MaintenanceTask task) {
    process(task, ReviewSubstitutions.BUDGET);
  }

  boolean process(MaintenanceTask task, Duration budget) {
    long deadline = System.nanoTime() + budget.toNanos();
    boolean failed = false;
    List<Substitution> open =
        store.findOpenOf(task.userId()).stream()
            .sorted(Comparator.comparing(s -> !s.dependents().isEmpty()))
            .toList();
    for (Substitution s : open) {
      if (System.nanoTime() >= deadline) {
        return false;
      }
      try {
        cascade(s.id(), task);
      } catch (RuntimeException e) {
        log.error("Substitution {} not cascaded by task {}", s.id(), task.id(), e);
        failed = true;
      }
    }
    if (!failed) {
      store.save(task.done(0));
    }
    return !failed;
  }

  private void cascade(SubstitutionId id, MaintenanceTask task) {
    UserId user = task.userId();
    Instant now = clock.instant();
    store.inTransaction(
        tx -> {
          Substitution read = tx.substitution(id).orElse(null);
          if (read == null || !read.isOpen()) {
            return null;
          }
          Substitution current = DependencyIndex.live(read, tx::substitution);
          if (started(current, now)) {
            ClassSwap swap = current.classSwap();
            if (swap != null
                && now.isBefore(
                    swap.date().atTime(swap.range().start()).atZone(clock.getZone()).toInstant())) {
              Substitution flagged =
                  current.flagged(ReviewReasonCode.PARTICIPANT_DEACTIVATED, ScheduleSide.SWAP, now);
              if (flagged != current) {
                List<Notification> notifications =
                    Outbox.of(
                        tx, task.createdById(), NotificationPolicy.reviewRequired(flagged), clock);
                tx.save(flagged);
                tx.add(SubstitutionEvent.reviewRequired(flagged, task.createdById()));
                notifications.forEach(tx::add);
              }
            }
            return null;
          }
          List<ScheduleLock> locks = current.emptyLocks().stream().map(tx::scheduleLock).toList();
          Substitution after;
          List<ScheduleLock> written;
          if (current.requester().id().equals(user)) {
            after = current.requesterDeactivated(task.createdById(), now);
            written = locks.stream().map(lock -> lock.releasing(id)).toList();
          } else if (current.substitute() != null && current.substitute().id().equals(user)) {
            Substitution left = current.substituteDeactivated(task.createdById(), now);
            after = left;
            written = locks.stream().map(lock -> lock.holding(left)).toList();
          } else {
            return null;
          }
          List<Substitution> lost = new ArrayList<>();
          List<Substitution> forgotten = new ArrayList<>();
          for (DependentRef ref : current.dependents()) {
            Substitution dependent = tx.substitution(ref.substitutionId()).orElse(null);
            if (dependent == null) {
              continue;
            }
            Substitution cleaned =
                dependent.withReliance(
                    dependent.reliesOnIds().stream().filter(swap -> !swap.equals(id)).toList());
            if (dependent.isOpen()) {
              lost.add(
                  cleaned.flagged(
                      ReviewReasonCode.DEPENDENCY_LOST, sideOf(dependent, id, locks), now));
            } else {
              forgotten.add(cleaned);
            }
          }
          List<ScheduleLock> cleaned = written.stream().map(lock -> lock.forgetting(id)).toList();
          DependencyIndex.Writes index =
              DependencyIndex.of(tx, current, after.withDependents(List.of()), cleaned);
          List<Notice> notices =
              new ArrayList<>(NotificationPolicy.userDeactivated(current, index.after()));
          lost.forEach(dependent -> notices.addAll(NotificationPolicy.reviewRequired(dependent)));
          List<Notification> notifications = Outbox.of(tx, task.createdById(), notices, clock);
          tx.save(index.after());
          index.swaps().forEach(tx::save);
          tx.add(SubstitutionEvent.userDeactivated(current, index.after()));
          for (Substitution dependent : lost) {
            tx.save(dependent);
            tx.add(SubstitutionEvent.reviewRequired(dependent, task.createdById()));
          }
          forgotten.forEach(tx::save);
          cleaned.forEach(tx::save);
          notifications.forEach(tx::add);
          return null;
        });
  }

  private static ScheduleSide sideOf(
      Substitution dependent, SubstitutionId swap, List<ScheduleLock> locks) {
    return locks.stream()
        .flatMap(lock -> lock.entries().stream())
        .filter(entry -> entry.substitutionId().equals(dependent.id()))
        .filter(entry -> swap.equals(entry.reliesOnId()))
        .map(LockEntry::side)
        .findFirst()
        .orElse(ScheduleSide.MAIN);
  }

  private boolean started(Substitution s, Instant now) {
    return !now.isBefore(s.startsAt(clock.getZone()));
  }
}
