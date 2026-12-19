package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapDraft;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapInput;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.Changes;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictDetector;
import com.arturferreto.subdoc.substitution.domain.Edited;
import com.arturferreto.subdoc.substitution.domain.Justification;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy.Notice;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.ReviewReasonCode;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class UpdateSubstitution {

  public record SubstitutionPatch(
      Patch<String> subjectOfferingId,
      Patch<String> substitutionDate,
      Patch<List<String>> timeSlotIds,
      Patch<String> justification,
      Patch<Boolean> hasActivityDeclaration,
      Patch<String> substitutionType,
      Patch<String> substituteTeacherId,
      Patch<SwapInput> classSwap) {

    public static SubstitutionPatch substitute(String substituteId, Boolean declaration) {
      return new SubstitutionPatch(
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          declaration == null ? Patch.absent() : Patch.of(declaration),
          Patch.absent(),
          Patch.of(substituteId),
          Patch.absent());
    }

    public static SubstitutionPatch swap(SwapInput swap) {
      return new SubstitutionPatch(
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          Patch.of(swap));
    }

    public static SubstitutionPatch removeSubstitute() {
      return new SubstitutionPatch(
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          Patch.of(null),
          Patch.absent());
    }

    public static SubstitutionPatch justification(String text, Boolean declaration) {
      return new SubstitutionPatch(
          Patch.absent(),
          Patch.absent(),
          Patch.absent(),
          Patch.of(text),
          declaration == null ? Patch.absent() : Patch.of(declaration),
          Patch.absent(),
          Patch.absent(),
          Patch.absent());
    }
  }

  public record Updated(Substitution substitution, boolean requiresReconfirmation) {}

  private record Draft(
      SubjectOfferingId offeringId,
      LocalDate date,
      List<TimeSlotId> timeSlotIds,
      Justification justification,
      boolean declared,
      Patch<UserId> substitute,
      SubstitutionType type,
      Patch<SwapDraft> swap) {}

  private record Outcome(Edited edited, List<Conflict> conflicts) {}

  private final SubstitutionStore store;
  private final Clock clock;
  private final RequesterChecks checks;
  private final ConflictDetector detector = new ConflictDetector();

  public UpdateSubstitution(SubstitutionStore store, AcademicStore academic, Clock clock) {
    this.store = store;
    this.clock = clock;
    this.checks = new RequesterChecks(store, academic, clock);
  }

  public Updated changeSwap(
      CurrentUser actor, String id, long expectedVersion, String substituteId, SwapInput swap) {
    if (substituteId != null) {
      throw DomainException.invalid(
          "substitute_teacher_id",
          FieldErrorCode.INVALID_VALUE,
          "A CLASS_SWAP sends the swap teacher in its swap side");
    }
    return update(actor, id, expectedVersion, SubstitutionPatch.swap(swap));
  }

  public Updated changeSubstitute(
      CurrentUser actor,
      String id,
      long expectedVersion,
      String substituteId,
      Boolean declaration) {
    if (substituteId == null) {
      throw DomainException.invalid(
          "substitute_teacher_id",
          FieldErrorCode.REQUIRED,
          "Send the substitute; to remove it, use DELETE");
    }
    return update(
        actor, id, expectedVersion, SubstitutionPatch.substitute(substituteId, declaration));
  }

  public Updated removeSubstitute(CurrentUser actor, String id, long expectedVersion) {
    return update(actor, id, expectedVersion, SubstitutionPatch.removeSubstitute());
  }

  public Updated update(
      CurrentUser actor, String id, long expectedVersion, SubstitutionPatch patch) {
    return apply(actor, id, expectedVersion, validated(patch), false);
  }

  public Updated updateJustification(
      CurrentUser actor, String id, long expectedVersion, String text, Boolean declaration) {
    return apply(
        actor,
        id,
        expectedVersion,
        validated(SubstitutionPatch.justification(text, declaration)),
        true);
  }

  private Updated apply(
      CurrentUser actor, String id, long expectedVersion, Draft draft, boolean justificationRoute) {
    SubstitutionId substitutionId = Commands.id(id);
    Substitution read =
        DependencyIndex.live(
            store.find(substitutionId).orElseThrow(Commands::notFound), store::find);
    requireVersion(read, expectedVersion);
    if (justificationRoute) {
      requireJustificationRoute(read, actor);
    }
    Person actorPerson = Commands.person(store, actor);
    Instant now = clock.instant();
    Changes changes = changes(read, draft);
    Edited preview = read.edit(actorPerson, actor.isAdmin(), changes, draft.declared(), now);
    if (!preview.changed()) {
      return new Updated(read, false);
    }
    Substitution next = preview.after();
    boolean checkSubstitute =
        next.substitute() != null && (preview.relevant() || preview.substituteChanged());
    List<TeachingSchedule> substituteLessons =
        checkSubstitute ? checks.lessonsOn(next.substitute().id(), next.date()) : List.of();
    List<TeachingSchedule> swapLessons =
        checkSubstitute && next.classSwap() != null
            ? checks.lessonsOn(next.requester().id(), next.classSwap().date())
            : List.of();
    boolean recheckSubstitute =
        next.substitute() != null
            && (preview.substituteChanged()
                || preview.changedFields().contains("substitution_date"));
    List<TeachingSchedule> eligibilityLessons =
        recheckSubstitute
            ? checks.eligibilityLessons(
                checks.requireEligibleSubstitute(
                    next.substitute().id(),
                    next.date(),
                    next.classSwap() == null
                        ? "substitute_teacher_id"
                        : "class_swap.swap_teacher_id"))
            : List.of();
    Set<TimeSlotId> received = Set.of();
    if (preview.relevant()) {
      Substitution after = preview.after();
      if (preview.changedFields().contains("substitution_date")) {
        checks.requireSchoolDayFromToday(after.date());
      }
      received =
          checks.requireInSchedule(
              after.requester().id(),
              after.date(),
              after.lesson().offeringId(),
              after.timeSlots().stream().map(TimeSlotSnapshot::timeSlotId).toList(),
              after.id());
    }
    Set<TimeSlotId> receivedSlots = received;

    Outcome outcome =
        store.inTransaction(
            tx -> {
              Substitution current =
                  DependencyIndex.live(
                      tx.substitution(substitutionId).orElseThrow(Commands::notFound),
                      tx::substitution);
              requireVersion(current, expectedVersion);
              Edited edited =
                  current.edit(actorPerson, actor.isAdmin(), changes, draft.declared(), now);
              if (!edited.changed()) {
                return new Outcome(edited, List.of());
              }
              Substitution after = edited.after();
              if (recheckSubstitute) {
                if (edited.substituteChanged()) {
                  RequesterChecks.requireRequesterStillEligible(tx.teacher(after.requester().id()));
                }
                RequesterChecks.requireSubstituteStillEligible(
                    tx.teacher(after.substitute().id()), eligibilityLessons, after.date());
              }
              Map<String, ScheduleLock> locks = new LinkedHashMap<>();
              if (edited.relevant() || edited.substituteChanged()) {
                for (ScheduleLock empty : concat(current.emptyLocks(), after.emptyLocks())) {
                  locks.putIfAbsent(empty.id(), tx.scheduleLock(empty));
                }
                List<Conflict> conflicts = new ArrayList<>();
                if (edited.relevant()) {
                  RequesterChecks.requireStillReceived(
                      receivedSlots,
                      after,
                      locks.get(ScheduleLock.teacherLockId(after.requester().id(), after.date())));
                  conflicts.addAll(
                      detector.requesterAndClass(
                          after,
                          locks.get(
                              ScheduleLock.teacherLockId(after.requester().id(), after.date())),
                          locks.get(
                              ScheduleLock.classLockId(after.lesson().classId(), after.date()))));
                }
                if (after.substitute() != null) {
                  conflicts.addAll(
                      detector.substitute(
                          after,
                          after.substitute().id(),
                          locks.get(
                              ScheduleLock.teacherLockId(after.substitute().id(), after.date())),
                          substituteLessons));
                }
                ClassSwap swap = after.classSwap();
                if (swap != null) {
                  conflicts.addAll(
                      detector.swapSide(
                          after,
                          locks.get(
                              ScheduleLock.teacherLockId(after.requester().id(), swap.date())),
                          locks.get(
                              ScheduleLock.classLockId(after.lesson().classId(), swap.date())),
                          swapLessons));
                }
                if (!conflicts.isEmpty()) {
                  return new Outcome(null, conflicts);
                }
              }
              List<ScheduleLock> lockWrites = new ArrayList<>();
              for (ScheduleLock lock : locks.values()) {
                ScheduleLock released = lock.releasing(substitutionId);
                lockWrites.add(
                    after.lockIds().contains(lock.id()) ? released.holding(after) : released);
              }
              DependencyIndex.Writes index =
                  DependencyIndex.of(
                      tx, current, reviewed(tx, current, after, locks, now), lockWrites);
              Substitution written = index.after();
              Edited result =
                  new Edited(
                      edited.before(),
                      written,
                      edited.changedFields(),
                      edited.justificationChanged(),
                      edited.substituteChanged());
              boolean resolved = written.review() == null && current.review() != null;
              boolean flagged = !resolved && written.review() != after.review();
              List<Notice> notices =
                  new ArrayList<>(NotificationPolicy.edited(result, actorPerson));
              if (flagged) {
                notices.addAll(NotificationPolicy.reviewRequired(written));
              }
              List<Notification> notifications = Outbox.of(tx, actor.id(), notices, clock);
              tx.save(written);
              index.swaps().forEach(tx::save);
              SubstitutionEvent.edited(edited).forEach(tx::add);
              if (resolved) {
                tx.add(SubstitutionEvent.reviewResolved(written, actor.id(), now));
              } else if (flagged) {
                tx.add(SubstitutionEvent.reviewRequired(written, actor.id()));
              }
              lockWrites.forEach(tx::save);
              notifications.forEach(tx::add);
              return new Outcome(result, List.of());
            });
    if (!outcome.conflicts().isEmpty()) {
      throw checks.conflictWithNames(outcome.conflicts());
    }
    return new Updated(outcome.edited().after(), outcome.edited().requiresReconfirmation());
  }

  private Substitution reviewed(
      SubstitutionTransaction tx,
      Substitution current,
      Substitution after,
      Map<String, ScheduleLock> locks,
      Instant now) {
    if (current.review() == null
        || !after.isOpen()
        || after.lastDate().isBefore(LocalDate.ofInstant(now, clock.getZone()))) {
      return after;
    }
    if (current.review().reason() == ReviewReasonCode.PARTICIPANT_DEACTIVATED
        && after.participantIds().stream()
            .map(tx::teacher)
            .anyMatch(teacher -> teacher.isEmpty() || !teacher.get().active())) {
      return after;
    }
    Map<String, ScheduleLock> read = new LinkedHashMap<>(locks);
    for (ScheduleLock empty : after.emptyLocks()) {
      read.computeIfAbsent(empty.id(), key -> tx.scheduleLock(empty));
    }
    return checks
        .reviewProblemOf(after, read)
        .map(problem -> after.flagged(problem.reason(), problem.side(), now))
        .orElseGet(after::resolved);
  }

  private Changes changes(Substitution read, Draft draft) {
    SubstitutionType nextType = draft.type() == null ? read.type() : draft.type();
    LessonRef lesson =
        draft.offeringId() == null || draft.offeringId().equals(read.lesson().offeringId())
            ? null
            : checks.activeLesson(draft.offeringId());
    List<TimeSlotSnapshot> slots = null;
    if (draft.timeSlotIds() != null) {
      Map<TimeSlotId, TimeSlotSnapshot> kept = new LinkedHashMap<>();
      read.timeSlots().forEach(slot -> kept.put(slot.timeSlotId(), slot));
      List<TimeSlotId> added =
          draft.timeSlotIds().stream().filter(slotId -> !kept.containsKey(slotId)).toList();
      Map<TimeSlotId, TimeSlotSnapshot> addedSnapshots = new LinkedHashMap<>();
      for (TimeSlot slot : added.isEmpty() ? List.<TimeSlot>of() : checks.activeTimeSlots(added)) {
        addedSnapshots.put(slot.id(), TimeSlotSnapshot.of(slot));
      }
      slots =
          draft.timeSlotIds().stream()
              .map(
                  slotId ->
                      kept.containsKey(slotId) ? kept.get(slotId) : addedSnapshots.get(slotId))
              .toList();
    }
    Patch<Person> substitute = Patch.absent();
    if (draft.substitute().present()) {
      UserId substituteId = draft.substitute().value();
      if (substituteId == null) {
        substitute = Patch.of(null);
      } else if (nextType == SubstitutionType.CLASS_SWAP) {
        throw DomainException.invalid(
            "substitute_teacher_id",
            FieldErrorCode.INVALID_VALUE,
            "A CLASS_SWAP sends the swap teacher in its swap side");
      } else if (read.substitute() != null && read.substitute().id().equals(substituteId)) {
        substitute = Patch.of(read.substitute());
      } else {
        checks.requireNotRequester(read, substituteId);
        Teacher teacher =
            checks.requireEligibleSubstitute(
                substituteId, draft.date() == null ? read.date() : draft.date());
        substitute = Patch.of(new Person(teacher.id(), teacher.name()));
      }
    }
    Patch<ClassSwap> swap = Patch.absent();
    if (draft.swap().present()) {
      SwapDraft sent = draft.swap().value();
      if (sent == null) {
        swap = Patch.of(null);
      } else if (!sameSide(sent, read.classSwap())) {
        checks.requireNotRequester(read, sent.teacherId());
        swap =
            Patch.of(
                checks
                    .requireSwapSide(
                        sent.teacherId(),
                        sent.offeringId(),
                        sent.date(),
                        sent.slotIds(),
                        lesson == null ? read.lesson() : lesson,
                        draft.date() == null ? read.date() : draft.date(),
                        slots == null ? read.timeSlots() : slots)
                    .swap());
      }
    }
    return new Changes(
        lesson, draft.date(), slots, draft.justification(), substitute, draft.type(), swap);
  }

  static boolean sameSide(SwapDraft sent, ClassSwap current) {
    return current != null
        && current.teacher().id().equals(sent.teacherId())
        && current.lesson().offeringId().equals(sent.offeringId())
        && current.date().equals(sent.date())
        && new HashSet<>(current.timeSlots().stream().map(TimeSlotSnapshot::timeSlotId).toList())
            .equals(new HashSet<>(sent.slotIds()));
  }

  private static void requireVersion(Substitution current, long expected) {
    if (current.version() != expected) {
      throw new DomainException(
          ProblemCode.VERSION_MISMATCH, "The substitution changed since it was read");
    }
  }

  private static void requireJustificationRoute(Substitution read, CurrentUser actor) {
    if (!read.requester().id().equals(actor.id())) {
      throw new DomainException(
          ProblemCode.JUSTIFICATION_OWNER_ONLY, "Only the requester changes the justification");
    }
    if (read.status() == SubstitutionStatus.COMPLETED
        || read.status() == SubstitutionStatus.CANCELLED) {
      throw new DomainException(
          ProblemCode.INVALID_STATUS_TRANSITION, "Not allowed in status " + read.status());
    }
  }

  private static List<ScheduleLock> concat(List<ScheduleLock> a, List<ScheduleLock> b) {
    List<ScheduleLock> all = new ArrayList<>(a);
    all.addAll(b);
    return all;
  }

  private static Draft validated(SubstitutionPatch patch) {
    List<FieldViolation> violations = new ArrayList<>();
    SubjectOfferingId offeringId = null;
    if (patch.subjectOfferingId().present()) {
      String value = patch.subjectOfferingId().value();
      if (value == null) {
        violations.add(CreateSubstitution.required("subject_offering_id"));
      } else {
        offeringId = SubjectOfferingId.parse(value).orElse(null);
        if (offeringId == null) {
          violations.add(CreateSubstitution.invalidFormat("subject_offering_id"));
        }
      }
    }
    LocalDate date = null;
    if (patch.substitutionDate().present()) {
      String value = patch.substitutionDate().value();
      if (value == null) {
        violations.add(CreateSubstitution.required("substitution_date"));
      } else {
        try {
          date = LocalDate.parse(value);
        } catch (DateTimeParseException e) {
          violations.add(CreateSubstitution.invalidFormat("substitution_date"));
        }
      }
    }
    List<TimeSlotId> slotIds =
        patch.timeSlotIds().present()
            ? CreateSubstitution.timeSlotIds(patch.timeSlotIds().value(), violations)
            : null;
    Justification justification = null;
    if (patch.justification().present()) {
      try {
        justification = Justification.of(patch.justification().value());
      } catch (DomainException e) {
        violations.addAll(e.violations());
      }
    }
    SubstitutionType type = null;
    if (patch.substitutionType().present()) {
      String value = patch.substitutionType().value();
      for (SubstitutionType candidate : SubstitutionType.values()) {
        if (candidate.name().equals(value)) {
          type = candidate;
        }
      }
      if (type == null) {
        violations.add(
            value == null
                ? CreateSubstitution.required("substitution_type")
                : CreateSubstitution.invalidValue(
                    "substitution_type", "Unknown substitution type"));
      }
    }
    Patch<UserId> substitute = Patch.absent();
    if (patch.substituteTeacherId().present()) {
      String value = patch.substituteTeacherId().value();
      if (value == null) {
        substitute = Patch.of(null);
      } else {
        Optional<UserId> parsed = UserId.parse(value);
        if (parsed.isEmpty()) {
          violations.add(CreateSubstitution.invalidFormat("substitute_teacher_id"));
        } else {
          substitute = Patch.of(parsed.get());
        }
      }
    }
    Patch<SwapDraft> swap = Patch.absent();
    if (patch.classSwap().present()) {
      SwapInput value = patch.classSwap().value();
      swap = Patch.of(value == null ? null : CreateSubstitution.swapDraft(value, violations));
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    return new Draft(
        offeringId,
        date,
        slotIds,
        justification,
        Optional.ofNullable(patch.hasActivityDeclaration().value()).orElse(false),
        substitute,
        type,
        swap);
  }
}
