package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.importing.domain.ImportRow.CellError;
import com.arturferreto.subdoc.importing.domain.ImportTexts;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.HistoryPosition;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.Justification;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Reason;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import com.arturferreto.subdoc.substitution.domain.SwapShapePolicy;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

public final class LegacyImporter implements Importer {

  private static final Set<String> STATUSES = Set.of("COMPLETED", "CANCELLED");
  private static final int PAGE = 100;

  private static final Map<String, String> SWAP_COLUMNS =
      Map.of(
          "class_swap.swap_subject_offering_id", "swap_subject_name",
          "class_swap.swap_time_slot_ids", "swap_time_slots",
          "class_swap.swap_date", "swap_date");

  private final AcademicStore academic;
  private final IdentityStore identity;
  private final SubstitutionStore substitutions;
  private final Clock clock;

  public LegacyImporter(
      AcademicStore academic,
      IdentityStore identity,
      SubstitutionStore substitutions,
      Clock clock) {
    this.academic = academic;
    this.identity = identity;
    this.substitutions = substitutions;
    this.clock = clock;
  }

  @Override
  public ImportType type() {
    return ImportType.LEGACY_SUBSTITUTIONS;
  }

  @Override
  public List<String> columns() {
    return List.of(
        "requester_email",
        "course_acronym",
        "class_name",
        "class_year",
        "subject_name",
        "date",
        "shift",
        "time_slots",
        "substitution_type",
        "substitute_email",
        "swap_subject_name",
        "swap_date",
        "swap_time_slots",
        "status",
        "justification",
        "cancellation_reason");
  }

  @Override
  public List<String> example() {
    return List.of(
        "maria.souza@escola.example",
        "TI",
        "1º Ano",
        "2026",
        "Matemática",
        "2026-03-02",
        "MORNING",
        "07:30-08:20, 08:20-09:10",
        "ACTIVITY_APPLICATION",
        "joao.lima@escola.example",
        "",
        "",
        "",
        "COMPLETED",
        "Consulta médica",
        "");
  }

