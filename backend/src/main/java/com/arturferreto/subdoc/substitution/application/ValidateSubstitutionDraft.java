package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapDraft;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapInput;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictDetector;
import com.arturferreto.subdoc.substitution.domain.DependentSubstitutionException;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import com.arturferreto.subdoc.substitution.domain.SwapShapePolicy;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

public class ValidateSubstitutionDraft {

  public record Draft(
      String substitutionId,
      String requesterId,
      String subjectOfferingId,
      String substitutionDate,
      List<String> timeSlotIds,
      String substitutionType,
      Patch<String> substituteTeacherId,
      SwapInput classSwap) {}

  public record Result(
      List<Map<String, Object>> conflicts,
      List<FieldViolation> fieldErrors,
      boolean requiresReconfirmation) {

    public boolean valid() {
      return conflicts.isEmpty() && fieldErrors.isEmpty();
    }
  }

  private static final SubstitutionId DRAFT = new SubstitutionId("draft");

  private final SubstitutionStore store;
  private final AcademicStore academic;
  private final Clock clock;
  private final RequesterChecks checks;
  private final ConflictDetector detector = new ConflictDetector();

  public ValidateSubstitutionDraft(SubstitutionStore store, AcademicStore academic, Clock clock) {
    this.store = store;
    this.academic = academic;
    this.clock = clock;
    this.checks = new RequesterChecks(store, academic, clock);
  }

  public Result validate(CurrentUser actor, Draft draft) {
    List<FieldViolation> violations = new ArrayList<>();
    Optional<SubstitutionId> substitutionId =
        parse(draft.substitutionId(), "substitution_id", SubstitutionId::parse, violations);
    Optional<UserId> requesterId =
        parse(draft.requesterId(), "requester_id", UserId::parse, violations);
    Optional<SubjectOfferingId> offeringId =
        parse(
            draft.subjectOfferingId(), "subject_offering_id", SubjectOfferingId::parse, violations);
    Optional<LocalDate> date = Optional.empty();
    if (draft.substitutionDate() != null) {
      try {
        date = Optional.of(LocalDate.parse(draft.substitutionDate()));
      } catch (DateTimeParseException e) {
        violations.add(CreateSubstitution.invalidFormat("substitution_date"));
      }
    }
    Optional<List<TimeSlotId>> slotIds =
        draft.timeSlotIds() == null || draft.timeSlotIds().isEmpty()
            ? Optional.empty()
            : Optional.of(CreateSubstitution.timeSlotIds(draft.timeSlotIds(), violations));
    Optional<UserId> substituteId = Optional.empty();
    boolean substituteSent =
        draft.substituteTeacherId().present() && draft.substituteTeacherId().value() != null;
    if (substituteSent) {
      substituteId = UserId.parse(draft.substituteTeacherId().value());
      if (substituteId.isEmpty()) {
        violations.add(CreateSubstitution.invalidFormat("substitute_teacher_id"));
      }
    }
    SubstitutionType type = null;
    if (draft.substitutionType() != null) {
      type =
          List.of(SubstitutionType.values()).stream()
              .filter(candidate -> candidate.name().equals(draft.substitutionType()))
              .findFirst()
              .orElse(null);
      if (type == null) {
        violations.add(
            CreateSubstitution.invalidValue("substitution_type", "Unknown substitution type"));
      }
    }
    SwapDraft swap =
        draft.classSwap() == null
            ? null
            : CreateSubstitution.swapDraft(draft.classSwap(), violations);
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }

