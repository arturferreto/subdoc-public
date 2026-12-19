package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.AcademicTransaction;
import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.academic.domain.AcademicTermId;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.GridLock;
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
import com.arturferreto.subdoc.academic.domain.UniqueKey;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

public class InMemoryAcademicStore implements AcademicStore {

  private final ReentrantLock lock = new ReentrantLock();
  private final AtomicInteger ids = new AtomicInteger();
  private final Map<CourseId, Course> courses = new HashMap<>();
  private final Map<ClassId, SchoolClass> classes = new HashMap<>();
  private final Map<SubjectId, Subject> subjects = new HashMap<>();
  private final Map<SubjectOfferingId, SubjectOffering> offerings = new HashMap<>();
  private final Map<UserId, Teacher> teachers = new HashMap<>();
  private final Map<TimeSlotId, TimeSlot> timeSlots = new HashMap<>();
  private final Map<AcademicTermId, AcademicTerm> terms = new HashMap<>();
  private final Map<CalendarEventId, CalendarEvent> events = new HashMap<>();
  private final Map<TeachingScheduleId, TeachingSchedule> lessons = new HashMap<>();
  private final Map<String, GridLock> gridLocks = new HashMap<>();
  private final Map<UniqueKey, String> keys = new HashMap<>();
  private final List<MaintenanceTask> tasks = new ArrayList<>();

  public List<MaintenanceTask> tasks() {
    return List.copyOf(tasks);
  }

  public void clear() {
    tasks.clear();
    courses.clear();
    classes.clear();
    subjects.clear();
    offerings.clear();
    teachers.clear();
    timeSlots.clear();
    terms.clear();
    events.clear();
    lessons.clear();
    gridLocks.clear();
    keys.clear();
  }

  public Course add(Course course) {
    courses.put(course.id(), course);
    keys.put(course.uniqueKey(), course.id().value());
    return course;
  }

  public SchoolClass add(SchoolClass schoolClass) {
    classes.put(schoolClass.id(), schoolClass);
    keys.put(schoolClass.uniqueKey(), schoolClass.id().value());
    return schoolClass;
  }

  public Subject add(Subject subject) {
    subjects.put(subject.id(), subject);
    keys.put(subject.uniqueKey(), subject.id().value());
    return subject;
  }

  public SubjectOffering add(SubjectOffering offering) {
    offerings.put(offering.id(), offering);
    return offering;
  }

  public Teacher add(Teacher teacher) {
    teachers.put(teacher.id(), teacher);
    return teacher;
  }

  public Optional<SubjectOffering> offering(SubjectOfferingId id) {
    return Optional.ofNullable(offerings.get(id));
  }

  public TimeSlot add(TimeSlot timeSlot) {
    timeSlots.put(timeSlot.id(), timeSlot);
    keys.put(timeSlot.uniqueKey(), timeSlot.id().value());
    return timeSlot;
  }

  public void useInTimetable(TimeSlotId id) {
    timeSlots.computeIfPresent(id, (key, slot) -> slot.markedInTimetable());
  }

  @Override
  public List<AcademicTerm> findAcademicTerms() {
    return List.copyOf(terms.values());
  }

  @Override
  public List<Course> findCourses() {
    return List.copyOf(courses.values());
  }

  @Override
  public List<Subject> findSubjects() {
    return List.copyOf(subjects.values());
  }

  @Override
  public List<TimeSlot> findAllTimeSlots() {
    return List.copyOf(timeSlots.values());
  }

  @Override
  public List<CalendarEvent> findCalendarEvents() {
    return List.copyOf(events.values());
  }

  @Override
  public List<SchoolClass> findAllClasses() {
    return List.copyOf(classes.values());
  }

  @Override
  public List<SubjectOffering> findAllOfferings() {
    return List.copyOf(offerings.values());
  }

  @Override
  public List<TeachingSchedule> findAllLessons() {
    return List.copyOf(lessons.values());
  }

  @Override
  public List<Teacher> findAllTeachers() {
    return List.copyOf(teachers.values());
  }

  public AcademicTerm add(AcademicTerm term) {
    terms.put(term.id(), term);
    return term;
  }

  public CalendarEvent add(CalendarEvent event) {
    events.put(event.id(), event);
    return event;
  }