  @Override
  public List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines) {
    return plan(actor, null, lines);
  }

  @Override
  public List<RowPlan> plan(CurrentUser actor, String jobId, List<Map<String, String>> lines) {
    LocalDate today = LocalDate.now(clock);
    References references = new References(academic, identity);
    Teacher admin = references.teacher(actor.id());
    Person by = new Person(actor.id(), admin == null ? actor.email() : admin.name());
    Set<String> registered = registered(lines);
    Set<String> seen = new HashSet<>();
    List<RowPlan> plans = new ArrayList<>();
    for (Map<String, String> line : lines) {
      plans.add(
          RowPlan.check("date", () -> line(line, references, registered, seen, by, jobId, today)));
    }
    return plans;
  }

  private RowPlan line(
      Map<String, String> line,
      References references,
      Set<String> registered,
      Set<String> seen,
      Person by,
      String jobId,
      LocalDate today) {
    Teacher requester = references.teacher("requester_email", line.get("requester_email"));
    SchoolClass schoolClass = references.schoolClass(line);
    Subject subject = references.subject(line);
    SubjectOffering offering = references.offering(schoolClass, subject, "subject_name");
    LocalDate date = pastDate(line, "date", today);
    List<TimeSlotSnapshot> slots =
        slots(references, line.get("shift"), line.get("time_slots"), "time_slots");
    SubstitutionType type = type(line.get("substitution_type"));
    boolean cancelled = cancelled(line.get("status"));
    Justification justification = Justification.of(line.get("justification"));
    String reason =
        cancelled ? Reason.of("cancellation_reason", line.get("cancellation_reason")) : null;
    String substituteEmail = line.get("substitute_email");
    Teacher substitute =
        substituteEmail == null ? null : references.teacher("substitute_email", substituteEmail);
    if (substitute == null && !cancelled) {
      throw DomainException.invalid(
          "substitute_email", FieldErrorCode.REQUIRED, "A COMPLETED one has its substitute");
    }
    if (substitute != null && substitute.id().equals(requester.id())) {
      throw References.Refused.of(RowPlan.error("substitute_email", "REQUESTER_IS_SUBSTITUTE"));
    }
    LessonRef lesson = lesson(references, offering, schoolClass, subject);
    ClassSwap swap = null;
    if (type == SubstitutionType.CLASS_SWAP && substitute != null) {
      Subject swapSubject = references.subject("swap_subject_name", line.get("swap_subject_name"));
      swap =
          new ClassSwap(
              person(substitute),
              lesson(
                  references,
                  references.offering(schoolClass, swapSubject, "swap_subject_name"),
                  schoolClass,
                  swapSubject),
              pastDate(line, "swap_date", today),
              slots(references, line.get("shift"), line.get("swap_time_slots"), "swap_time_slots"));
      List<FieldViolation> shape = SwapShapePolicy.violations(lesson, date, slots, swap);
      if (!shape.isEmpty()) {
        throw DomainException.invalid(
            shape.stream()
                .map(v -> new FieldViolation(SWAP_COLUMNS.get(v.field()), v.code(), v.message()))
                .toList());
      }
    }
    String key = key(requester.id(), schoolClass.id(), date, slots);
    if (!seen.add(key)) {
      return RowPlan.duplicate("date");
    }
    if (registered.contains(key)) {
      return RowPlan.skip(key);
    }
    Substitution imported =
        Substitution.imported(
            substitutions.newSubstitutionId(),
            person(requester),
            substitute == null ? null : person(substitute),
            by,
            lesson,
            date,
            slots,
            justification,
            type,
            swap,
            reason,
            Objects.requireNonNull(jobId, "jobId"),
            clock.instant());
    return RowPlan.create(
        key,
        () ->
            substitutions.inTransaction(
                tx -> {
                  tx.save(imported);
                  return null;
                }));
  }

  private Set<String> registered(List<Map<String, String>> lines) {
    List<LocalDate> dates = new ArrayList<>();
    for (Map<String, String> line : lines) {
      try {
        if (line.get("date") != null) {
          dates.add(LocalDate.parse(line.get("date")));
        }
      } catch (DateTimeParseException e) {
      }
    }
    Set<String> keys = new HashSet<>();
    if (dates.isEmpty()) {
      return keys;
    }
    LocalDate from = dates.stream().min(LocalDate::compareTo).orElseThrow();
    LocalDate to = dates.stream().max(LocalDate::compareTo).orElseThrow();
    HistoryPosition after = null;
    while (true) {
      List<SubstitutionSummary> page = substitutions.history(null, from, to, after, PAGE);
      page.forEach(
          item ->
              keys.add(key(item.requester().id(), item.classId(), item.date(), item.timeSlots())));
      if (page.size() < PAGE) {
        return keys;
      }
      after = HistoryPosition.of(page.getLast());
    }
  }

  private static String key(
      UserId requester, ClassId schoolClass, LocalDate date, List<TimeSlotSnapshot> slots) {
    return requester.value()
        + "|"
        + schoolClass.value()
        + "|"
        + date
        + "|"
        + slots.stream()
            .map(slot -> slot.timeSlotId().value())
            .sorted()
            .collect(Collectors.joining(","));
  }

  private static LocalDate pastDate(Map<String, String> line, String column, LocalDate today) {
    String value = line.get(column);
    if (value == null) {
      throw DomainException.invalid(column, FieldErrorCode.REQUIRED, "The date is required");
    }
    LocalDate date;
    try {
      date = LocalDate.parse(value);
    } catch (DateTimeParseException e) {
      throw DomainException.invalid(column, FieldErrorCode.INVALID_FORMAT, "YYYY-MM-DD");
    }
    if (!date.isBefore(today)) {
      throw References.Refused.of(RowPlan.error(column, "DATE_NOT_IN_PAST"));
    }
    return date;
  }

  private static List<TimeSlotSnapshot> slots(
      References references, String shift, String cell, String column) {
    if (cell == null) {
      throw DomainException.invalid(column, FieldErrorCode.REQUIRED, "The time slots are required");
    }
    List<TimeSlotSnapshot> slots = new ArrayList<>();
    for (String range : cell.split(",")) {
      String[] times = range.strip().split("-");
      if (times.length != 2) {
        throw DomainException.invalid(
            column, FieldErrorCode.INVALID_FORMAT, "HH:mm-HH:mm, separated by commas");
      }
      try {
        slots.add(
            TimeSlotSnapshot.of(
                references.timeSlot(column, shift, times[0].strip(), times[1].strip())));
      } catch (DomainException e) {
        throw DomainException.invalid(
            e.violations().stream()
                .map(
                    v ->
                        v.field().equals("shift")
                            ? v
                            : new FieldViolation(column, v.code(), v.message()))
                .toList());
      }
    }
    if (slots.size() > Substitution.MAX_TIME_SLOTS
        || slots.stream().map(TimeSlotSnapshot::timeSlotId).distinct().count() != slots.size()) {
      throw DomainException.invalid(
          column, FieldErrorCode.INVALID_VALUE, "1 to 12 time slots, without repetition");
    }
    return slots;
  }

  private static SubstitutionType type(String value) {
    if (value == null) {
      throw DomainException.invalid(
          "substitution_type", FieldErrorCode.REQUIRED, "The type is required");
    }
    try {
      return SubstitutionType.valueOf(value);
    } catch (IllegalArgumentException e) {
      throw DomainException.invalid(
          "substitution_type", FieldErrorCode.INVALID_VALUE, "ACTIVITY_APPLICATION or CLASS_SWAP");
    }
  }

  private static boolean cancelled(String status) {
    if (status == null) {
      throw DomainException.invalid("status", FieldErrorCode.REQUIRED, "The status is required");
    }
    if (!STATUSES.contains(status)) {
      throw References.Refused.of(
          new CellError(
              "status",
              "STATUS_NOT_ALLOWED",
              ImportTexts.text("error.STATUS_NOT_ALLOWED", status)));
    }
    return status.equals("CANCELLED");
  }

  private static Person person(Teacher teacher) {
    return new Person(teacher.id(), teacher.name());
  }

  private static LessonRef lesson(
      References references, SubjectOffering offering, SchoolClass schoolClass, Subject subject) {
    return LessonRef.of(offering, schoolClass, references.course(schoolClass.courseId()), subject);
  }
}