    Substitution existing =
        substitutionId.map(id -> store.find(id).orElseThrow(Commands::notFound)).orElse(null);
    SubstitutionType typeAfter =
        type != null
            ? type
            : existing != null
                ? existing.type()
                : swap != null
                    ? SubstitutionType.CLASS_SWAP
                    : SubstitutionType.ACTIVITY_APPLICATION;
    boolean swapAfter = typeAfter == SubstitutionType.CLASS_SWAP;
    if (swapAfter && substituteSent) {
      throw DomainException.invalid(
          List.of(
              CreateSubstitution.invalidValue(
                  "substitute_teacher_id", "A CLASS_SWAP sends the swap teacher instead")));
    }
    ClassSwap keptSide =
        swap == null && swapAfter && existing != null ? existing.classSwap() : null;
    UserId requester;
    if (existing != null) {
      requester = existing.requester().id();
      if (!actor.isAdmin() && !requester.equals(actor.id())) {
        throw new DomainException(ProblemCode.FORBIDDEN, "Only the requester or an ADMIN edits");
      }
    } else {
      requester = requesterId.orElse(actor.id());
      if (!actor.isAdmin() && !requester.equals(actor.id())) {
        throw new DomainException(
            ProblemCode.FORBIDDEN_REQUESTER, "A TEACHER only records their own lessons (§19)");
      }
    }
    SubjectOfferingId offering =
        offeringId.orElse(existing == null ? null : existing.lesson().offeringId());
    LocalDate onDate = date.orElse(existing == null ? null : existing.date());
    List<TimeSlotId> slots =
        slotIds.orElse(
            existing == null
                ? null
                : existing.timeSlots().stream().map(TimeSlotSnapshot::timeSlotId).toList());
    UserId substitute;
    if (swapAfter) {
      substitute =
          swap != null ? swap.teacherId() : keptSide == null ? null : keptSide.teacher().id();
    } else {
      substitute =
          draft.substituteTeacherId().present()
              ? substituteId.orElse(null)
              : existing == null || existing.substitute() == null
                  ? null
                  : existing.substitute().id();
    }
    boolean swapChanged =
        swap != null
            && (existing == null || !UpdateSubstitution.sameSide(swap, existing.classSwap()));
    boolean typeChanged = existing != null && typeAfter != existing.type();

    boolean dateChanged = onDate != null && (existing == null || !onDate.equals(existing.date()));
    boolean lessonChanged =
        existing == null
            || !existing.lesson().offeringId().equals(offering)
            || dateChanged
            || !new HashSet<>(slots)
                .equals(
                    new HashSet<>(
                        existing.timeSlots().stream().map(TimeSlotSnapshot::timeSlotId).toList()));
    boolean substituteChanged =
        existing == null
            || !Objects.equals(
                substitute, existing.substitute() == null ? null : existing.substitute().id());

    List<FieldViolation> fieldErrors = new ArrayList<>();
    if (typeChanged && swapAfter && swap == null) {
      fieldErrors.add(
          new FieldViolation(
              "class_swap", FieldErrorCode.REQUIRED, "A CLASS_SWAP comes with its swap side"));
    }
    if (dateChanged) {
      collect(fieldErrors, () -> checks.requireSchoolDayFromToday(onDate));
    }
    if (existing == null) {
      collect(fieldErrors, () -> checks.requireEligible(requester));
    }
    boolean complete = offering != null && onDate != null && slots != null;
    if (complete && lessonChanged) {
      collect(
          fieldErrors,
          () ->
              checks.requireInSchedule(
                  requester, onDate, offering, slots, existing == null ? null : existing.id()));
    }
    List<Conflict> conflicts = new ArrayList<>();
    boolean selfDesignated = requester.equals(substitute);
    Person substitutePerson = null;
    if (substitute != null
        && !selfDesignated
        && onDate != null
        && (substituteChanged || dateChanged)) {
      try {
        Teacher teacher =
            checks.requireEligibleSubstitute(
                substitute,
                onDate,
                swapAfter ? "class_swap.swap_teacher_id" : "substitute_teacher_id");
        substitutePerson = new Person(teacher.id(), teacher.name());
      } catch (DomainException e) {
        fieldErrors.addAll(e.violations());
      }
    } else if (substitute != null && !selfDesignated && existing != null) {
      substitutePerson = existing.substitute();
    }