  public TeachingSchedule add(TeachingSchedule lesson) {
    lessons.put(lesson.id(), lesson);
    return lesson;
  }

  public Optional<TeachingSchedule> lesson(TeachingScheduleId id) {
    return Optional.ofNullable(lessons.get(id));
  }

  public void add(GridLock lock) {
    gridLocks.put(lock.id(), lock);
  }

  public Optional<GridLock> gridLock(String id) {
    return Optional.ofNullable(gridLocks.get(id));
  }

  public Optional<Teacher> teacher(UserId id) {
    return Optional.ofNullable(teachers.get(id));
  }

  public Map<TimeSlotId, TimeSlot> timeSlots() {
    return Map.copyOf(timeSlots);
  }

  public Optional<AcademicTerm> academicTerm(AcademicTermId id) {
    return Optional.ofNullable(terms.get(id));
  }

  public Optional<CalendarEvent> calendarEvent(CalendarEventId id) {
    return Optional.ofNullable(events.get(id));
  }

  public Optional<Course> course(CourseId id) {
    return Optional.ofNullable(courses.get(id));
  }

  public Optional<SchoolClass> schoolClass(ClassId id) {
    return Optional.ofNullable(classes.get(id));
  }

  public Optional<Subject> subject(SubjectId id) {
    return Optional.ofNullable(subjects.get(id));
  }

  public void putKey(UniqueKey key, String ownerId) {
    keys.put(key, ownerId);
  }

  public Map<UniqueKey, String> keys() {
    return Map.copyOf(keys);
  }

  @Override
  public CourseId newCourseId() {
    return new CourseId("course-" + ids.incrementAndGet());
  }

  @Override
  public ClassId newClassId() {
    return new ClassId("class-" + ids.incrementAndGet());
  }

  @Override
  public SubjectId newSubjectId() {
    return new SubjectId("subject-" + ids.incrementAndGet());
  }

  @Override
  public TimeSlotId newTimeSlotId() {
    return new TimeSlotId("slot-" + ids.incrementAndGet());
  }

  @Override
  public CalendarEventId newCalendarEventId() {
    return new CalendarEventId("event-" + ids.incrementAndGet());
  }

  @Override
  public TeachingScheduleId newTeachingScheduleId() {
    return new TeachingScheduleId("lesson-" + ids.incrementAndGet());
  }

  @Override
  public Optional<Teacher> findTeacher(UserId id) {
    return Optional.ofNullable(teachers.get(id));
  }

  @Override
  public List<TeachingSchedule> activeLessonsOf(UserId teacherId) {
    return lessons.values().stream()
        .filter(TeachingSchedule::active)
        .filter(l -> l.teacherId().equals(teacherId))
        .toList();
  }

  @Override
  public List<TeachingSchedule> activeLessonsOn(DayOfWeek weekday) {
    return lessons.values().stream()
        .filter(TeachingSchedule::active)
        .filter(l -> l.weekday() == weekday)
        .toList();
  }

  @Override
  public List<CalendarEvent> findCalendarEventsOverlapping(LocalDate from, LocalDate to) {
    return events.values().stream().filter(e -> e.overlaps(from, to)).toList();
  }

  @Override
  public Map<SubjectOfferingId, SubjectOffering> findOfferings(
      Collection<SubjectOfferingId> wanted) {
    Map<SubjectOfferingId, SubjectOffering> found = new HashMap<>();
    wanted.forEach(id -> Optional.ofNullable(offerings.get(id)).ifPresent(o -> found.put(id, o)));
    return found;
  }

  @Override
  public Map<ClassId, SchoolClass> findClasses(Collection<ClassId> wanted) {
    Map<ClassId, SchoolClass> found = new HashMap<>();
    wanted.forEach(id -> Optional.ofNullable(classes.get(id)).ifPresent(c -> found.put(id, c)));
    return found;
  }

  @Override
  public Optional<Course> findCourse(CourseId id) {
    return course(id);
  }

  @Override
  public List<TeachingSchedule> activeLessonsOfClass(ClassId classId) {
    return lessons.values().stream()
        .filter(TeachingSchedule::active)
        .filter(lesson -> lesson.classId().equals(classId))
        .toList();
  }

  @Override
  public Optional<TeachingSchedule> findTeachingSchedule(TeachingScheduleId id) {
    return lesson(id);
  }

