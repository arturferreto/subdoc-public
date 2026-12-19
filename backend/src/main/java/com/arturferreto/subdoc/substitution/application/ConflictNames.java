package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ConflictNames {

  private final Map<UserId, String> teachers;
  private final Map<ClassId, String> classes;
  private final Map<SubjectOfferingId, String> subjects;

  private ConflictNames(
      Map<UserId, String> teachers,
      Map<ClassId, String> classes,
      Map<SubjectOfferingId, String> subjects) {
    this.teachers = teachers;
    this.classes = classes;
    this.subjects = subjects;
  }

  static ConflictNames of(
      Collection<Conflict> conflicts, SubstitutionStore store, AcademicStore academic) {
    Set<UserId> teacherIds = new LinkedHashSet<>();
    Set<ClassId> classIds = new LinkedHashSet<>();
    Set<SubjectOfferingId> offeringIds = new LinkedHashSet<>();
    for (Conflict conflict : conflicts) {
      teacherIds.add(conflict.teacherId());
      classIds.add(conflict.classId());
      if (conflict.offeringId() != null) {
        offeringIds.add(conflict.offeringId());
      }
    }
    Map<ClassId, String> classes = new HashMap<>();
    if (!classIds.isEmpty()) {
      academic
          .findClasses(classIds)
          .forEach((id, schoolClass) -> classes.put(id, schoolClass.name()));
    }
    Map<SubjectOfferingId, String> subjects = new HashMap<>();
    if (!offeringIds.isEmpty()) {
      academic
          .findOfferings(offeringIds)
          .forEach((id, offering) -> subjects.put(id, offering.subjectName()));
    }
    return new ConflictNames(
        teacherIds.isEmpty() ? Map.of() : store.teacherNames(teacherIds), classes, subjects);
  }

  List<Map<String, Object>> items(List<Conflict> conflicts) {
    return conflicts.stream().map(this::item).toList();
  }

  Map<String, Object> item(Conflict conflict) {
    Map<String, Object> item = new HashMap<>();
    item.put("code", conflict.code().name());
    item.put("side", conflict.side().name());
    item.put("message", message(conflict));
    item.put("date", conflict.date().toString());
    item.put("time_slot_id", conflict.timeSlotId().value());
    item.put("time_slot_name", conflict.timeSlotName());
    item.put("start_time", conflict.range().start().toString());
    item.put("end_time", conflict.range().end().toString());
    item.put("teacher_id", conflict.teacherId().value());
    item.put("teacher_name", teachers.get(conflict.teacherId()));
    item.put("class_id", conflict.classId().value());
    item.put("class_name", classes.get(conflict.classId()));
    item.put(
        "subject_name", conflict.offeringId() == null ? null : subjects.get(conflict.offeringId()));
    item.put(
        "conflicting_substitution_id",
        conflict.conflictingSubstitutionId() == null
            ? null
            : conflict.conflictingSubstitutionId().value());
    return item;
  }

  static String message(Conflict conflict) {
    return conflict.code()
        + " on "
        + conflict.date()
        + " from "
        + conflict.range().start()
        + " to "
        + conflict.range().end();
  }
}
