package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SubstitutionTick {

  public record Result(long completed, long tasksDone, long reviewFlagged) {}

  static final Duration COMPLETION_BUDGET = Duration.ofSeconds(20);
  static final Duration TASKS_BUDGET = Duration.ofSeconds(25);
  static final Duration SWEEP_BUDGET = Duration.ofSeconds(10);

  static final Duration TASK_GRACE = Duration.ofMinutes(1);

  private static final int BATCH = 100;
  private static final Logger log = LoggerFactory.getLogger(SubstitutionTick.class);

  private final SubstitutionStore store;
  private final ReviewSubstitutions review;
  private final CascadeDeactivation cascade;
  private final Clock clock;

  public SubstitutionTick(
      SubstitutionStore store,
      ReviewSubstitutions review,
      CascadeDeactivation cascade,
      Clock clock) {
    this.store = store;
    this.review = review;
    this.cascade = cascade;
    this.clock = clock;
  }

  public Result run() {
    long completed = complete();
    long tasksDone = 0;
    long flagged = 0;
    long deadline = System.nanoTime() + TASKS_BUDGET.toNanos();
    for (MaintenanceTask task : store.findPendingTasks(clock.instant().minus(TASK_GRACE), BATCH)) {
      if (System.nanoTime() >= deadline) {
        break;
      }
      try {
        switch (task.type()) {
          case REVALIDATE -> {
            ReviewSubstitutions.Outcome outcome = review.process(task, ReviewSubstitutions.BUDGET);
            flagged += outcome.flagged();
            tasksDone += outcome.done() ? 1 : 0;
          }
          case DEACTIVATION_CASCADE ->
              tasksDone += cascade.process(task, ReviewSubstitutions.BUDGET) ? 1 : 0;
        }
      } catch (RuntimeException e) {
        log.error("Task {} not resumed", task.id(), e);
      }
    }
    sweep();
    return new Result(completed, tasksDone, flagged);
  }

  private long complete() {
    long deadline = System.nanoTime() + COMPLETION_BUDGET.toNanos();
    long completed = 0;
    for (SubstitutionId id : store.findDueForCompletion(clock.instant(), BATCH)) {
      if (System.nanoTime() >= deadline) {
        break;
      }
      try {
        completed += complete(id) ? 1 : 0;
      } catch (RuntimeException e) {
        log.error("Substitution {} not completed", id, e);
      }
    }
    return completed;
  }

  boolean complete(SubstitutionId id) {
    Instant now = clock.instant();
    return store.inTransaction(
        tx -> {
          Substitution current = tx.substitution(id).orElse(null);
          if (current == null
              || current.status() != SubstitutionStatus.CONFIRMED
              || now.isBefore(current.completesAt(clock.getZone()))) {
            return false;
          }
          Substitution completed = current.complete(now, clock.getZone());
          List<Substitution> swaps = DependencyIndex.restated(tx, completed);
          tx.save(completed);
          swaps.forEach(tx::save);
          completed.participantIds().forEach(tx::markAchievementsStale);
          tx.add(SubstitutionEvent.completed(current, completed));
          if (current.review() != null) {
            tx.add(SubstitutionEvent.reviewResolved(completed, null, now));
          }
          return true;
        });
  }

  private void sweep() {
    long deadline = System.nanoTime() + SWEEP_BUDGET.toNanos();
    long pruned = 0;
    for (SubstitutionId id : store.findWithDependents()) {
      if (System.nanoTime() >= deadline) {
        break;
      }
      try {
        pruned +=
            store.inTransaction(
                tx -> {
                  Substitution swap = tx.substitution(id).orElse(null);
                  Substitution live =
                      swap == null ? null : DependencyIndex.live(swap, tx::substitution);
                  if (live == swap) {
                    return 0;
                  }
                  tx.save(live);
                  return 1;
                });
      } catch (RuntimeException e) {
        log.error("Swap {} not swept", id, e);
      }
    }
    if (pruned > 0) {
      log.info("The tick pruned the dependency index of {} swap(s)", pruned);
    }
  }
}
