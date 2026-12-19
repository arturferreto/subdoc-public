package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.shared.domain.Texts;
import com.arturferreto.subdoc.substitution.application.RequesterChecks.SwapSide;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction.IdempotencyKey;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictDetector;
import com.arturferreto.subdoc.substitution.domain.Justification;
import com.arturferreto.subdoc.substitution.domain.LeaveLessonDrop;
import com.arturferreto.subdoc.substitution.domain.LeaveRef;
import com.arturferreto.subdoc.substitution.domain.LessonDrop;
import com.arturferreto.subdoc.substitution.domain.LessonProblem;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class CreateSubstitution {

  static final Duration IDEMPOTENCY_TTL = Duration.ofHours(24);

  public record SwapInput(
      String swapTeacherId,
      String swapSubjectOfferingId,
      String swapDate,
      List<String> swapTimeSlotIds) {}

  public record NewSubstitution(
      String requesterId,
      String subjectOfferingId,
      String substitutionDate,
      List<String> timeSlotIds,
      String justification,
      String substitutionType,
      Boolean hasActivityDeclaration,
      String substituteTeacherId,
      SwapInput classSwap) {}

  record SwapDraft(
      UserId teacherId, SubjectOfferingId offeringId, LocalDate date, List<TimeSlotId> slotIds) {}

  private record Draft(
      Optional<UserId> requesterId,
      SubjectOfferingId offeringId,
      LocalDate date,
      List<TimeSlotId> timeSlotIds,
      Justification justification,
      Optional<UserId> substituteId,
      SwapDraft swap) {}

  private record Outcome(Substitution substitution, List<Conflict> conflicts) {}

  private final SubstitutionStore store;
  private final AcademicStore academic;
  private final Clock clock;
  private final RequesterChecks checks;
  private final ConflictDetector detector = new ConflictDetector();

  public CreateSubstitution(SubstitutionStore store, AcademicStore academic, Clock clock) {
    this.store = store;
    this.academic = academic;
    this.clock = clock;
    this.checks = new RequesterChecks(store, academic, clock);
  }

  public Substitution create(CurrentUser actor, String idempotencyKey, NewSubstitution input) {
    Draft draft = validated(input, idempotencyKey);
    UserId requesterId = draft.requesterId().orElse(actor.id());
    if (!actor.isAdmin() && !requesterId.equals(actor.id())) {
      throw new DomainException(
          ProblemCode.FORBIDDEN_REQUESTER, "A TEACHER only records their own lessons (§19)");
    }
    String keyId = idempotencyKey == null ? null : actor.id().value() + "_" + idempotencyKey;
    String hash = hash(actor, requesterId, input);
    if (keyId != null) {
      Optional<Substitution> previous =
          replayed(store.findIdempotencyKey(keyId), hash, clock.instant());
      if (previous.isPresent()) {
        return previous.get();
      }
    }
    RequesterChecks.Requester checked =
        checks.require(requesterId, draft.date(), draft.offeringId(), draft.timeSlotIds(), null);
    Teacher requester = checked.teacher();
    LessonRef lesson = checks.activeLesson(draft.offeringId());
    List<TimeSlotSnapshot> slots =
        checks.activeTimeSlots(draft.timeSlotIds()).stream().map(TimeSlotSnapshot::of).toList();
    Person requesterPerson = new Person(requester.id(), requester.name());
    Person actorPerson =
        actor.id().equals(requesterId)
            ? requesterPerson
            : academic
                .findTeacher(actor.id())
                .map(admin -> new Person(admin.id(), admin.name()))
                .orElseThrow(() -> new IllegalStateException("The current user has no document"));
    UserId designated =
        draft.swap() != null ? draft.swap().teacherId() : draft.substituteId().orElse(null);
    if (requesterId.equals(designated)) {
      checks.requireNotRequester(
          Substitution.draft(
              new SubstitutionId("draft"),
              requesterPerson,
              null,
              lesson,
              draft.date(),
              slots,
              clock.instant()),
          requesterId);
    }
    Instant now = clock.instant();
    Teacher substitute;
    Substitution proposed;
    List<TeachingSchedule> requesterSwapLessons = List.of();
    if (draft.swap() == null) {
      substitute =
          draft
              .substituteId()
              .map(id -> checks.requireEligibleSubstitute(id, draft.date()))
              .orElse(null);
      proposed =
          Substitution.create(
              store.newSubstitutionId(),
              requesterPerson,
              actorPerson,
              substitute == null ? null : new Person(substitute.id(), substitute.name()),
              lesson,
              draft.date(),
              slots,
              draft.justification(),
              SubstitutionType.ACTIVITY_APPLICATION,
              true,
              now);
    } else {
      SwapDraft swap = draft.swap();
      SwapSide side =
          checks.requireSwapSide(
              swap.teacherId(),
              swap.offeringId(),
              swap.date(),
              swap.slotIds(),
              lesson,
              draft.date(),
              slots);
      substitute = side.teacher();
      requesterSwapLessons = checks.lessonsOn(requesterId, swap.date());
      proposed =
          Substitution.createSwap(
              store.newSubstitutionId(),
              requesterPerson,
              actorPerson,
              lesson,
              draft.date(),
              slots,
              draft.justification(),
              side.swap(),
              now);
    }
    List<TeachingSchedule> substituteLessons =
        substitute == null ? List.of() : checks.lessonsOn(substitute.id(), draft.date());
    List<TeachingSchedule> substituteEligibility =
        substitute == null ? List.of() : checks.eligibilityLessons(substitute);
    List<TeachingSchedule> swapLessons = requesterSwapLessons;
    Outcome outcome =
        store.inTransaction(
            tx -> {
              if (keyId != null) {
                Optional<IdempotencyKey> previous = live(tx.idempotencyKey(keyId), hash, now);
                if (previous.isPresent()) {
                  return new Outcome(
                      tx.substitution(previous.get().substitutionId()).orElseThrow(), List.of());
                }
              }
              RequesterChecks.requireRequesterStillEligible(tx.teacher(requesterId));
              if (substitute != null) {
                RequesterChecks.requireSubstituteStillEligible(
                    tx.teacher(substitute.id()), substituteEligibility, draft.date());
              }
              Map<String, ScheduleLock> locks = new LinkedHashMap<>();
              proposed.emptyLocks().forEach(empty -> locks.put(empty.id(), tx.scheduleLock(empty)));
              RequesterChecks.requireStillReceived(
                  checked.received(),
                  proposed,
                  locks.get(ScheduleLock.teacherLockId(requesterId, draft.date())));
              List<Conflict> conflicts =
                  new ArrayList<>(
                      detector.requesterAndClass(
                          proposed,
                          locks.get(ScheduleLock.teacherLockId(requesterId, draft.date())),
                          locks.get(ScheduleLock.classLockId(lesson.classId(), draft.date()))));
              if (substitute != null) {
                conflicts.addAll(
                    detector.substitute(
                        proposed,
                        substitute.id(),
                        locks.get(ScheduleLock.teacherLockId(substitute.id(), draft.date())),
                        substituteLessons));
              }
              ClassSwap swap = proposed.classSwap();
              if (swap != null) {
                conflicts.addAll(
                    detector.swapSide(
                        proposed,
                        locks.get(ScheduleLock.teacherLockId(requesterId, swap.date())),
                        locks.get(ScheduleLock.classLockId(lesson.classId(), swap.date())),
                        swapLessons));
              }
              if (!conflicts.isEmpty()) {
                return new Outcome(null, conflicts);
              }
              List<ScheduleLock> written =
                  locks.values().stream().map(lock -> lock.holding(proposed)).toList();
              DependencyIndex.Writes index = DependencyIndex.of(tx, null, proposed, written);
              List<Notification> notifications =
                  Outbox.of(tx, actor.id(), NotificationPolicy.created(index.after()), clock);
              tx.save(index.after());
              index.swaps().forEach(tx::save);
              tx.add(SubstitutionEvent.created(index.after()));
              written.forEach(tx::save);
              notifications.forEach(tx::add);
              if (keyId != null) {
                tx.save(
                    new IdempotencyKey(
                        keyId, hash, proposed.id(), now, now.plus(IDEMPOTENCY_TTL), null));
              }
              return new Outcome(index.after(), List.of());
            });
    if (!outcome.conflicts().isEmpty()) {
      throw checks.conflictWithNames(outcome.conflicts());
    }
    return outcome.substitution();
  }

  public record LeaveLesson(Substitution substitution, LessonDrop drop, LessonProblem problem) {

    public LeaveLessonOutcome outcome() {
      return substitution == null ? LeaveLessonOutcome.FAILED : LeaveLessonOutcome.DONE;
    }

    static LeaveLesson failed(DomainException e) {
      return new LeaveLesson(null, null, LessonProblem.of(e));
    }
  }

  private record LessonOutcome(
      Substitution substitution,
      LessonDrop drop,
      List<Conflict> conflicts,
      DomainException failure) {}

  LeaveLesson createInLeave(
      CurrentUser actor, LeaveRef leave, String lessonKey, NewSubstitution input) {
    Instant now = clock.instant();
    String keyId = actor.id().value() + "_" + lessonKey;
    Draft draft;
    UserId requesterId;
    String hash;
    RequesterChecks.Requester checked;
    LessonRef lesson;
    List<TimeSlotSnapshot> slots;
    try {
      draft = validated(input, lessonKey);
      requesterId = draft.requesterId().orElse(actor.id());
      hash = hash(actor, requesterId, input);
      Optional<IdempotencyKey> previous = live(store.findIdempotencyKey(keyId), hash, now);
      if (previous.isPresent()) {
        return new LeaveLesson(
            store.find(previous.get().substitutionId()).orElseThrow(), previous.get().drop(), null);
      }
      checked =
          checks.require(requesterId, draft.date(), draft.offeringId(), draft.timeSlotIds(), null);
      lesson = checks.activeLesson(draft.offeringId());
      slots =
          checks.activeTimeSlots(draft.timeSlotIds()).stream().map(TimeSlotSnapshot::of).toList();
    } catch (DomainException e) {
      return LeaveLesson.failed(e);
    }
    Person requesterPerson = new Person(requesterId, checked.teacher().name());
    Person actorPerson =
        actor.id().equals(requesterId)
            ? requesterPerson
            : academic
                .findTeacher(actor.id())
                .map(admin -> new Person(admin.id(), admin.name()))
                .orElseThrow(() -> new IllegalStateException("The current user has no document"));
    SubstitutionId id = store.newSubstitutionId();
    Substitution plain =
        Substitution.create(
                id,
                requesterPerson,
                actorPerson,
                null,
                lesson,
                draft.date(),
                slots,
                draft.justification(),
                SubstitutionType.ACTIVITY_APPLICATION,
                true,
                now)
            .inLeave(leave);
    LeaveLessonDrop kind = draft.swap() == null ? LeaveLessonDrop.SUBSTITUTE : LeaveLessonDrop.SWAP;
    UserId designated =
        draft.swap() == null ? draft.substituteId().orElse(null) : draft.swap().teacherId();
    Substitution proposed = plain;
    Teacher substitute = null;
    LessonDrop drop = null;
    List<TeachingSchedule> swapLessons = List.of();
    if (designated != null) {
      try {
        if (requesterId.equals(designated)) {
          checks.requireNotRequester(plain, designated);
        }
        if (draft.swap() == null) {
          substitute = checks.requireEligibleSubstitute(designated, draft.date());
          proposed =
              Substitution.create(
                      id,
                      requesterPerson,
                      actorPerson,
                      new Person(substitute.id(), substitute.name()),
                      lesson,
                      draft.date(),
                      slots,
                      draft.justification(),
                      SubstitutionType.ACTIVITY_APPLICATION,
                      true,
                      now)
                  .inLeave(leave);
        } else {
          SwapDraft swap = draft.swap();
          SwapSide side =
              checks.requireSwapSide(
                  swap.teacherId(),
                  swap.offeringId(),
                  swap.date(),
                  swap.slotIds(),
                  lesson,
                  draft.date(),
                  slots);
          substitute = side.teacher();
          swapLessons = checks.lessonsOn(requesterId, swap.date());
          proposed =
              Substitution.createSwap(
                      id,
                      requesterPerson,
                      actorPerson,
                      lesson,
                      draft.date(),
                      slots,
                      draft.justification(),
                      side.swap(),
                      now)
                  .inLeave(leave);
        }
      } catch (DomainException e) {
        drop = drop(kind, designated, LessonProblem.of(e));
        substitute = null;
        proposed = plain;
      }
    }
    Teacher kept = substitute;
    List<TeachingSchedule> substituteLessons =
        kept == null ? List.of() : checks.lessonsOn(kept.id(), draft.date());
    List<TeachingSchedule> substituteEligibility =
        kept == null ? List.of() : checks.eligibilityLessons(kept);
    Substitution chosen = proposed;
    LessonDrop chosenDrop = drop;
    UserId requester = requesterId;
    String key = hash;
    List<TeachingSchedule> keptSwapLessons = swapLessons;
    LessonOutcome outcome =
        store.inTransaction(
            tx -> {
              Optional<IdempotencyKey> previous = live(tx.idempotencyKey(keyId), key, now);
              if (previous.isPresent()) {
                return new LessonOutcome(
                    tx.substitution(previous.get().substitutionId()).orElseThrow(),
                    previous.get().drop(),
                    List.of(),
                    null);
              }
              Map<String, ScheduleLock> locks = new LinkedHashMap<>();
              chosen.emptyLocks().forEach(empty -> locks.put(empty.id(), tx.scheduleLock(empty)));
              ScheduleLock requesterLock =
                  locks.get(ScheduleLock.teacherLockId(requester, chosen.date()));
              try {
                RequesterChecks.requireRequesterStillEligible(tx.teacher(requester));
                RequesterChecks.requireStillReceived(checked.received(), chosen, requesterLock);
              } catch (DomainException e) {
                return new LessonOutcome(null, null, List.of(), e);
              }
              List<Conflict> conflicts =
                  detector.requesterAndClass(
                      chosen,
                      requesterLock,
                      locks.get(
                          ScheduleLock.classLockId(chosen.lesson().classId(), chosen.date())));
              if (!conflicts.isEmpty()) {
                return new LessonOutcome(null, null, conflicts, null);
              }
              Substitution created = chosen;
              LessonDrop createdDrop = chosenDrop;
              if (kept != null) {
                List<Conflict> lost = new ArrayList<>();
                try {
                  RequesterChecks.requireSubstituteStillEligible(
                      tx.teacher(kept.id()), substituteEligibility, chosen.date());
                  lost.addAll(
                      detector.substitute(
                          chosen,
                          kept.id(),
                          locks.get(ScheduleLock.teacherLockId(kept.id(), chosen.date())),
                          substituteLessons));
                  ClassSwap swap = chosen.classSwap();
                  if (swap != null) {
                    lost.addAll(
                        detector.swapSide(
                            chosen,
                            locks.get(ScheduleLock.teacherLockId(requester, swap.date())),
                            locks.get(
                                ScheduleLock.classLockId(chosen.lesson().classId(), swap.date())),
                            keptSwapLessons));
                  }
                  if (!lost.isEmpty()) {
                    throw checks.conflictWithNames(lost);
                  }
                } catch (DomainException e) {
                  created = plain;
                  createdDrop = new LessonDrop(kind, kept.id(), kept.name(), LessonProblem.of(e));
                }
              }
              Substitution lessonCreated = created;
              List<ScheduleLock> written =
                  created.emptyLocks().stream()
                      .map(empty -> locks.get(empty.id()).holding(lessonCreated))
                      .toList();
              DependencyIndex.Writes index = DependencyIndex.of(tx, null, created, written);
              tx.save(index.after());
              index.swaps().forEach(tx::save);
              tx.add(SubstitutionEvent.created(index.after()));
              written.forEach(tx::save);
              tx.save(
                  new IdempotencyKey(
                      keyId, key, created.id(), now, now.plus(IDEMPOTENCY_TTL), createdDrop));
              return new LessonOutcome(index.after(), createdDrop, List.of(), null);
            });
    if (outcome.failure() != null) {
      return LeaveLesson.failed(outcome.failure());
    }
    if (!outcome.conflicts().isEmpty()) {
      return LeaveLesson.failed(checks.conflictWithNames(outcome.conflicts()));
    }
    return new LeaveLesson(outcome.substitution(), outcome.drop(), null);
  }

  private LessonDrop drop(LeaveLessonDrop kind, UserId teacherId, LessonProblem problem) {
    return new LessonDrop(
        kind, teacherId, academic.findTeacher(teacherId).map(Teacher::name).orElse(null), problem);
  }

  static List<FieldViolation> violationsOf(NewSubstitution input) {
    try {
      validated(input, null);
      return List.of();
    } catch (DomainException e) {
      return e.violations();
    }
  }

  private Optional<Substitution> replayed(Optional<IdempotencyKey> key, String hash, Instant now) {
    return live(key, hash, now).flatMap(found -> store.find(found.substitutionId()));
  }

  private static Optional<IdempotencyKey> live(
      Optional<IdempotencyKey> key, String hash, Instant now) {
    Optional<IdempotencyKey> found = key.filter(k -> k.expiresAt().isAfter(now));
    if (found.isPresent() && !found.get().requestHash().equals(hash)) {
      throw new DomainException(
          ProblemCode.IDEMPOTENCY_KEY_REUSED, "The Idempotency-Key was used with another body");
    }
    return found;
  }

  private static Draft validated(NewSubstitution input, String idempotencyKey) {
    List<FieldViolation> violations = new ArrayList<>();
    if (idempotencyKey != null && !isUuid(idempotencyKey)) {
      violations.add(
          new FieldViolation(
              "Idempotency-Key", FieldErrorCode.INVALID_FORMAT, "The key must be a UUID"));
    }
    Optional<UserId> requesterId = Optional.empty();
    if (input.requesterId() != null) {
      requesterId = UserId.parse(input.requesterId());
      if (requesterId.isEmpty()) {
        violations.add(invalidFormat("requester_id"));
      }
    }
    SubjectOfferingId offeringId = null;
    if (input.subjectOfferingId() == null) {
      violations.add(required("subject_offering_id"));
    } else {
      offeringId = SubjectOfferingId.parse(input.subjectOfferingId()).orElse(null);
      if (offeringId == null) {
        violations.add(invalidFormat("subject_offering_id"));
      }
    }
    LocalDate date = date("substitution_date", input.substitutionDate(), violations);
    List<TimeSlotId> slotIds = timeSlotIds(input.timeSlotIds(), violations);
    Justification justification = null;
    try {
      justification = Justification.of(input.justification());
    } catch (DomainException e) {
      violations.addAll(e.violations());
    }
    SubstitutionType type = null;
    if (input.substitutionType() == null) {
      violations.add(required("substitution_type"));
    } else {
      for (SubstitutionType candidate : SubstitutionType.values()) {
        if (candidate.name().equals(input.substitutionType())) {
          type = candidate;
        }
      }
      if (type == null) {
        violations.add(invalidValue("substitution_type", "Unknown substitution type"));
      }
    }
    if (type == SubstitutionType.ACTIVITY_APPLICATION
        && !Boolean.TRUE.equals(input.hasActivityDeclaration())) {
      violations.add(
          new FieldViolation(
              "has_activity_declaration",
              FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED,
              "ACTIVITY_APPLICATION requires the activity declaration (§27)"));
    }
    Optional<UserId> substituteId = Optional.empty();
    if (input.substituteTeacherId() != null) {
      substituteId = UserId.parse(input.substituteTeacherId());
      if (substituteId.isEmpty()) {
        violations.add(invalidFormat("substitute_teacher_id"));
      }
    }
    SwapDraft swap = null;
    if (type == SubstitutionType.CLASS_SWAP) {
      if (input.substituteTeacherId() != null) {
        violations.add(
            invalidValue("substitute_teacher_id", "A CLASS_SWAP sends the swap teacher instead"));
      }
      if (input.classSwap() == null) {
        violations.add(required("class_swap"));
      } else {
        swap = swapDraft(input.classSwap(), violations);
      }
    } else if (input.classSwap() != null) {
      violations.add(invalidValue("class_swap", "Only a CLASS_SWAP has a swap side (§27)"));
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    return new Draft(requesterId, offeringId, date, slotIds, justification, substituteId, swap);
  }

  static SwapDraft swapDraft(SwapInput input, List<FieldViolation> violations) {
    UserId teacherId = null;
    if (input.swapTeacherId() == null) {
      violations.add(required("class_swap.swap_teacher_id"));
    } else {
      teacherId = UserId.parse(input.swapTeacherId()).orElse(null);
      if (teacherId == null) {
        violations.add(invalidFormat("class_swap.swap_teacher_id"));
      }
    }
    SubjectOfferingId offeringId = null;
    if (input.swapSubjectOfferingId() == null) {
      violations.add(required("class_swap.swap_subject_offering_id"));
    } else {
      offeringId = SubjectOfferingId.parse(input.swapSubjectOfferingId()).orElse(null);
      if (offeringId == null) {
        violations.add(invalidFormat("class_swap.swap_subject_offering_id"));
      }
    }
    LocalDate date = date("class_swap.swap_date", input.swapDate(), violations);
    List<TimeSlotId> slotIds =
        timeSlotIds("class_swap.swap_time_slot_ids", input.swapTimeSlotIds(), violations);
    return new SwapDraft(teacherId, offeringId, date, slotIds);
  }

  private static LocalDate date(String field, String value, List<FieldViolation> violations) {
    if (value == null) {
      violations.add(required(field));
      return null;
    }
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException e) {
      violations.add(invalidFormat(field));
      return null;
    }
  }

  static List<TimeSlotId> timeSlotIds(List<String> values, List<FieldViolation> violations) {
    return timeSlotIds("time_slot_ids", values, violations);
  }

  private static List<TimeSlotId> timeSlotIds(
      String field, List<String> values, List<FieldViolation> violations) {
    if (values == null || values.isEmpty()) {
      violations.add(required(field));
      return List.of();
    }
    if (values.size() > Substitution.MAX_TIME_SLOTS) {
      violations.add(invalidValue(field, "At most 12 time slots"));
      return List.of();
    }
    List<TimeSlotId> ids = new ArrayList<>();
    for (int i = 0; i < values.size(); i++) {
      String item = field + "[" + i + "]";
      Optional<TimeSlotId> id = TimeSlotId.parse(values.get(i));
      if (id.isEmpty()) {
        violations.add(invalidFormat(item));
      } else if (ids.contains(id.get())) {
        violations.add(
            new FieldViolation(item, FieldErrorCode.DUPLICATE_TIME_SLOT, "Repeated time slot"));
      } else {
        ids.add(id.get());
      }
    }
    return ids;
  }

  private static String hash(CurrentUser actor, UserId requesterId, NewSubstitution input) {
    SwapInput swap = input.classSwap();
    String canonical =
        String.join(
            "\n",
            actor.id().value(),
            requesterId.value(),
            input.subjectOfferingId(),
            input.substitutionDate(),
            String.join(",", input.timeSlotIds()),
            Texts.strip(input.justification()),
            input.substitutionType(),
            String.valueOf(input.hasActivityDeclaration()),
            String.valueOf(input.substituteTeacherId()),
            swap == null
                ? "null"
                : String.join(
                    ",",
                    swap.swapTeacherId(),
                    swap.swapSubjectOfferingId(),
                    swap.swapDate(),
                    String.join(",", swap.swapTimeSlotIds())));
    return sha256(canonical);
  }

  static String sha256(String canonical) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256")
                  .digest(canonical.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static boolean isUuid(String value) {
    try {
      return UUID.fromString(value).toString().equalsIgnoreCase(value);
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  static FieldViolation required(String field) {
    return new FieldViolation(field, FieldErrorCode.REQUIRED, field + " is required");
  }

  static FieldViolation invalidFormat(String field) {
    return new FieldViolation(field, FieldErrorCode.INVALID_FORMAT, field + " is malformed");
  }

  static FieldViolation invalidValue(String field, String message) {
    return new FieldViolation(field, FieldErrorCode.INVALID_VALUE, message);
  }
}
