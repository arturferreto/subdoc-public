package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictDetector;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Release;
import com.arturferreto.subdoc.substitution.domain.Released;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class AnswerSubstitution {

  public record Answered(Substitution substitution, Release release, boolean actedOnBehalf) {}

  private final SubstitutionStore store;
  private final Clock clock;
  private final RequesterChecks checks;
  private final ConflictDetector detector = new ConflictDetector();

  public AnswerSubstitution(SubstitutionStore store, AcademicStore academic, Clock clock) {
    this.store = store;
    this.clock = clock;
    this.checks = new RequesterChecks(store, academic, clock);
  }

  public Answered accept(CurrentUser actor, String id, long expectedVersion) {
    return accept(actor, id, expectedVersion, true);
  }

  Answered accept(CurrentUser actor, String id, long expectedVersion, boolean notify) {
    SubstitutionId substitutionId = Commands.id(id);
    Substitution read = store.find(substitutionId).orElseThrow(Commands::notFound);
    if (Commands.alreadyDone(read, expectedVersion, s -> acceptedBy(s, actor))) {
      return answered(read, null);
    }
    Person actorPerson = Commands.person(store, actor);
    Instant now = clock.instant();
    read.accept(actorPerson, actor.isAdmin(), now);
    List<TeachingSchedule> eligibilityLessons =
        checks.eligibilityLessons(
            checks.requireEligibleSubstitute(read.substitute().id(), read.date()));
    List<TeachingSchedule> lessons = checks.lessonsOn(read.substitute().id(), read.date());
    List<TeachingSchedule> swapLessons =
        read.classSwap() == null
            ? List.of()
            : checks.lessonsOn(read.requester().id(), read.classSwap().date());

    Outcome outcome =
        store.inTransaction(
            tx -> {
              Substitution current =
                  tx.substitution(substitutionId).orElseThrow(Commands::notFound);
              if (Commands.alreadyDone(current, expectedVersion, s -> acceptedBy(s, actor))) {
                return new Outcome(current, List.of());
              }
              Substitution accepted = current.accept(actorPerson, actor.isAdmin(), now);
              RequesterChecks.requireSubstituteStillEligible(
                  tx.teacher(accepted.substitute().id()), eligibilityLessons, accepted.date());
              Map<String, ScheduleLock> locks = readLocks(tx, accepted.emptyLocks());
              List<Conflict> conflicts =
                  new ArrayList<>(
                      detector.substitute(
                          accepted,
                          accepted.substitute().id(),
                          locks.get(
                              ScheduleLock.teacherLockId(
                                  accepted.substitute().id(), accepted.date())),
                          lessons));
              ClassSwap swap = accepted.classSwap();
              if (swap != null) {
                conflicts.addAll(
                    detector.swapSide(
                        accepted,
                        locks.get(
                            ScheduleLock.teacherLockId(accepted.requester().id(), swap.date())),
                        locks.get(
                            ScheduleLock.classLockId(accepted.lesson().classId(), swap.date())),
                        swapLessons));
              }
              if (!conflicts.isEmpty()) {
                return new Outcome(null, conflicts);
              }
              List<ScheduleLock> written =
                  locks.values().stream().map(lock -> lock.holding(accepted)).toList();
              DependencyIndex.Writes index = DependencyIndex.of(tx, current, accepted, written);
              List<Notification> notifications =
                  notify
                      ? Outbox.of(tx, actor.id(), NotificationPolicy.accepted(index.after()), clock)
                      : List.of();
              tx.save(index.after());
              index.swaps().forEach(tx::save);
              tx.add(SubstitutionEvent.accepted(current, index.after()));
              written.forEach(tx::save);
              notifications.forEach(tx::add);
              return new Outcome(index.after(), List.of());
            });
    if (!outcome.conflicts().isEmpty()) {
      throw checks.conflictWithNames(outcome.conflicts());
    }
    return answered(outcome.substitution(), null);
  }

  public Answered volunteer(CurrentUser actor, String id, long expectedVersion) {
    SubstitutionId substitutionId = Commands.id(id);
    Substitution read = store.find(substitutionId).orElseThrow(Commands::notFound);
    if (Commands.alreadyDone(read, expectedVersion, s -> volunteeredBy(s, actor))) {
      return answered(read, null);
    }
    Person actorPerson = Commands.person(store, actor);
    Instant now = clock.instant();
    read.volunteer(actorPerson, now, clock.getZone());
    checks.requireSchoolDayFromToday(read.date());
    List<TeachingSchedule> eligibilityLessons =
        checks.eligibilityLessons(checks.requireEligibleSubstitute(actor.id(), read.date()));
    List<TeachingSchedule> lessons = checks.lessonsOn(actor.id(), read.date());

    Outcome outcome =
        store.inTransaction(
            tx -> {
              Substitution current =
                  tx.substitution(substitutionId).orElseThrow(Commands::notFound);
              if (Commands.alreadyDone(current, expectedVersion, s -> volunteeredBy(s, actor))) {
                return new Outcome(current, List.of());
              }
              Substitution after = current.volunteer(actorPerson, now, clock.getZone());
              RequesterChecks.requireSubstituteStillEligible(
                  tx.teacher(actor.id()), eligibilityLessons, after.date());
              Map<String, ScheduleLock> locks = readLocks(tx, after.emptyLocks());
              List<Conflict> conflicts =
                  detector.substitute(
                      after,
                      actor.id(),
                      locks.get(ScheduleLock.teacherLockId(actor.id(), after.date())),
                      lessons);
              if (!conflicts.isEmpty()) {
                return new Outcome(null, conflicts);
              }
              List<ScheduleLock> written =
                  locks.values().stream().map(lock -> lock.holding(after)).toList();
              DependencyIndex.Writes index = DependencyIndex.of(tx, current, after, written);
              List<Notification> notifications =
                  Outbox.of(tx, actor.id(), NotificationPolicy.volunteered(index.after()), clock);
              tx.save(index.after());
              index.swaps().forEach(tx::save);
              tx.add(SubstitutionEvent.volunteered(current, index.after()));
              written.forEach(tx::save);
              notifications.forEach(tx::add);
              return new Outcome(index.after(), List.of());
            });
    if (!outcome.conflicts().isEmpty()) {
      throw checks.conflictWithNames(outcome.conflicts());
    }
    return answered(outcome.substitution(), null);
  }

  private static boolean volunteeredBy(Substitution s, CurrentUser actor) {
    return acceptedBy(s, actor) && s.substitute().id().equals(actor.id());
  }

  public Answered decline(CurrentUser actor, String id, long expectedVersion, String reason) {
    return release(
        actor,
        id,
        expectedVersion,
        Release.Kind.DECLINED,
        (current, actorPerson) ->
            current.decline(actorPerson, actor.isAdmin(), reason, clock.instant()));
  }

  public Answered withdraw(CurrentUser actor, String id, long expectedVersion, String reason) {
    return release(
        actor,
        id,
        expectedVersion,
        Release.Kind.WITHDRAWN,
        (current, actorPerson) ->
            current.withdraw(actorPerson, reason, clock.instant(), clock.getZone()));
  }

  private interface Releasing {
    Released apply(Substitution current, Person actorPerson);
  }

  private Answered release(
      CurrentUser actor, String id, long expectedVersion, Release.Kind kind, Releasing command) {
    SubstitutionId substitutionId = Commands.id(id);
    Person actorPerson = Commands.person(store, actor);
    Answered answer =
        store.inTransaction(
            tx -> {
              Substitution current =
                  DependencyIndex.live(
                      tx.substitution(substitutionId).orElseThrow(Commands::notFound),
                      tx::substitution);
              if (Commands.alreadyDone(current, expectedVersion, s -> releasedBy(s, actor, kind))) {
                return new Answered(current, null, false);
              }
              Released released = command.apply(current, actorPerson);
              Substitution after = released.substitution();
              Map<String, ScheduleLock> locks = readLocks(tx, current.emptyLocks());
              List<ScheduleLock> written =
                  locks.values().stream().map(lock -> lock.holding(after)).toList();
              DependencyIndex.Writes index = DependencyIndex.of(tx, current, after, written);
              List<Notification> notifications =
                  Outbox.of(tx, actor.id(), NotificationPolicy.released(current, released), clock);
              tx.save(index.after());
              index.swaps().forEach(tx::save);
              tx.add(SubstitutionEvent.released(current, released));
              tx.add(substitutionId, released.release());
              written.forEach(tx::save);
              notifications.forEach(tx::add);
              return answered(index.after(), released.release());
            });
    return answer.release() != null
        ? answer
        : answered(
            answer.substitution(), store.findLastRelease(answer.substitution()).orElse(null));
  }

  private static Map<String, ScheduleLock> readLocks(
      SubstitutionTransaction tx, List<ScheduleLock> empties) {
    Map<String, ScheduleLock> locks = new LinkedHashMap<>();
    empties.forEach(empty -> locks.put(empty.id(), tx.scheduleLock(empty)));
    return locks;
  }

  private static Answered answered(Substitution s, Release release) {
    boolean onBehalf =
        release != null
            ? release.actedBy() != null
            : s.confirmation() != null && !s.confirmation().by().id().equals(s.substitute().id());
    return new Answered(s, release, onBehalf);
  }

  private static boolean acceptedBy(Substitution s, CurrentUser actor) {
    return s.status() == SubstitutionStatus.CONFIRMED
        && s.confirmation() != null
        && s.confirmation().by().id().equals(actor.id())
        && s.confirmation().at().equals(s.updatedAt());
  }

  private boolean releasedBy(Substitution s, CurrentUser actor, Release.Kind kind) {
    return s.status() == SubstitutionStatus.PENDING_SUBSTITUTE
        && store
            .findLastRelease(s)
            .filter(r -> r.kind() == kind && r.at().equals(s.updatedAt()))
            .filter(r -> (r.actedBy() == null ? r.teacher() : r.actedBy()).id().equals(actor.id()))
            .isPresent();
  }

  private record Outcome(Substitution substitution, List<Conflict> conflicts) {}
}
