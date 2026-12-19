package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.shared.domain.Texts;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.LeaveLesson;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapInput;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction.LeaveKey;
import com.arturferreto.subdoc.substitution.domain.DatePolicy;
import com.arturferreto.subdoc.substitution.domain.Justification;
import com.arturferreto.subdoc.substitution.domain.LeaveNotices;
import com.arturferreto.subdoc.substitution.domain.LeaveRef;
import com.arturferreto.subdoc.substitution.domain.LessonProblem;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CreateLeave {

  static final int MAX_DAYS = 29;

  static final int MAX_LESSONS = 200;

  private static final Logger log = LoggerFactory.getLogger(CreateLeave.class);

  public record NewLeave(
      String requesterId,
      String startDate,
      String endDate,
      String justification,
      Boolean hasActivityDeclaration,
      List<NewLesson> lessons) {}

  public record NewLesson(
      String subjectOfferingId,
      String substitutionDate,
      List<String> timeSlotIds,
      String substitutionType,
      String substituteTeacherId,
      SwapInput classSwap) {}

  public record Created(LeaveRef leave, List<LeaveLesson> results) {}

  private record Period(LocalDate startDate, LocalDate endDate) {}

  private final SubstitutionStore store;
  private final Clock clock;
  private final CreateSubstitution lessons;
  private final RequesterChecks checks;
  private final DatePolicy datePolicy;
  private final Supplier<ExecutorService> executors;

  public CreateLeave(
      SubstitutionStore store, AcademicStore academic, Clock clock, CreateSubstitution lessons) {
    this(store, academic, clock, lessons, Executors::newVirtualThreadPerTaskExecutor);
  }

  CreateLeave(
      SubstitutionStore store,
      AcademicStore academic,
      Clock clock,
      CreateSubstitution lessons,
      Supplier<ExecutorService> executors) {
    this.store = store;
    this.clock = clock;
    this.lessons = lessons;
    this.checks = new RequesterChecks(store, academic, clock);
    this.datePolicy = new DatePolicy(clock);
    this.executors = executors;
  }

  public Created create(CurrentUser actor, String idempotencyKey, NewLeave input) {
    Period period = validated(input, idempotencyKey);
    UserId requesterId =
        input.requesterId() == null ? actor.id() : UserId.parse(input.requesterId()).orElseThrow();
    if (!actor.isAdmin() && !requesterId.equals(actor.id())) {
      throw new DomainException(
          ProblemCode.FORBIDDEN_REQUESTER, "A TEACHER only records their own lessons (§19)");
    }
    String keyId = actor.id().value() + "_leave_" + idempotencyKey;
    String hash = hash(actor, requesterId, input);
    Instant now = clock.instant();
    if (live(store.inTransaction(tx -> tx.leaveKey(keyId)), hash, now).isEmpty()) {
      datePolicy.requireNotPast("start_date", period.startDate());
      checks.requireEligible(requesterId);
    }
    store.inTransaction(
        tx -> {
          if (live(tx.leaveKey(keyId), hash, now).isEmpty()) {
            tx.save(
                new LeaveKey(
                    keyId, hash, Set.of(), now, now.plus(CreateSubstitution.IDEMPOTENCY_TTL)));
          }
          return null;
        });
    LeaveRef leave =
        new LeaveRef(
            UUID.nameUUIDFromBytes(
                    ("LEAVE|" + actor.id().value() + "|" + idempotencyKey)
                        .getBytes(StandardCharsets.UTF_8))
                .toString(),
            period.startDate(),
            period.endDate());
    List<NewLesson> lessons = input.lessons();
    List<LeaveLesson> results =
        LeaveLanes.run(
            executors,
            lessons.stream().map(NewLesson::substitutionDate).toList(),
            i -> SubstitutionType.CLASS_SWAP.name().equals(lessons.get(i).substitutionType()),
            i -> lesson(actor, leave, keyId, i, input));
    List<Substitution> created =
        results.stream()
            .map(LeaveLesson::substitution)
            .filter(Objects::nonNull)
            .sorted(
                Comparator.comparing(Substitution::date)
                    .thenComparing(s -> s.range().start(), Comparator.<LocalTime>naturalOrder())
                    .thenComparing(s -> s.id().value()))
            .toList();
    if (created.isEmpty()) {
      log.warn(
          "No lesson of absence {} of {} was created ({} asked for)",
          leave.id(),
          requesterId.value(),
          results.size());
      return new Created(null, results);
    }
    announce(actor, leave, keyId, created);
    return new Created(leave, results);
  }

  private LeaveLesson lesson(
      CurrentUser actor, LeaveRef leave, String keyId, int index, NewLeave input) {
    NewLesson lesson = input.lessons().get(index);
    String lessonKey =
        UUID.nameUUIDFromBytes((keyId + "|" + index).getBytes(StandardCharsets.UTF_8)).toString();
    try {
      return lessons.createInLeave(
          actor,
          leave,
          lessonKey,
          new NewSubstitution(
              input.requesterId(),
              lesson.subjectOfferingId(),
              lesson.substitutionDate(),
              lesson.timeSlotIds(),
              input.justification(),
              lesson.substitutionType(),
              true,
              lesson.substituteTeacherId(),
              lesson.classSwap()));
    } catch (RuntimeException e) {
      log.error("Lesson {} of absence {} not created", index, leave.id(), e);
      return new LeaveLesson(
          null, null, new LessonProblem(ProblemCode.INTERNAL_ERROR, List.of(), List.of()));
    }
  }

  private void announce(
      CurrentUser actor, LeaveRef leave, String keyId, List<Substitution> lessons) {
    try {
      tellOnce(actor, leave, keyId, lessons);
    } catch (RuntimeException e) {
      log.error(
          "The lessons of absence {} exist but their notices not yet: a repetition sends them",
          leave.id(),
          e);
      throw e;
    }
  }

  private static Optional<LeaveKey> live(Optional<LeaveKey> key, String hash, Instant now) {
    Optional<LeaveKey> found = key.filter(k -> k.expiresAt().isAfter(now));
    if (found.isPresent() && !found.get().requestHash().equals(hash)) {
      throw new DomainException(
          ProblemCode.IDEMPOTENCY_KEY_REUSED, "The Idempotency-Key was used with another body");
    }
    return found;
  }

  private void tellOnce(
      CurrentUser actor, LeaveRef leave, String keyId, List<Substitution> lessons) {
    store.inTransaction(
        tx -> {
          LeaveKey key = tx.leaveKey(keyId).orElseThrow();
          List<Substitution> fresh =
              lessons.stream().filter(s -> !key.announced().contains(s.id().value())).toList();
          if (fresh.isEmpty()) {
            return null;
          }
          tx.leftWithoutSubstitute(fresh);
          List<Notification> notices =
              LeaveOutbox.of(
                  tx,
                  actor.id(),
                  leave,
                  LeaveNotices.created(
                      leave,
                      fresh.stream().map(SubstitutionSummary::of).toList(),
                      fresh.getFirst().createdBy()),
                  clock);
          Set<String> announced = new HashSet<>(key.announced());
          fresh.forEach(s -> announced.add(s.id().value()));
          tx.save(
              new LeaveKey(keyId, key.requestHash(), announced, key.createdAt(), key.expiresAt()));
          notices.forEach(tx::add);
          return null;
        });
  }

  private Period validated(NewLeave input, String idempotencyKey) {
    List<FieldViolation> violations = new ArrayList<>();
    if (idempotencyKey == null) {
      violations.add(CreateSubstitution.required("Idempotency-Key"));
    } else if (!isUuid(idempotencyKey)) {
      violations.add(CreateSubstitution.invalidFormat("Idempotency-Key"));
    }
    if (input.requesterId() != null && UserId.parse(input.requesterId()).isEmpty()) {
      violations.add(CreateSubstitution.invalidFormat("requester_id"));
    }
    LocalDate start = date("start_date", input.startDate(), violations);
    LocalDate end = date("end_date", input.endDate(), violations);
    if (start != null && end != null) {
      if (end.isBefore(start)) {
        violations.add(
            new FieldViolation(
                "end_date",
                FieldErrorCode.START_NOT_BEFORE_END,
                "end_date comes before start_date"));
      } else if (end.isAfter(start.plusDays(MAX_DAYS))) {
        violations.add(CreateSubstitution.invalidValue("end_date", "At most 30 days"));
      }
    }
    try {
      Justification.of(input.justification());
    } catch (DomainException e) {
      violations.addAll(e.violations());
    }
    if (!Boolean.TRUE.equals(input.hasActivityDeclaration())) {
      violations.add(
          new FieldViolation(
              "has_activity_declaration",
              FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED,
              "The absence declares the activities once for every lesson (§27, D2)"));
    }
    List<NewLesson> lessons = input.lessons() == null ? List.of() : input.lessons();
    if (lessons.isEmpty()) {
      violations.add(CreateSubstitution.required("lessons"));
    } else if (lessons.size() > MAX_LESSONS) {
      violations.add(CreateSubstitution.invalidValue("lessons", "At most 200 lessons"));
    }
    for (int i = 0; i < lessons.size() && lessons.size() <= MAX_LESSONS; i++) {
      violations.addAll(lessonViolations("lessons[" + i + "].", lessons.get(i), start, end));
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    return new Period(start, end);
  }

  private static List<FieldViolation> lessonViolations(
      String prefix, NewLesson lesson, LocalDate start, LocalDate end) {
    if (lesson == null) {
      return List.of(CreateSubstitution.required(prefix.substring(0, prefix.length() - 1)));
    }
    List<FieldViolation> violations = new ArrayList<>();
    CreateSubstitution.violationsOf(
            new NewSubstitution(
                null,
                lesson.subjectOfferingId(),
                lesson.substitutionDate(),
                lesson.timeSlotIds(),
                "-",
                lesson.substitutionType(),
                true,
                lesson.substituteTeacherId(),
                lesson.classSwap()))
        .forEach(
            v -> violations.add(new FieldViolation(prefix + v.field(), v.code(), v.message())));
    LocalDate date = parsed(lesson.substitutionDate());
    if (date != null
        && start != null
        && end != null
        && (date.isBefore(start) || date.isAfter(end))) {
      violations.add(
          CreateSubstitution.invalidValue(
              prefix + "substitution_date", "The lesson is outside the period"));
    }
    LocalDate swapDate = lesson.classSwap() == null ? null : parsed(lesson.classSwap().swapDate());
    if (swapDate != null
        && start != null
        && end != null
        && !swapDate.isBefore(start)
        && !swapDate.isAfter(end)) {
      violations.add(
          CreateSubstitution.invalidValue(
              prefix + "class_swap.swap_date", "The swap lesson falls inside the period (D5)"));
    }
    return violations;
  }

  private static LocalDate date(String field, String value, List<FieldViolation> violations) {
    if (value == null) {
      violations.add(CreateSubstitution.required(field));
      return null;
    }
    LocalDate date = parsed(value);
    if (date == null) {
      violations.add(CreateSubstitution.invalidFormat(field));
    }
    return date;
  }

  private static LocalDate parsed(String value) {
    try {
      return value == null ? null : LocalDate.parse(value);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  private static boolean isUuid(String value) {
    try {
      return UUID.fromString(value).toString().equalsIgnoreCase(value);
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  private static String hash(CurrentUser actor, UserId requesterId, NewLeave input) {
    StringBuilder canonical =
        new StringBuilder(
            String.join(
                "\n",
                actor.id().value(),
                requesterId.value(),
                input.startDate(),
                input.endDate(),
                Texts.strip(input.justification())));
    for (NewLesson lesson : input.lessons()) {
      SwapInput swap = lesson.classSwap();
      canonical
          .append('\n')
          .append(
              String.join(
                  "|",
                  lesson.subjectOfferingId(),
                  lesson.substitutionDate(),
                  String.join(",", lesson.timeSlotIds()),
                  lesson.substitutionType(),
                  String.valueOf(lesson.substituteTeacherId()),
                  swap == null
                      ? "null"
                      : String.join(
                          ",",
                          swap.swapTeacherId(),
                          swap.swapSubjectOfferingId(),
                          swap.swapDate(),
                          String.join(",", swap.swapTimeSlotIds()))));
    }
    return CreateSubstitution.sha256(canonical.toString());
  }
}
