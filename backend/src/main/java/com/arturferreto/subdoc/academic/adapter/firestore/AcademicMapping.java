package com.arturferreto.subdoc.academic.adapter.firestore;

import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.instant;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.timestamp;

import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.academic.domain.AcademicTermId;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.academic.domain.CalendarEventType;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.GridLock;
import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.RecordAudit;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Shift;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TeachingScheduleId;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.google.cloud.firestore.DocumentSnapshot;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class AcademicMapping {

  private AcademicMapping() {}

  static Course course(DocumentSnapshot doc) {
    return new Course(
        new CourseId(doc.getId()), doc.getString("name"), doc.getString("acronym"), audit(doc));
  }

  static SchoolClass schoolClass(DocumentSnapshot doc) {
    Long semester = doc.getLong("semester");
    return new SchoolClass(
        new ClassId(doc.getId()),
        new CourseId(doc.getString("course_id")),
        doc.getString("course_name"),
        doc.getString("name"),
        number(doc.getLong("year")),
        semester == null ? null : semester.intValue(),
        audit(doc));
  }

  static Subject subject(DocumentSnapshot doc) {
    return new Subject(new SubjectId(doc.getId()), doc.getString("name"), audit(doc));
  }

  static SubjectOffering offering(DocumentSnapshot doc) {
    return new SubjectOffering(
        new SubjectOfferingId(doc.getId()),
        new ClassId(doc.getString("class_id")),
        new SubjectId(doc.getString("subject_id")),
        new CourseId(doc.getString("course_id")),
        doc.getString("class_name"),
        doc.getString("subject_name"),
        audit(doc));
  }

  static TimeSlot timeSlot(DocumentSnapshot doc) {
    return new TimeSlot(
        new TimeSlotId(doc.getId()),
        doc.getString("name"),
        Shift.valueOf(doc.getString("shift")),
        new LocalTimeRange(
            LocalTime.parse(doc.getString("start_time")),
            LocalTime.parse(doc.getString("end_time"))),
        number(doc.getLong("order")),
        audit(doc),
        Boolean.TRUE.equals(doc.getBoolean("in_timetable")));
  }

  static AcademicTerm academicTerm(DocumentSnapshot doc) {
    return new AcademicTerm(
        new AcademicTermId(doc.getId()),
        number(doc.getLong("year")),
        number(doc.getLong("semester")),
        LocalDate.parse(doc.getString("start_date")),
        LocalDate.parse(doc.getString("end_date")),
        audit(doc));
  }

  static CalendarEvent calendarEvent(DocumentSnapshot doc) {
    String follows = doc.getString("follows_weekday");
    return new CalendarEvent(
        new CalendarEventId(doc.getId()),
        CalendarEventType.valueOf(doc.getString("type")),
        LocalDate.parse(doc.getString("start_date")),
        LocalDate.parse(doc.getString("end_date")),
        doc.getString("description"),
        follows == null ? null : DayOfWeek.valueOf(follows),
        audit(doc));
  }

  static Map<String, Object> fields(TimeSlot timeSlot) {
    Map<String, Object> fields = audit(timeSlot.audit());
    fields.put("name", timeSlot.name());
    fields.put("shift", timeSlot.shift().name());
    fields.put("start_time", timeSlot.range().start().toString());
    fields.put("end_time", timeSlot.range().end().toString());
    fields.put("order", timeSlot.order());
    fields.put("in_timetable", timeSlot.inTimetable());
    return fields;
  }

  static Map<String, Object> fields(AcademicTerm term) {
    Map<String, Object> fields = audit(term.audit());
    fields.put("year", term.year());
    fields.put("semester", term.semester());
    fields.put("start_date", term.startDate().toString());
    fields.put("end_date", term.endDate().toString());
    return fields;
  }

  static Map<String, Object> fields(CalendarEvent event) {
    Map<String, Object> fields = audit(event.audit());
    fields.put("type", event.type().name());
    fields.put("start_date", event.startDate().toString());
    fields.put("end_date", event.endDate().toString());
    fields.put("description", event.description());
    fields.put(
        "follows_weekday", event.followsWeekday() == null ? null : event.followsWeekday().name());
    return fields;
  }

  static TeachingSchedule teachingSchedule(DocumentSnapshot doc) {
    return new TeachingSchedule(
        new TeachingScheduleId(doc.getId()),
        new UserId(doc.getString("teacher_id")),
        new SubjectOfferingId(doc.getString("subject_offering_id")),
        new TimeSlotId(doc.getString("time_slot_id")),
        DayOfWeek.valueOf(doc.getString("weekday")),
        date(doc.getString("valid_from")),
        date(doc.getString("valid_until")),
        new ClassId(doc.getString("class_id")),
        new CourseId(doc.getString("course_id")),
        new SubjectId(doc.getString("subject_id")),
        new LocalTimeRange(
            LocalTime.parse(doc.getString("start_time")),
            LocalTime.parse(doc.getString("end_time"))),
        audit(doc));
  }

  @SuppressWarnings("unchecked")
  static GridLock gridLock(DocumentSnapshot doc) {
    Object raw = doc.get("entries");
    List<GridLock.Entry> entries = new ArrayList<>();
    if (raw instanceof List<?> list) {
      for (Object item : list) {
        Map<String, Object> entry = (Map<String, Object>) item;
        entries.add(
            new GridLock.Entry(
                new TeachingScheduleId((String) entry.get("teaching_schedule_id")),
                new UserId((String) entry.get("teacher_id")),
                new LocalTimeRange(
                    LocalTime.parse((String) entry.get("start_time")),
                    LocalTime.parse((String) entry.get("end_time"))),
                date((String) entry.get("valid_from")),
                date((String) entry.get("valid_until"))));
      }
    }
    return new GridLock(doc.getId(), entries);
  }

  static Map<String, Object> fields(TeachingSchedule lesson) {
    Map<String, Object> fields = audit(lesson.audit());
    fields.put("teacher_id", lesson.teacherId().value());
    fields.put("subject_offering_id", lesson.subjectOfferingId().value());
    fields.put("time_slot_id", lesson.timeSlotId().value());
    fields.put("weekday", lesson.weekday().name());
    fields.put("valid_from", text(lesson.validFrom()));
    fields.put("valid_until", text(lesson.validUntil()));
    fields.put("class_id", lesson.classId().value());
    fields.put("course_id", lesson.courseId().value());
    fields.put("subject_id", lesson.subjectId().value());
    fields.put("start_time", lesson.range().start().toString());
    fields.put("end_time", lesson.range().end().toString());
    return fields;
  }

  static Map<String, Object> fields(GridLock lock) {
    List<Map<String, Object>> entries = new ArrayList<>();
    for (GridLock.Entry entry : lock.entries()) {
      Map<String, Object> item = new HashMap<>();
      item.put("teaching_schedule_id", entry.teachingScheduleId().value());
      item.put("teacher_id", entry.teacherId().value());
      item.put("start_time", entry.range().start().toString());
      item.put("end_time", entry.range().end().toString());
      item.put("valid_from", text(entry.validFrom()));
      item.put("valid_until", text(entry.validUntil()));
      entries.add(item);
    }
    return Map.of("entries", entries);
  }

  private static LocalDate date(String value) {
    return value == null ? null : LocalDate.parse(value);
  }

  private static String text(LocalDate date) {
    return date == null ? null : date.toString();
  }

  static Map<String, Object> fields(Course course) {
    Map<String, Object> fields = audit(course.audit());
    fields.put("name", course.name());
    fields.put("acronym", course.acronym());
    return fields;
  }

  static Map<String, Object> fields(SchoolClass schoolClass) {
    Map<String, Object> fields = audit(schoolClass.audit());
    fields.put("course_id", schoolClass.courseId().value());
    fields.put("course_name", schoolClass.courseName());
    fields.put("name", schoolClass.name());
    fields.put("year", schoolClass.year());
    fields.put("semester", schoolClass.semester());
    return fields;
  }

  static Map<String, Object> fields(Subject subject) {
    Map<String, Object> fields = audit(subject.audit());
    fields.put("name", subject.name());
    return fields;
  }

  static Map<String, Object> fields(SubjectOffering offering) {
    Map<String, Object> fields = audit(offering.audit());
    fields.put("class_id", offering.classId().value());
    fields.put("subject_id", offering.subjectId().value());
    fields.put("course_id", offering.courseId().value());
    fields.put("class_name", offering.className());
    fields.put("subject_name", offering.subjectName());
    return fields;
  }

  private static RecordAudit audit(DocumentSnapshot doc) {
    return new RecordAudit(
        Boolean.TRUE.equals(doc.getBoolean("is_active")),
        instant(doc.getTimestamp("created_at")),
        userId(doc.getString("created_by_id")),
        instant(doc.getTimestamp("updated_at")),
        userId(doc.getString("updated_by_id")),
        number(doc.getLong("version")));
  }

  private static Map<String, Object> audit(RecordAudit audit) {
    Map<String, Object> fields = new HashMap<>();
    fields.put("is_active", audit.active());
    fields.put("created_at", timestamp(audit.createdAt()));
    fields.put("created_by_id", value(audit.createdById()));
    fields.put("updated_at", timestamp(audit.updatedAt()));
    fields.put("updated_by_id", value(audit.updatedById()));
    fields.put("version", audit.version());
    return fields;
  }

  private static UserId userId(String value) {
    return value == null ? null : new UserId(value);
  }

  private static String value(UserId id) {
    return id == null ? null : id.value();
  }

  private static int number(Long value) {
    return value == null ? 0 : value.intValue();
  }
}
