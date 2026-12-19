package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences.Asked;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences.Commitment;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences.LessonMove;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.EffectiveScheduleService;
import com.arturferreto.subdoc.academic.domain.EffectiveScheduleService.EffectiveDaySchedule;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TeachingScheduleId;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

public class ListTeacherScheduleOccurrences {

  static final int MAX_DAYS = 29;

  public record ScheduleOccurrence(
      LocalDate date,
      SubjectOffering offering,
      String courseName,
      List<TimeSlot> timeSlots,
      String openSubstitutionId) {}

  private final AcademicStore store;
  private final SubstitutionReferences substitutions;
  private final EffectiveScheduleService effectiveSchedule = new EffectiveScheduleService();

  public ListTeacherScheduleOccurrences(AcademicStore store, SubstitutionReferences substitutions) {
    this.store = store;
    this.substitutions = substitutions;
  }

  public List<ScheduleOccurrence> list(
      String teacherId, String dateFrom, String dateTo, String classId) {
    UserId teacher =
        UserId.parse(teacherId)
            .orElseThrow(() -> new DomainException(ProblemCode.NOT_FOUND, "No such teacher"));
    List<FieldViolation> violations = new ArrayList<>();
    LocalDate from = date("date_from", dateFrom, violations);
    LocalDate to = date("date_to", dateTo, violations);
    if (from != null && to != null) {
      if (to.isBefore(from)) {
        violations.add(
            new FieldViolation(
                "date_to", FieldErrorCode.START_NOT_BEFORE_END, "date_to comes before date_from"));
      } else if (to.isAfter(from.plusDays(MAX_DAYS))) {
        violations.add(
            new FieldViolation("date_to", FieldErrorCode.INVALID_VALUE, "At most 30 days (C-38)"));
      }
    }
    Optional<ClassId> onlyClass = Optional.empty();
    if (classId != null) {
      onlyClass = ClassId.parse(classId);
      if (onlyClass.isEmpty()) {
        violations.add(
            new FieldViolation("class_id", FieldErrorCode.INVALID_FORMAT, "class_id is malformed"));
      }
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    if (store.findTeacher(teacher).isEmpty()) {
      throw new DomainException(ProblemCode.NOT_FOUND, "No such teacher");
    }
    Optional<ClassId> filter = onlyClass;
    List<LessonMove> moves = substitutions.lessonMoves(teacher, from, to);
    List<TeachingSchedule> lessons =
        Stream.concat(store.activeLessonsOf(teacher).stream(), received(teacher, moves).stream())
            .filter(lesson -> filter.map(lesson.classId()::equals).orElse(true))
            .toList();
    List<CalendarEvent> events = store.findCalendarEventsOverlapping(from, to);

    Map<SubjectOfferingId, SubjectOffering> offerings =
        store.findOfferings(
            lessons.stream().map(TeachingSchedule::subjectOfferingId).distinct().toList());
    Map<ClassId, SchoolClass> classes =
        store.findClasses(lessons.stream().map(TeachingSchedule::classId).distinct().toList());
    Map<TimeSlotId, TimeSlot> timeSlots =
        store.findTimeSlots(lessons.stream().map(TeachingSchedule::timeSlotId).distinct().toList());
    List<TimeSlot> shiftSlots = new ArrayList<>(timeSlots.values());
    store.findActiveTimeSlots().stream()
        .filter(slot -> !timeSlots.containsKey(slot.id()))
        .forEach(shiftSlots::add);

    List<List<TeachingSchedule>> groups = new ArrayList<>();
    List<LocalDate> dates = new ArrayList<>();
    for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
      LocalDate on = date;
      EffectiveDaySchedule day = effectiveSchedule.dayOf(date, lessons, events);
      EffectiveDaySchedule kept =
          new EffectiveDaySchedule(
              date, day.lessons().stream().filter(lesson -> !released(moves, on, lesson)).toList());
      for (List<TeachingSchedule> group : effectiveSchedule.occurrences(kept, shiftSlots)) {
        groups.add(group);
        dates.add(date);
      }
    }
    List<Asked> asked = substitutions.asked(teacher, from, to);
    List<ScheduleOccurrence> occurrences = new ArrayList<>();
    for (int i = 0; i < groups.size(); i++) {
      List<TeachingSchedule> group = groups.get(i);
      TeachingSchedule first = group.getFirst();
      SubjectOffering offering = offerings.get(first.subjectOfferingId());
      SchoolClass schoolClass = classes.get(first.classId());
      List<TimeSlot> slots =
          group.stream().map(lesson -> timeSlots.get(lesson.timeSlotId())).toList();
      if (offering == null || schoolClass == null || slots.contains(null)) {
        continue;
      }
      LocalDate date = dates.get(i);
      String open =
          asked.stream()
              .filter(
                  a ->
                      a.date().equals(date)
                          && group.stream().anyMatch(l -> l.timeSlotId().equals(a.timeSlotId())))
              .map(Asked::substitutionId)
              .findFirst()
              .orElse(null);
      occurrences.add(
          new ScheduleOccurrence(date, offering, schoolClass.courseName(), slots, open));
    }
    return occurrences;
  }

