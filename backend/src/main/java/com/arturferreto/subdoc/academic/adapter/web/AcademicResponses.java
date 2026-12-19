package com.arturferreto.subdoc.academic.adapter.web;

import com.arturferreto.subdoc.academic.application.ListTeacherScheduleOccurrences.ScheduleOccurrence;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents.EventChange;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules.LessonChange;
import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventType;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Shift;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

final class AcademicResponses {

  private AcademicResponses() {}

  record CourseResponse(
      String id,
      String name,
      String acronym,
      boolean isActive,
      Instant createdAt,
      Instant updatedAt,
      long version) {

    static CourseResponse of(Course course) {
      return new CourseResponse(
          course.id().value(),
          course.name(),
          course.acronym(),
          course.active(),
          course.audit().createdAt(),
          course.audit().updatedAt(),
          course.audit().version());
    }
  }

  record SchoolClassResponse(
      String id,
      String courseId,
      String courseName,
      String name,
      int year,
      Integer semester,
      boolean isActive,
      Instant createdAt,
      Instant updatedAt,
      long version) {

    static SchoolClassResponse of(SchoolClass schoolClass) {
      return new SchoolClassResponse(
          schoolClass.id().value(),
          schoolClass.courseId().value(),
          schoolClass.courseName(),
          schoolClass.name(),
          schoolClass.year(),
          schoolClass.semester(),
          schoolClass.active(),
          schoolClass.audit().createdAt(),
          schoolClass.audit().updatedAt(),
          schoolClass.audit().version());
    }
  }

  record SubjectResponse(
      String id,
      String name,
      boolean isActive,
      Instant createdAt,
      Instant updatedAt,
      long version) {

    static SubjectResponse of(Subject subject) {
      return new SubjectResponse(
          subject.id().value(),
          subject.name(),
          subject.active(),
          subject.audit().createdAt(),
          subject.audit().updatedAt(),
          subject.audit().version());
    }
  }

  record SubjectOfferingResponse(
      String id,
      String classId,
      String subjectId,
      String courseId,
      String className,
      String subjectName,
      boolean isActive,
      Instant createdAt,
      Instant updatedAt,
      long version) {

    static SubjectOfferingResponse of(SubjectOffering offering) {
      return new SubjectOfferingResponse(
          offering.id().value(),
          offering.classId().value(),
          offering.subjectId().value(),
          offering.courseId().value(),
          offering.className(),
          offering.subjectName(),
          offering.active(),
          offering.audit().createdAt(),
          offering.audit().updatedAt(),
          offering.audit().version());
    }
  }

  record TimeSlotResponse(
      String id,
      String name,
      Shift shift,
      String startTime,
      String endTime,
      int order,
      boolean isActive,
      Instant createdAt,
      Instant updatedAt,
      long version) {

    static TimeSlotResponse of(TimeSlot timeSlot) {
      return new TimeSlotResponse(
          timeSlot.id().value(),
          timeSlot.name(),
          timeSlot.shift(),
          timeSlot.range().start().toString(),
          timeSlot.range().end().toString(),
          timeSlot.order(),
          timeSlot.active(),
          timeSlot.audit().createdAt(),
          timeSlot.audit().updatedAt(),
          timeSlot.audit().version());
    }
  }

  record AcademicTermResponse(
      String id,
      int year,
      int semester,
      LocalDate startDate,
      LocalDate endDate,
      boolean isActive,
      Instant createdAt,
      Instant updatedAt,
      long version) {

    static AcademicTermResponse of(AcademicTerm term) {
      return new AcademicTermResponse(
          term.id().value(),
          term.year(),
          term.semester(),
          term.startDate(),
          term.endDate(),
          term.active(),
          term.audit().createdAt(),
          term.audit().updatedAt(),
          term.audit().version());
    }
  }

  record CalendarEventResponse(
      String id,
      CalendarEventType type,
      LocalDate startDate,
      LocalDate endDate,
      String description,
      String followsWeekday,
      boolean isActive,
      Instant createdAt,
      Instant updatedAt,
      long version) {

    static CalendarEventResponse of(CalendarEvent event) {
      return new CalendarEventResponse(
          event.id().value(),
          event.type(),
          event.startDate(),
          event.endDate(),
          event.description(),
          event.followsWeekday() == null ? null : event.followsWeekday().name(),
          event.active(),
          event.audit().createdAt(),
          event.audit().updatedAt(),
          event.audit().version());
    }
  }

  record CalendarEventResult(CalendarEventResponse calendarEvent, long reviewFlaggedCount) {

    static CalendarEventResult of(EventChange change) {
      return new CalendarEventResult(
          CalendarEventResponse.of(change.event()), change.reviewFlaggedCount());
    }
  }

  record TeachingScheduleResponse(
      String id,
      String teacherId,
      String subjectOfferingId,
      String timeSlotId,
      String weekday,
      LocalDate validFrom,
      LocalDate validUntil,
      String classId,
      String courseId,
      String subjectId,
      String startTime,
      String endTime,
      boolean isActive,
      Instant createdAt,
      Instant updatedAt,
      long version) {

    static TeachingScheduleResponse of(TeachingSchedule lesson) {
      return new TeachingScheduleResponse(
          lesson.id().value(),
          lesson.teacherId().value(),
          lesson.subjectOfferingId().value(),
          lesson.timeSlotId().value(),
          lesson.weekday().name(),
          lesson.validFrom(),
          lesson.validUntil(),
          lesson.classId().value(),
          lesson.courseId().value(),
          lesson.subjectId().value(),
          lesson.range().start().toString(),
          lesson.range().end().toString(),
          lesson.active(),
          lesson.audit().createdAt(),
          lesson.audit().updatedAt(),
          lesson.audit().version());
    }
  }

  record TeachingScheduleResult(
      TeachingScheduleResponse teachingSchedule, long reviewFlaggedCount) {

    static TeachingScheduleResult of(LessonChange change) {
      return new TeachingScheduleResult(
          TeachingScheduleResponse.of(change.lesson()), change.reviewFlaggedCount());
    }
  }

  record TimeSlotSnapshotResponse(
      String timeSlotId, String name, Shift shift, String startTime, String endTime, int order) {

    static TimeSlotSnapshotResponse of(TimeSlot timeSlot) {
      return new TimeSlotSnapshotResponse(
          timeSlot.id().value(),
          timeSlot.name(),
          timeSlot.shift(),
          timeSlot.range().start().toString(),
          timeSlot.range().end().toString(),
          timeSlot.order());
    }
  }

  record ScheduleOccurrenceResponse(
      LocalDate date,
      String subjectOfferingId,
      String subjectName,
      String classId,
      String className,
      String courseId,
      String courseName,
      List<TimeSlotSnapshotResponse> timeSlots,
      List<Object> knownConflicts,
      String openSubstitutionId) {

    static ScheduleOccurrenceResponse of(ScheduleOccurrence occurrence) {
      return new ScheduleOccurrenceResponse(
          occurrence.date(),
          occurrence.offering().id().value(),
          occurrence.offering().subjectName(),
          occurrence.offering().classId().value(),
          occurrence.offering().className(),
          occurrence.offering().courseId().value(),
          occurrence.courseName(),
          occurrence.timeSlots().stream().map(TimeSlotSnapshotResponse::of).toList(),
          List.of(),
          occurrence.openSubstitutionId());
    }
  }

  record DeactivationImpact(long futureSubstitutionsCount) {}
}
