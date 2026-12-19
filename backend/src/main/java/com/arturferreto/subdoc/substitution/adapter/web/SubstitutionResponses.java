package com.arturferreto.subdoc.substitution.adapter.web;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.substitution.application.GetSubstitution.SubstitutionView;
import com.arturferreto.subdoc.substitution.application.SearchSubstitutions.LeaveCounts;
import com.arturferreto.subdoc.substitution.domain.Cancellation;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.DependentRef;
import com.arturferreto.subdoc.substitution.domain.LeaveRef;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Release;
import com.arturferreto.subdoc.substitution.domain.Reopening;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

final class SubstitutionResponses {

  private SubstitutionResponses() {}

  static String etag(Substitution substitution) {
    return "\"" + substitution.version() + "\"";
  }

  static Map<String, Object> of(SubstitutionView view) {
    Substitution s = view.substitution();
    LessonRef lesson = s.lesson();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("id", s.id().value());
    body.put("requester_id", s.requester().id().value());
    body.put("requester_name", s.requester().name());
    body.put("substitute_teacher_id", s.substitute() == null ? null : s.substitute().id().value());
    body.put("substitute_teacher_name", s.substitute() == null ? null : s.substitute().name());
    body.put("substitution_date", s.date().toString());
    body.put("start_time", s.range().start().toString());
    body.put("end_time", s.range().end().toString());
    body.put("time_slots", s.timeSlots().stream().map(SubstitutionResponses::slot).toList());
    body.put("status", s.status().name());
    body.put("substitution_type", s.type().name());
    ClassSwap swap = s.classSwap();
    body.put("swap_date", swap == null ? null : swap.date().toString());
    body.put("swap_start_time", swap == null ? null : swap.range().start().toString());
    body.put("swap_end_time", swap == null ? null : swap.range().end().toString());
    body.put("review_required", s.review() != null);
    body.put("version", s.version());
    body.put("leave", leave(s.leave()));
    body.put("created_by_id", s.createdBy().id().value());
    body.put("created_by_name", s.createdBy().name());
    body.put("updated_by_id", s.updatedById().value());
    body.put("subject_offering_id", lesson.offeringId().value());
    body.put("course_id", lesson.courseId().value());
    body.put("course_name", lesson.courseName());
    body.put("course_acronym", lesson.courseAcronym());
    body.put("class_id", lesson.classId().value());
    body.put("class_name", lesson.className());
    body.put("class_year", lesson.classYear());
    body.put("class_semester", lesson.classSemester());
    body.put("subject_id", lesson.subjectId().value());
    body.put("subject_name", lesson.subjectName());
    body.put("justification", view.justification());
    body.put("justification_visible", view.justificationVisible());
    Release release = view.lastRelease();
    body.put("last_release", release == null ? null : release(release));
    body.put("has_activity_declaration", s.activityDeclaredById() != null);
    body.put("activity_declared_by_id", value(s.activityDeclaredById()));
    body.put(
        "activity_declared_at",
        s.activityDeclaredAt() == null ? null : s.activityDeclaredAt().toString());
    body.put("class_swap", swap == null ? null : classSwap(swap));
    body.put("dependents", s.dependents().stream().map(SubstitutionResponses::dependent).toList());
    body.put("relies_on_ids", s.reliesOnIds().stream().map(SubstitutionId::value).toList());
    body.put("review_reason_code", s.review() == null ? null : s.review().reason().name());
    body.put("review_side", s.review() == null ? null : s.review().side().name());
    body.put("review_flagged_at", s.review() == null ? null : s.review().flaggedAt().toString());
    body.put("origin", s.origin());
    body.put("created_at", s.createdAt().toString());
    body.put("updated_at", s.updatedAt().toString());
    body.put("confirmed_at", s.confirmation() == null ? null : s.confirmation().at().toString());
    body.put(
        "confirmed_by_id", s.confirmation() == null ? null : s.confirmation().by().id().value());
    body.put("confirmed_by_name", s.confirmation() == null ? null : s.confirmation().by().name());
    Reopening reopening = s.reopening();
    body.put("reopened_at", reopening == null ? null : reopening.at().toString());
    body.put("reopened_by_id", reopening == null ? null : reopening.by().id().value());
    body.put("reopened_by_name", reopening == null ? null : reopening.by().name());
    Cancellation cancellation = s.cancellation();
    Person cancelledBy = cancellation == null ? null : cancellation.by();
    body.put("cancelled_at", cancellation == null ? null : cancellation.at().toString());
    body.put("cancelled_by_id", cancelledBy == null ? null : cancelledBy.id().value());
    body.put("cancelled_by_name", cancelledBy == null ? null : cancelledBy.name());
    body.put("cancellation_reason", cancellation == null ? null : cancellation.reason());
    body.put(
        "cancellation_reason_code",
        cancellation != null && cancellation.requesterDeactivated()
            ? "REQUESTER_DEACTIVATED"
            : null);
    return body;
  }