  public List<Commitment> commitments(
      CurrentUser actor, String teacherId, String dateFrom, String dateTo) {
    UserId teacher =
        UserId.parse(teacherId)
            .orElseThrow(() -> new DomainException(ProblemCode.NOT_FOUND, "No such teacher"));
    if (!actor.isAdmin() && !actor.id().equals(teacher)) {
      throw new DomainException(
          ProblemCode.FORBIDDEN, "Only one's own commitments, or an ADMIN's view of them");
    }
    return substitutions.commitments(teacher, LocalDate.parse(dateFrom), LocalDate.parse(dateTo));
  }

  private List<TeachingSchedule> received(UserId teacher, List<LessonMove> moves) {
    List<LessonMove> received = moves.stream().filter(LessonMove::received).toList();
    if (received.isEmpty()) {
      return List.of();
    }
    Map<SubjectOfferingId, SubjectOffering> offerings =
        store.findOfferings(received.stream().map(LessonMove::offeringId).distinct().toList());
    Map<TimeSlotId, TimeSlot> slots =
        store.findTimeSlots(received.stream().map(LessonMove::timeSlotId).distinct().toList());
    List<TeachingSchedule> lessons = new ArrayList<>();
    for (LessonMove move : received) {
      SubjectOffering offering = offerings.get(move.offeringId());
      TimeSlot slot = slots.get(move.timeSlotId());
      if (offering == null || slot == null) {
        continue;
      }
      lessons.add(
          new TeachingSchedule(
              new TeachingScheduleId("received_" + move.date() + "_" + slot.id().value()),
              teacher,
              offering.id(),
              slot.id(),
              move.date().getDayOfWeek(),
              move.date(),
              move.date(),
              offering.classId(),
              offering.courseId(),
              offering.subjectId(),
              slot.range(),
              offering.audit()));
    }
    return lessons;
  }

  private static boolean released(List<LessonMove> moves, LocalDate date, TeachingSchedule lesson) {
    return moves.stream()
        .anyMatch(
            move ->
                !move.received()
                    && move.date().equals(date)
                    && move.offeringId().equals(lesson.subjectOfferingId())
                    && move.timeSlotId().equals(lesson.timeSlotId()));
  }

  private static LocalDate date(String field, String value, List<FieldViolation> violations) {
    if (value == null) {
      violations.add(new FieldViolation(field, FieldErrorCode.REQUIRED, field + " is required"));
      return null;
    }
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException e) {
      violations.add(
          new FieldViolation(field, FieldErrorCode.INVALID_FORMAT, field + " must be YYYY-MM-DD"));
      return null;
    }
  }
}