  @Override
  public Optional<Subject> findSubject(SubjectId id) {
    return subject(id);
  }

  @Override
  public Map<TimeSlotId, TimeSlot> findTimeSlots(Collection<TimeSlotId> wanted) {
    Map<TimeSlotId, TimeSlot> found = new HashMap<>();
    wanted.forEach(id -> Optional.ofNullable(timeSlots.get(id)).ifPresent(t -> found.put(id, t)));
    return found;
  }

  @Override
  public List<TimeSlot> findActiveTimeSlots() {
    return timeSlots.values().stream().filter(TimeSlot::active).toList();
  }

  @Override
  public boolean exists(RecordKind kind, String id) {
    return switch (kind) {
      case COURSE -> courses.containsKey(new CourseId(id));
      case SCHOOL_CLASS -> classes.containsKey(new ClassId(id));
      case SUBJECT -> subjects.containsKey(new SubjectId(id));
      case SUBJECT_OFFERING -> offerings.containsKey(new SubjectOfferingId(id));
      case TIME_SLOT -> timeSlots.containsKey(new TimeSlotId(id));
      case TEACHING_SCHEDULE -> lessons.containsKey(new TeachingScheduleId(id));
    };
  }

  @Override
  public <T> T inTransaction(Function<AcademicTransaction, T> work) {
    lock.lock();
    try {
      Tx tx = new Tx();
      T result = work.apply(tx);
      for (UniqueKey key : tx.createdKeys.keySet()) {
        if (keys.containsKey(key) && !tx.deletedKeys.contains(key)) {
          throw new DomainException(ProblemCode.DUPLICATE_RESOURCE, "test: key exists");
        }
      }
      for (String id : tx.insertedIds) {
        if (offerings.containsKey(new SubjectOfferingId(id))
            || terms.containsKey(new AcademicTermId(id))) {
          throw new DomainException(ProblemCode.DUPLICATE_RESOURCE, "test: document exists");
        }
      }
      tx.writes.forEach(Runnable::run);
      return result;
    } finally {
      lock.unlock();
    }
  }

  private final class Tx implements AcademicTransaction {

    private final List<Runnable> writes = new ArrayList<>();
    private final Map<UniqueKey, String> createdKeys = new HashMap<>();
    private final List<UniqueKey> deletedKeys = new ArrayList<>();
    private final List<String> insertedIds = new ArrayList<>();

    @Override
    public Optional<Course> course(CourseId id) {
      return read(() -> courses.get(id));
    }

    @Override
    public Optional<SchoolClass> schoolClass(ClassId id) {
      return read(() -> classes.get(id));
    }

    @Override
    public Optional<Subject> subject(SubjectId id) {
      return read(() -> subjects.get(id));
    }

    @Override
    public Optional<SubjectOffering> offering(SubjectOfferingId id) {
      return read(() -> offerings.get(id));
    }

    @Override
    public Optional<TimeSlot> timeSlot(TimeSlotId id) {
      return read(() -> timeSlots.get(id));
    }

    @Override
    public Optional<AcademicTerm> academicTerm(AcademicTermId id) {
      return read(() -> terms.get(id));
    }

    @Override
    public List<AcademicTerm> academicTerms(Collection<AcademicTermId> wanted) {
      requireNoWrites();
      return wanted.stream().map(terms::get).filter(Objects::nonNull).toList();
    }

    @Override
    public Optional<CalendarEvent> calendarEvent(CalendarEventId id) {
      return read(() -> events.get(id));
    }

    @Override
    public List<CalendarEvent> calendarEventsOverlapping(LocalDate from, LocalDate to) {
      requireNoWrites();
      return events.values().stream().filter(e -> e.overlaps(from, to)).toList();
    }

    @Override
    public Optional<TeachingSchedule> teachingSchedule(TeachingScheduleId id) {
      return read(() -> lessons.get(id));
    }

    @Override
    public List<TeachingSchedule> teachingSchedules(Collection<TeachingScheduleId> wanted) {
      requireNoWrites();
      return wanted.stream().map(lessons::get).filter(Objects::nonNull).toList();
    }

    @Override
    public GridLock gridLock(String id) {
      requireNoWrites();
      return gridLocks.getOrDefault(id, GridLock.empty(id));
    }

    @Override
    public Optional<Teacher> teacher(UserId id) {
      return read(() -> teachers.get(id));
    }