    if (complete) {
      Substitution main = proposed(existing, requester, offering, onDate, slots);
      ClassSwap side = null;
      if (swapChanged) {
        LocalDate swapDate = swap.date();
        collect(fieldErrors, () -> checks.requireSwapDate(swapDate));
        if (substitutePerson != null) {
          side = swapSide(swap, substitutePerson);
          fieldErrors.addAll(
              checks.swapRuleViolations(side, main.lesson(), onDate, main.timeSlots()));
        }
      } else if (swapAfter && existing != null && existing.classSwap() != null) {
        side = existing.classSwap();
        fieldErrors.addAll(
            SwapShapePolicy.violations(main.lesson(), onDate, main.timeSlots(), side));
      }
      Substitution proposed =
          side != null
              ? Substitution.draftSwap(
                  main.id(),
                  main.requester(),
                  main.lesson(),
                  onDate,
                  main.timeSlots(),
                  side,
                  clock.instant())
              : substitutePerson == null || swapAfter
                  ? main
                  : Substitution.draft(
                      main.id(),
                      main.requester(),
                      substitutePerson,
                      main.lesson(),
                      onDate,
                      main.timeSlots(),
                      clock.instant());
      Map<String, ScheduleLock> locks = new LinkedHashMap<>();
      store.findLocks(proposed.emptyLocks()).forEach(lock -> locks.put(lock.id(), lock));
      conflicts.addAll(
          detector.requesterAndClass(
              proposed,
              locks.get(ScheduleLock.teacherLockId(requester, onDate)),
              locks.get(ScheduleLock.classLockId(proposed.lesson().classId(), onDate))));
      if (selfDesignated) {
        conflicts.addAll(
            detector.substitute(
                main, requester, ScheduleLock.forTeacher(requester, onDate), List.of()));
      } else if (substitutePerson != null) {
        conflicts.addAll(
            detector.substitute(
                proposed,
                substitutePerson.id(),
                locks.get(ScheduleLock.teacherLockId(substitutePerson.id(), onDate)),
                checks.lessonsOn(substitutePerson.id(), onDate)));
      }
      if (side != null) {
        conflicts.addAll(
            detector.swapSide(
                proposed,
                locks.get(ScheduleLock.teacherLockId(requester, side.date())),
                locks.get(ScheduleLock.classLockId(proposed.lesson().classId(), side.date())),
                checks.lessonsOn(requester, side.date())));
      }
    }
    boolean requiresReconfirmation =
        existing != null
            && (lessonChanged || substituteChanged || swapChanged || typeChanged)
            && substitute != null
            && (existing.status() == SubstitutionStatus.CONFIRMED
                || (existing.status() == SubstitutionStatus.COMPLETED && actor.isAdmin()));
    List<Map<String, Object>> items =
        new ArrayList<>(ConflictNames.of(conflicts, store, academic).items(conflicts));
    if (existing != null && (lessonChanged || substituteChanged || swapChanged || typeChanged)) {
      DependencyIndex.live(existing, store::find).dependents().stream()
          .map(DependentSubstitutionException::item)
          .forEach(items::add);
    }
    return new Result(items, fieldErrors, requiresReconfirmation);
  }

  private ClassSwap swapSide(SwapDraft swap, Person teacher) {
    LessonRef lesson =
        checks
            .lessonOf(swap.offeringId())
            .orElseThrow(
                () ->
                    DomainException.invalid(
                        List.of(
                            CreateSubstitution.invalidValue(
                                "class_swap.swap_subject_offering_id", "No such offering"))));
    List<TimeSlotSnapshot> slots =
        checks
            .timeSlotsOf(swap.slotIds())
            .orElseThrow(
                () ->
                    DomainException.invalid(
                        List.of(
                            CreateSubstitution.invalidValue(
                                "class_swap.swap_time_slot_ids", "No such time slot"))))
            .stream()
            .map(TimeSlotSnapshot::of)
            .toList();
    return new ClassSwap(teacher, lesson, swap.date(), slots);
  }

  private Substitution proposed(
      Substitution existing,
      UserId requesterId,
      SubjectOfferingId offeringId,
      LocalDate date,
      List<TimeSlotId> slotIds) {
    LessonRef lesson =
        existing != null && existing.lesson().offeringId().equals(offeringId)
            ? existing.lesson()
            : checks
                .lessonOf(offeringId)
                .orElseThrow(
                    () ->
                        DomainException.invalid(
                            List.of(
                                CreateSubstitution.invalidValue(
                                    "subject_offering_id", "No such offering"))));
    List<TimeSlotSnapshot> slots =
        checks
            .timeSlotsOf(slotIds)
            .orElseThrow(
                () ->
                    DomainException.invalid(
                        List.of(
                            CreateSubstitution.invalidValue("time_slot_ids", "No such time slot"))))
            .stream()
            .map(TimeSlotSnapshot::of)
            .toList();
    Person requester =
        existing != null
            ? existing.requester()
            : academic
                .findTeacher(requesterId)
                .map(t -> new Person(t.id(), t.name()))
                .orElse(new Person(requesterId, requesterId.value()));
    return Substitution.draft(
        existing == null ? DRAFT : existing.id(),
        requester,
        null,
        lesson,
        date,
        slots,
        clock.instant());
  }

  private static void collect(List<FieldViolation> into, Runnable check) {
    try {
      check.run();
    } catch (DomainException e) {
      into.addAll(e.violations());
    }
  }

  private static <T> Optional<T> parse(
      String value,
      String field,
      Function<String, Optional<T>> parser,
      List<FieldViolation> violations) {
    if (value == null) {
      return Optional.empty();
    }
    Optional<T> parsed = parser.apply(value);
    if (parsed.isEmpty()) {
      violations.add(CreateSubstitution.invalidFormat(field));
    }
    return parsed;
  }
}
