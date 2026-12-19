package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicTransaction;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.maintenance.domain.Selector.Field;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class Revalidation {

  private static final Logger log = LoggerFactory.getLogger(Revalidation.class);

  private MaintenanceTask task;

  void request(AcademicTransaction tx, List<Selector> selectors, UserId actor, Instant now) {
    task = MaintenanceTask.revalidation(selectors, actor, now);
    tx.add(task);
  }

  long run(SubstitutionReferences substitutions) {
    if (task == null) {
      return 0;
    }
    try {
      return substitutions.revalidate(task);
    } catch (RuntimeException e) {
      log.error("Maintenance task {} stays PENDING after an error", task.id(), e);
      return 0;
    }
  }

  static List<Selector> lessonChanged(TeachingSchedule lesson) {
    String weekday = lesson.weekday().name();
    return List.of(
        Selector.where(Field.PARTICIPANT, lesson.teacherId().value()).and(Field.WEEKDAY, weekday),
        Selector.where(Field.CLASS, lesson.classId().value()).and(Field.WEEKDAY, weekday));
  }

  static List<Selector> datesChanged(CalendarEvent before, CalendarEvent after) {
    LocalDate start =
        before.startDate().isBefore(after.startDate()) ? before.startDate() : after.startDate();
    LocalDate end = before.endDate().isAfter(after.endDate()) ? before.endDate() : after.endDate();
    return List.of(Selector.between(start, end));
  }

  static List<Selector> using(RecordKind kind, String id) {
    Field field =
        switch (kind) {
          case COURSE -> Field.COURSE;
          case SCHOOL_CLASS -> Field.CLASS;
          case SUBJECT -> Field.SUBJECT;
          case SUBJECT_OFFERING -> Field.OFFERING;
          case TIME_SLOT -> Field.TIME_SLOT;
          case TEACHING_SCHEDULE ->
              throw new IllegalArgumentException(kind + " needs the record itself");
        };
    return List.of(Selector.where(field, id));
  }

  static List<Selector> using(TeachingSchedule lesson) {
    return List.of(
        Selector.where(Field.REQUESTER, lesson.teacherId().value())
            .and(Field.OFFERING, lesson.subjectOfferingId().value())
            .and(Field.TIME_SLOT, lesson.timeSlotId().value())
            .and(Field.WEEKDAY, lesson.weekday().name())
            .within(lesson.validFrom(), lesson.validUntil()));
  }
}
