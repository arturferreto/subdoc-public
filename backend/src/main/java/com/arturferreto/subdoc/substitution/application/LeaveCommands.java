package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.Justification;
import com.arturferreto.subdoc.substitution.domain.LeaveNotices;
import com.arturferreto.subdoc.substitution.domain.LeaveNotices.Cancelled;
import com.arturferreto.subdoc.substitution.domain.LeaveRef;
import com.arturferreto.subdoc.substitution.domain.LessonProblem;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Reason;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LeaveCommands {

  private static final Logger log = LoggerFactory.getLogger(LeaveCommands.class);

  private static final Set<SubstitutionStatus> CLOSED =
      Set.of(SubstitutionStatus.COMPLETED, SubstitutionStatus.CANCELLED);

  private static final Comparator<SubstitutionSummary> BY_TIME =
      Comparator.comparing(SubstitutionSummary::date)
          .thenComparing(s -> s.range().start(), Comparator.<LocalTime>naturalOrder())
          .thenComparing(s -> s.id().value());

  public record AcceptItem(String substitutionId, Long version) {}

  public record LessonResult(
      LeaveLessonOutcome outcome,
      String substitutionId,
      SubstitutionSummary substitution,
      LessonProblem problem,
      Instant confirmedAt) {

    static LessonResult done(Substitution s) {
      return new LessonResult(
          LeaveLessonOutcome.DONE,
          s.id().value(),
          SubstitutionSummary.of(s),
          null,
          s.confirmation() == null ? null : s.confirmation().at());
    }

    static LessonResult skipped(SubstitutionSummary s) {
      return new LessonResult(LeaveLessonOutcome.SKIPPED, s.id().value(), s, null, null);
    }

    static LessonResult failed(String id, SubstitutionSummary s, DomainException e) {
      return new LessonResult(LeaveLessonOutcome.FAILED, id, s, LessonProblem.of(e), null);
    }

    String acceptance() {
      return substitutionId
          + "@"
          + substitution.substitute().id().value()
          + "@"
          + confirmedAt.truncatedTo(ChronoUnit.MICROS);
    }
  }

  @FunctionalInterface
  private interface Command {
    LessonResult apply(SubstitutionSummary lesson);
  }

  private final SubstitutionStore store;
  private final Clock clock;
  private final AnswerSubstitution answers;
  private final CancelSubstitution cancels;
  private final UpdateSubstitution updates;
  private final Supplier<ExecutorService> executors;

  public LeaveCommands(
      SubstitutionStore store,
      Clock clock,
      AnswerSubstitution answers,
      CancelSubstitution cancels,
      UpdateSubstitution updates) {
    this(store, clock, answers, cancels, updates, Executors::newVirtualThreadPerTaskExecutor);
  }

  LeaveCommands(
      SubstitutionStore store,
      Clock clock,
      AnswerSubstitution answers,
      CancelSubstitution cancels,
      UpdateSubstitution updates,
      Supplier<ExecutorService> executors) {
    this.store = store;
    this.clock = clock;
    this.answers = answers;
    this.cancels = cancels;
    this.updates = updates;
    this.executors = executors;
  }

  public List<LessonResult> accept(CurrentUser actor, String leaveId, List<AcceptItem> items) {
    requireItems(items);
    List<SubstitutionSummary> lessons = lessonsOf(leaveId);
    Map<String, SubstitutionSummary> byId =
        lessons.stream().collect(Collectors.toMap(s -> s.id().value(), Function.identity()));
    List<LessonResult> results =
        LeaveLanes.run(
            executors,
            items.stream()
                .map(item -> byId.get(item.substitutionId()))
                .map(lesson -> lesson == null ? null : lesson.date())
                .toList(),
            i -> isSwap(byId.get(items.get(i).substitutionId())),
            i -> {
              AcceptItem item = items.get(i);
              SubstitutionSummary lesson = byId.get(item.substitutionId());
              if (lesson == null) {
                return LessonResult.failed(
                    item.substitutionId(),
                    null,
                    new DomainException(ProblemCode.NOT_FOUND, "Not a lesson of this absence"));
              }
              if (lesson.substitute() == null || !lesson.substitute().id().equals(actor.id())) {
                return LessonResult.failed(
                    item.substitutionId(),
                    lesson,
                    new DomainException(
                        ProblemCode.NOT_DESIGNATED_SUBSTITUTE,
                        "Only the designated teacher accepts in bulk"));
              }
              return run(
                  lesson,
                  l ->
                      LessonResult.done(
                          answers
                              .accept(actor, item.substitutionId(), item.version(), false)
                              .substitution()));
            });
    List<LessonResult> accepted =
        results.stream().filter(r -> r.outcome() == LeaveLessonOutcome.DONE).toList();
    if (!accepted.isEmpty()) {
      Set<String> now = new HashSet<>();
      accepted.forEach(r -> now.add(r.substitutionId()));
      long waiting =
          lessons.stream()
              .filter(
                  s ->
                      s.substitute() != null
                          && s.substitute().id().equals(actor.id())
                          && s.status() == SubstitutionStatus.WAITING_CONFIRMATION
                          && !now.contains(s.id().value()))
              .count();
      announceAccepted(actor, lessons.getFirst().leave(), accepted, waiting);
    }
    return results;
  }

  private void announceAccepted(
      CurrentUser actor, LeaveRef leave, List<LessonResult> accepted, long waiting) {
    try {
      tellAccepted(actor, leave, accepted, waiting);
    } catch (RuntimeException e) {
      log.error(
          "Lessons of absence {} were accepted but not announced yet: a repetition sends it",
          leave.id(),
          e);
      throw e;
    }
  }

  private void tellAccepted(
      CurrentUser actor, LeaveRef leave, List<LessonResult> accepted, long waiting) {
    store.inTransaction(
        tx -> {
          Set<String> announced = new HashSet<>(tx.acceptancesAnnounced(leave.id()));
          List<LessonResult> fresh =
              accepted.stream().filter(r -> !announced.contains(r.acceptance())).toList();
          if (fresh.isEmpty()) {
            return null;
          }
          List<String> batch = fresh.stream().map(LessonResult::acceptance).toList();
          List<Notification> notices =
              LeaveOutbox.of(
                  tx,
                  actor.id(),
                  leave,
                  List.of(
                      LeaveNotices.accepted(
                          leave,
                          fresh.stream().map(LessonResult::substitution).sorted(BY_TIME).toList(),
                          waiting)),
                  clock,
                  batch);
          announced.addAll(batch);
          tx.saveAcceptancesAnnounced(
              leave.id(),
              announced,
              leave.endDate().plusDays(30).atStartOfDay(clock.getZone()).toInstant());
          notices.forEach(tx::add);
          return null;
        });
  }

  public List<LessonResult> cancel(CurrentUser actor, String leaveId, String reason) {
    String checked = Reason.of("cancellation_reason", reason);
    List<SubstitutionSummary> lessons = lessonsOf(leaveId);
    Person requester = lessons.getFirst().requester();
    if (!actor.isAdmin() && !requester.id().equals(actor.id())) {
      throw new DomainException(
          ProblemCode.FORBIDDEN, "Only the requester or an ADMIN cancels an absence");
    }
    SubstitutionStatus[] statuses = new SubstitutionStatus[lessons.size()];
    List<LessonResult> results =
        LeaveLanes.run(
            executors,
            lessons.stream().map(SubstitutionSummary::date).toList(),
            i -> isSwap(lessons.get(i)),
            i ->
                run(
                    lessons.get(i),
                    lesson -> {
                      Substitution s = latest(lesson);
                      statuses[i] = s.status();
                      if (s.status() == SubstitutionStatus.CANCELLED) {
                        boolean again =
                            s.cancellation().by() != null
                                && s.cancellation().by().id().equals(actor.id())
                                && checked.equals(s.cancellation().reason());
                        return again
                            ? LessonResult.done(s)
                            : LessonResult.skipped(SubstitutionSummary.of(s));
                      }
                      if (s.status() == SubstitutionStatus.COMPLETED) {
                        return LessonResult.skipped(SubstitutionSummary.of(s));
                      }
                      return LessonResult.done(
                          cancels.cancel(actor, s.id().value(), s.version(), checked, false));
                    }));
    List<Cancelled> cancelled = new ArrayList<>();
    for (int i = 0; i < lessons.size(); i++) {
      LessonResult result = results.get(i);
      if (result.outcome() == LeaveLessonOutcome.DONE) {
        SubstitutionStatus before = statuses[i];
        cancelled.add(
            new Cancelled(
                before == SubstitutionStatus.CANCELLED
                    ? result.substitution().substitute() == null
                        ? SubstitutionStatus.PENDING_SUBSTITUTE
                        : SubstitutionStatus.WAITING_CONFIRMATION
                    : before,
                result.substitution()));
      }
    }
    if (!cancelled.isEmpty()) {
      LeaveRef leave = lessons.getFirst().leave();
      announce(
          actor, leave, LeaveNotices.cancelled(leave, cancelled, Commands.person(store, actor)));
    }
    return results;
  }

  public List<LessonResult> justify(
      CurrentUser actor, String leaveId, String justification, Boolean declaration) {
    List<FieldViolation> violations = new ArrayList<>();
    try {
      Justification.of(justification);
    } catch (DomainException e) {
      violations.addAll(e.violations());
    }
    if (!Boolean.TRUE.equals(declaration)) {
      violations.add(
          new FieldViolation(
              "has_activity_declaration",
              FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED,
              "The declaration is made again with the justification (§27)"));
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    List<SubstitutionSummary> lessons = lessonsOf(leaveId);
    if (!lessons.getFirst().requester().id().equals(actor.id())) {
      throw new DomainException(
          ProblemCode.JUSTIFICATION_OWNER_ONLY, "Only the requester changes the justification");
    }
    return forEach(
        lessons,
        lesson -> {
          Substitution s = latest(lesson);
          return CLOSED.contains(s.status())
              ? LessonResult.skipped(SubstitutionSummary.of(s))
              : LessonResult.done(
                  updates
                      .updateJustification(actor, s.id().value(), s.version(), justification, true)
                      .substitution());
        });
  }

  private Substitution latest(SubstitutionSummary lesson) {
    return store.findWithoutJustification(List.of(lesson.id())).stream()
        .findFirst()
        .orElseThrow(Commands::notFound);
  }

  private List<LessonResult> forEach(List<SubstitutionSummary> lessons, Command command) {
    return LeaveLanes.run(
        executors,
        lessons.stream().map(SubstitutionSummary::date).toList(),
        i -> isSwap(lessons.get(i)),
        i -> run(lessons.get(i), command));
  }

  private static LessonResult run(SubstitutionSummary lesson, Command command) {
    try {
      return command.apply(lesson);
    } catch (DomainException e) {
      return LessonResult.failed(lesson.id().value(), lesson, e);
    } catch (RuntimeException e) {
      log.error("Lesson {} of absence {} not changed", lesson.id(), lesson.leave().id(), e);
      return LessonResult.failed(
          lesson.id().value(),
          lesson,
          new DomainException(ProblemCode.INTERNAL_ERROR, "The lesson could not be changed"));
    }
  }

  private void announce(CurrentUser actor, LeaveRef leave, List<LeaveNotices.Notice> notices) {
    store.inTransaction(
        tx -> {
          List<Notification> added = LeaveOutbox.of(tx, actor.id(), leave, notices, clock);
          added.forEach(tx::add);
          return null;
        });
  }

  private List<SubstitutionSummary> lessonsOf(String leaveId) {
    List<SubstitutionSummary> lessons =
        leaveId == null || !leaveId.matches("[A-Za-z0-9_-]{1,64}")
            ? List.of()
            : store.findLeaveLessons(leaveId).stream().sorted(BY_TIME).toList();
    if (lessons.isEmpty()) {
      throw new DomainException(ProblemCode.NOT_FOUND, "The absence does not exist");
    }
    return lessons;
  }

  private static boolean isSwap(SubstitutionSummary lesson) {
    return lesson != null && lesson.type() == SubstitutionType.CLASS_SWAP;
  }

  private static void requireItems(List<AcceptItem> items) {
    List<FieldViolation> violations = new ArrayList<>();
    if (items == null || items.isEmpty()) {
      violations.add(CreateSubstitution.required("items"));
    } else if (items.size() > CreateLeave.MAX_LESSONS) {
      violations.add(CreateSubstitution.invalidValue("items", "At most 200 items"));
    } else {
      Set<String> seen = new HashSet<>();
      for (int i = 0; i < items.size(); i++) {
        AcceptItem item = items.get(i);
        String prefix = "items[" + i + "].";
        if (item == null || item.substitutionId() == null) {
          violations.add(CreateSubstitution.required(prefix + "substitution_id"));
        } else if (!seen.add(item.substitutionId())) {
          violations.add(
              CreateSubstitution.invalidValue(prefix + "substitution_id", "Repeated lesson"));
        }
        if (item != null && item.version() == null) {
          violations.add(CreateSubstitution.required(prefix + "version"));
        }
      }
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
  }
}
