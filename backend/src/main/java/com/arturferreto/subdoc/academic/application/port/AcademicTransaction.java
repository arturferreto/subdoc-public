package com.arturferreto.subdoc.academic.application.port;

import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.academic.domain.AcademicTermId;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.GridLock;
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
import com.arturferreto.subdoc.academic.domain.UniqueKey;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AcademicTransaction {

  void add(MaintenanceTask task);

  Optional<Course> course(CourseId id);

  Optional<SchoolClass> schoolClass(ClassId id);

  Optional<Subject> subject(SubjectId id);

  Optional<SubjectOffering> offering(SubjectOfferingId id);

  Optional<TimeSlot> timeSlot(TimeSlotId id);

  Optional<AcademicTerm> academicTerm(AcademicTermId id);

  List<AcademicTerm> academicTerms(Collection<AcademicTermId> ids);

  Optional<CalendarEvent> calendarEvent(CalendarEventId id);

  List<CalendarEvent> calendarEventsOverlapping(LocalDate from, LocalDate to);

  Optional<TeachingSchedule> teachingSchedule(TeachingScheduleId id);

  List<TeachingSchedule> teachingSchedules(Collection<TeachingScheduleId> ids);

  GridLock gridLock(String id);

  Optional<Teacher> teacher(UserId id);

  List<SchoolClass> classesOf(CourseId courseId);

  List<SubjectOffering> offeringsOfClass(ClassId classId);

  List<SubjectOffering> offeringsOfSubject(SubjectId subjectId);

  Optional<String> uniqueKeyOwner(UniqueKey key);

  void save(Course course);

  void save(SchoolClass schoolClass);

  void save(Subject subject);

  void save(SubjectOffering offering);

  void save(TimeSlot timeSlot);

  void save(AcademicTerm term);

  void save(CalendarEvent event);

  void save(TeachingSchedule lesson);

  void save(GridLock lock);

  void saveLessonCount(Teacher teacher);

  void insert(SubjectOffering offering);

  void insert(AcademicTerm term);

  void copyCourseName(ClassId classId, String courseName);

  void copyClassName(SubjectOfferingId offeringId, String className);

  void copySubjectName(SubjectOfferingId offeringId, String subjectName);

  void createUniqueKey(UniqueKey key, String ownerId);

  void deleteUniqueKey(UniqueKey key);
}