    @Override
    public List<SubjectOffering> offeringsOfClass(ClassId classId) {
      requireNoWrites();
      return offerings.values().stream().filter(o -> o.classId().equals(classId)).toList();
    }

    @Override
    public List<SubjectOffering> offeringsOfSubject(SubjectId subjectId) {
      requireNoWrites();
      return offerings.values().stream().filter(o -> o.subjectId().equals(subjectId)).toList();
    }

    @Override
    public List<SchoolClass> classesOf(CourseId courseId) {
      requireNoWrites();
      return classes.values().stream().filter(c -> c.courseId().equals(courseId)).toList();
    }

    @Override
    public Optional<String> uniqueKeyOwner(UniqueKey key) {
      return read(() -> keys.get(key));
    }

    @Override
    public void save(Course course) {
      writes.add(() -> courses.put(course.id(), course));
    }

    @Override
    public void add(MaintenanceTask task) {
      writes.add(() -> tasks.add(task));
    }

    @Override
    public void save(SchoolClass schoolClass) {
      writes.add(() -> classes.put(schoolClass.id(), schoolClass));
    }

    @Override
    public void save(Subject subject) {
      writes.add(() -> subjects.put(subject.id(), subject));
    }

    @Override
    public void copyCourseName(ClassId classId, String courseName) {
      writes.add(
          () -> {
            SchoolClass c = classes.get(classId);
            classes.put(
                classId,
                new SchoolClass(
                    c.id(), c.courseId(), courseName, c.name(), c.year(), c.semester(), c.audit()));
          });
    }

    @Override
    public void copyClassName(SubjectOfferingId offeringId, String className) {
      writes.add(
          () -> {
            SubjectOffering o = offerings.get(offeringId);
            offerings.put(
                offeringId,
                new SubjectOffering(
                    o.id(),
                    o.classId(),
                    o.subjectId(),
                    o.courseId(),
                    className,
                    o.subjectName(),
                    o.audit()));
          });
    }

    @Override
    public void copySubjectName(SubjectOfferingId offeringId, String subjectName) {
      writes.add(
          () -> {
            SubjectOffering o = offerings.get(offeringId);
            offerings.put(
                offeringId,
                new SubjectOffering(
                    o.id(),
                    o.classId(),
                    o.subjectId(),
                    o.courseId(),
                    o.className(),
                    subjectName,
                    o.audit()));
          });
    }

    @Override
    public void save(TimeSlot timeSlot) {
      writes.add(() -> timeSlots.put(timeSlot.id(), timeSlot));
    }

    @Override
    public void save(AcademicTerm term) {
      writes.add(() -> terms.put(term.id(), term));
    }

    @Override
    public void save(CalendarEvent event) {
      writes.add(() -> events.put(event.id(), event));
    }

    @Override
    public void save(TeachingSchedule lesson) {
      writes.add(() -> lessons.put(lesson.id(), lesson));
    }

    @Override
    public void save(GridLock lock) {
      writes.add(() -> gridLocks.put(lock.id(), lock));
    }

    @Override
    public void saveLessonCount(Teacher teacher) {
      writes.add(() -> teachers.put(teacher.id(), teacher));
    }

    @Override
    public void insert(AcademicTerm term) {
      insertedIds.add(term.id().value());
      writes.add(() -> terms.put(term.id(), term));
    }

    @Override
    public void save(SubjectOffering offering) {
      writes.add(() -> offerings.put(offering.id(), offering));
    }

    @Override
    public void insert(SubjectOffering offering) {
      insertedIds.add(offering.id().value());
      writes.add(() -> offerings.put(offering.id(), offering));
    }

    @Override
    public void createUniqueKey(UniqueKey key, String ownerId) {
      createdKeys.put(key, ownerId);
      writes.add(() -> keys.put(key, ownerId));
    }

    @Override
    public void deleteUniqueKey(UniqueKey key) {
      deletedKeys.add(key);
      writes.add(() -> keys.remove(key));
    }

    private <V> Optional<V> read(java.util.function.Supplier<V> value) {
      requireNoWrites();
      return Optional.ofNullable(value.get());
    }

    private void requireNoWrites() {
      if (!writes.isEmpty()) {
        throw new IllegalStateException("Firestore transactions read before they write");
      }
    }
  }
}