  static Map<String, Object> summary(SubstitutionSummary s) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("id", s.id().value());
    body.put("requester_id", s.requester().id().value());
    body.put("requester_name", s.requester().name());
    body.put("substitute_teacher_id", s.substitute() == null ? null : s.substitute().id().value());
    body.put("substitute_teacher_name", s.substitute() == null ? null : s.substitute().name());
    body.put("substitution_date", s.date().toString());
    body.put("start_time", s.range().start().toString());
    body.put("end_time", s.range().end().toString());
    body.put("time_slots", s.timeSlots().stream().map(SubstitutionResponses::slot).toList());
    body.put("status", s.status().name());
    body.put("substitution_type", s.type().name());
    body.put("swap_date", s.swapDate() == null ? null : s.swapDate().toString());
    body.put("swap_start_time", s.swapRange() == null ? null : s.swapRange().start().toString());
    body.put("swap_end_time", s.swapRange() == null ? null : s.swapRange().end().toString());
    body.put("review_required", s.reviewRequired());
    body.put("version", s.version());
    body.put("leave", leave(s.leave()));
    return body;
  }

  static Map<String, Object> summary(SubstitutionSummary s, Map<String, LeaveCounts> leaves) {
    Map<String, Object> body = summary(s);
    LeaveCounts counts = s.leave() == null ? null : leaves.get(s.leave().id());
    if (counts != null) {
      @SuppressWarnings("unchecked")
      Map<String, Object> leave = (Map<String, Object>) body.get("leave");
      leave.put("lesson_count", counts.lessonCount());
      Map<String, Object> byStatus = new LinkedHashMap<>();
      counts
          .byStatus()
          .forEach((status, n) -> byStatus.put(status.name().toLowerCase(Locale.ROOT), n));
      leave.put("status_counts", byStatus);
    }
    return body;
  }

  static Map<String, Object> leave(LeaveRef leave) {
    if (leave == null) {
      return null;
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("id", leave.id());
    body.put("start_date", leave.startDate().toString());
    body.put("end_date", leave.endDate().toString());
    return body;
  }

  private static Map<String, Object> classSwap(ClassSwap swap) {
    LessonRef lesson = swap.lesson();
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("swap_teacher_id", swap.teacher().id().value());
    map.put("swap_teacher_name", swap.teacher().name());
    map.put("swap_subject_offering_id", lesson.offeringId().value());
    map.put("swap_course_id", lesson.courseId().value());
    map.put("swap_course_name", lesson.courseName());
    map.put("swap_class_id", lesson.classId().value());
    map.put("swap_class_name", lesson.className());
    map.put("swap_class_year", lesson.classYear());
    map.put("swap_subject_id", lesson.subjectId().value());
    map.put("swap_subject_name", lesson.subjectName());
    map.put("swap_date", swap.date().toString());
    map.put("swap_time_slots", swap.timeSlots().stream().map(SubstitutionResponses::slot).toList());
    map.put("swap_start_time", swap.range().start().toString());
    map.put("swap_end_time", swap.range().end().toString());
    return map;
  }

  private static Map<String, Object> dependent(DependentRef ref) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("substitution_id", ref.substitutionId().value());
    map.put("teacher_name", ref.teacherName());
    map.put("requester_id", ref.requesterId().value());
    map.put("requester_name", ref.requesterName());
    map.put("substitute_id", ref.substituteId() == null ? null : ref.substituteId().value());
    map.put("substitute_name", ref.substituteName());
    map.put("substitution_date", ref.date().toString());
    map.put("start_time", ref.range().start().toString());
    map.put("end_time", ref.range().end().toString());
    map.put("class_name", ref.className());
    map.put("status", ref.status().name());
    return map;
  }

  private static Map<String, Object> release(Release release) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("kind", release.kind().name());
    map.put("teacher_id", release.teacher().id().value());
    map.put("teacher_name", release.teacher().name());
    map.put("reason", release.reason());
    map.put("released_at", release.at().toString());
    map.put("acted_by_id", release.actedBy() == null ? null : release.actedBy().id().value());
    map.put("acted_by_name", release.actedBy() == null ? null : release.actedBy().name());
    return map;
  }

  private static Map<String, Object> slot(TimeSlotSnapshot slot) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("time_slot_id", slot.timeSlotId().value());
    map.put("name", slot.name());
    map.put("shift", slot.shift().name());
    map.put("start_time", slot.range().start().toString());
    map.put("end_time", slot.range().end().toString());
    map.put("order", slot.order());
    return map;
  }

  private static String value(UserId id) {
    return id == null ? null : id.value();
  }
}
