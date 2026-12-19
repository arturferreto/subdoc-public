package com.arturferreto.subdoc.academic.application.port;

import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TeachingScheduleId;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

public interface AcademicStore {

  CourseId newCourseId();

  ClassId newClassId();

  SubjectId newSubjectId();

  TimeSlotId newTimeSlotId();

  CalendarEventId newCalendarEventId();

  TeachingScheduleId newTeachingScheduleId();

  Optional<Teacher> findTeacher(UserId id);

  List<TeachingSchedule> activeLessonsOf(UserId teacherId);

  List<TeachingSchedule> activeLessonsOn(DayOfWeek weekday);

  List<CalendarEvent> findCalendarEventsOverlapping(LocalDate from, LocalDate to);

  Map<SubjectOfferingId, SubjectOffering> findOfferings(Collection<SubjectOfferingId> ids);

  Map<ClassId, SchoolClass> findClasses(Collection<ClassId> ids);

  Optional<Course> findCourse(CourseId id);

  List<TeachingSchedule> activeLessonsOfClass(ClassId classId);

  Optional<TeachingSchedule> findTeachingSchedule(TeachingScheduleId id);

  Optional<Subject> findSubject(SubjectId id);

  Map<TimeSlotId, TimeSlot> findTimeSlots(Collection<TimeSlotId> ids);

  List<TimeSlot> findActiveTimeSlots();

  List<AcademicTerm> findAcademicTerms();

  List<Course> findCourses();

  List<Subject> findSubjects();

  List<TimeSlot> findAllTimeSlots();

  List<CalendarEvent> findCalendarEvents();

  List<SchoolClass> findAllClasses();

  List<SubjectOffering> findAllOfferings();

  List<TeachingSchedule> findAllLessons();

  List<Teacher> findAllTeachers();

  boolean exists(RecordKind kind, String id);

  <T> T inTransaction(Function<AcademicTransaction, T> work);
}
