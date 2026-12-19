package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictDetector;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ReopenSubstitution {

  private record Outcome(
      Substitution substitution, List<Conflict> conflicts, boolean substituteDropped) {}

  private final SubstitutionStore store;
  private final Clock clock;
  private final RequesterChecks checks;
  private final ConflictDetector detector = new ConflictDetector();

  public ReopenSubstitution(SubstitutionStore store, AcademicStore academic, Clock clock) {
    this.store = store;
    this.clock = clock;
    this.checks = new RequesterChecks(store, academic, clock);
  }

  public record Reopened(Substitution substitution, boolean substituteDropped) {}

  private boolean swapSidePasses(Substitution s, ClassSwap swap) {
    checks.requireSwapDate(swap.date());
    checks.activeLesson(swap.lesson().offeringId());
    checks.activeTimeSlots(swap.timeSlots().stream().map(TimeSlotSnapshot::timeSlotId).toList());
    return checks.swapRuleViolations(swap, s.lesson(), s.date(), s.timeSlots()).isEmpty();
  }

  public Reopened reopen(CurrentUser actor, String id, long expectedVersion) {
    SubstitutionId substitutionId = Commands.id(id);
    Substitution read = store.find(substitutionId).orElseThrow(Commands::notFound);
    if (Commands.alreadyDone(read, expectedVersion, s -> reopenedBy(s, actor))) {
      return new Reopened(read, false);
    }
    Person actorPerson = Commands.person(store, actor);
    Instant now = clock.instant();
    read.reopen(actorPerson, actor.isAdmin(), now);
    List<TimeSlotId> slotIds = read.timeSlots().stream().map(TimeSlotSnapshot::timeSlotId).toList();
    Set<TimeSlotId> received =
        checks
            .require(
                read.requester().id(), read.date(), read.lesson().offeringId(), slotIds, read.id())
            .received();
    checks.activeLesson(read.lesson().offeringId());
    checks.activeTimeSlots(slotIds);
    Person substitute = read.substitute();
    List<TeachingSchedule> substituteLessons = List.of();
    List<TeachingSchedule> eligibilityLessons = List.of();
    List<TeachingSchedule> requesterSwapLessons = List.of();
    boolean substituteEligible = false;
    if (substitute != null) {
      try {
        eligibilityLessons =
            checks.eligibilityLessons(
                checks.requireEligibleSubstitute(substitute.id(), read.date()));
        substituteLessons = checks.lessonsOn(substitute.id(), read.date());
        ClassSwap swap = read.classSwap();
        substituteEligible = swap == null || swapSidePasses(read, swap);
        if (swap != null) {
          requesterSwapLessons = checks.lessonsOn(read.requester().id(), swap.date());
        }
      } catch (DomainException e) {
        substituteEligible = false;
      }
    }
    boolean eligibleBefore = substituteEligible;
    List<TeachingSchedule> lessons = substituteLessons;
    List<TeachingSchedule> adminLessons = eligibilityLessons;
    List<TeachingSchedule> swapLessons = requesterSwapLessons;

    Outcome outcome =
        store.inTransaction(
            tx -> {
              Substitution current =
                  tx.substitution(substitutionId).orElseThrow(Commands::notFound);
              if (Commands.alreadyDone(current, expectedVersion, s -> reopenedBy(s, actor))) {
                return new Outcome(current, List.of(), false);
              }
              RequesterChecks.requireRequesterStillEligible(tx.teacher(current.requester().id()));
              Substitution kept = current.reopen(actorPerson, actor.isAdmin(), true, now);
              Map<String, ScheduleLock> locks = new LinkedHashMap<>();
              kept.emptyLocks().forEach(empty -> locks.put(empty.id(), tx.scheduleLock(empty)));
              RequesterChecks.requireStillReceived(
                  received,
                  kept,
                  locks.get(ScheduleLock.teacherLockId(kept.requester().id(), kept.date())));
              List<Conflict> conflicts =
                  detector.requesterAndClass(
                      kept,
                      locks.get(ScheduleLock.teacherLockId(kept.requester().id(), kept.date())),
                      locks.get(ScheduleLock.classLockId(kept.lesson().classId(), kept.date())));
              if (!conflicts.isEmpty()) {
                return new Outcome(null, conflicts, false);
              }
              boolean keep = false;
              if (kept.substitute() != null && eligibleBefore) {
                try {
                  RequesterChecks.requireSubstituteStillEligible(
                      tx.teacher(kept.substitute().id()), adminLessons, kept.date());
                  ClassSwap swap = kept.classSwap();
                  keep =
                      detector
                              .substitute(
                                  kept,
                                  kept.substitute().id(),
                                  locks.get(
                                      ScheduleLock.teacherLockId(
                                          kept.substitute().id(), kept.date())),
                                  lessons)
                              .isEmpty()
                          && (swap == null
                              || detector
                                  .swapSide(
                                      kept,
                                      locks.get(
                                          ScheduleLock.teacherLockId(
                                              kept.requester().id(), swap.date())),
                                      locks.get(
                                          ScheduleLock.classLockId(
                                              kept.lesson().classId(), swap.date())),
                                      swapLessons)
                                  .isEmpty());
                } catch (DomainException e) {
                  keep = false;
                }
              }
              Substitution reopened =
                  keep || kept.substitute() == null
                      ? kept
                      : current.reopen(actorPerson, actor.isAdmin(), false, now);
              List<ScheduleLock> written =
                  locks.values().stream().map(lock -> lock.holding(reopened)).toList();
              DependencyIndex.Writes index = DependencyIndex.of(tx, current, reopened, written);
              List<Notification> notifications =
                  Outbox.of(
                      tx, actor.id(), NotificationPolicy.reopened(current, index.after()), clock);
              tx.save(index.after());
              index.swaps().forEach(tx::save);
              tx.add(SubstitutionEvent.reopened(current, index.after()));
              written.forEach(tx::save);
              notifications.forEach(tx::add);
              return new Outcome(index.after(), List.of(), current.substitute() != null && !keep);
            });
    if (!outcome.conflicts().isEmpty()) {
      throw checks.conflictWithNames(outcome.conflicts());
    }
    return new Reopened(outcome.substitution(), outcome.substituteDropped());
  }

  private static boolean reopenedBy(Substitution s, CurrentUser actor) {
    return s.status() != SubstitutionStatus.CANCELLED
        && s.reopening() != null
        && s.reopening().by().id().equals(actor.id());
  }
}
