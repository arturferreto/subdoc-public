package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.domain.ScheduleConflict;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TeachingScheduleConflictException extends DomainException {

  private final List<ScheduleConflict> conflicts;

  public TeachingScheduleConflictException(List<ScheduleConflict> conflicts) {
    super(ProblemCode.TEACHING_SCHEDULE_CONFLICT, "The lesson overlaps other lessons");
    this.conflicts = List.copyOf(conflicts);
  }

  public List<ScheduleConflict> conflicts() {
    return conflicts;
  }

  @Override
  public Map<String, Object> extensions() {
    return Map.of(
        "conflicts", conflicts.stream().map(TeachingScheduleConflictException::item).toList());
  }

  private static Map<String, Object> item(ScheduleConflict conflict) {
    Map<String, Object> item = new HashMap<>();
    item.put("side", conflict.side().name());
    item.put("conflicting_teaching_schedule_id", conflict.conflictingTeachingScheduleId().value());
    item.put("teacher_id", conflict.teacherId() == null ? null : conflict.teacherId().value());
    item.put("teacher_name", conflict.teacherName());
    item.put("class_id", conflict.classId() == null ? null : conflict.classId().value());
    item.put("class_name", conflict.className());
    item.put("subject_name", conflict.subjectName());
    item.put("weekday", conflict.weekday().name());
    item.put("time_slot_name", conflict.timeSlotName());
    item.put("start_time", conflict.range().start().toString());
    item.put("end_time", conflict.range().end().toString());
    item.put("valid_from", text(conflict.validFrom()));
    item.put("valid_until", text(conflict.validUntil()));
    return item;
  }

  private static String text(LocalDate date) {
    return date == null ? null : date.toString();
  }
}
