package com.arturferreto.subdoc.academic.adapter.firestore;

import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.await;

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
import com.arturferreto.subdoc.identity.adapter.firestore.UserDocuments;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.adapter.firestore.MaintenanceTaskDocuments;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.platform.firebase.FirestoreCalls;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.SetOptions;
import com.google.cloud.firestore.Transaction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.stereotype.Component;

@Component
class FirestoreAcademicStore implements AcademicStore {

  static final String COURSES = "courses";
  static final String CLASSES = "classes";
  static final String SUBJECTS = "subjects";
  static final String OFFERINGS = "subject_offerings";
  static final String TIME_SLOTS = "time_slots";
  static final String TERMS = "academic_terms";
  static final String EVENTS = "calendar_events";
  static final String SCHEDULES = "teaching_schedules";
  static final String GRID_LOCKS = "grid_locks";
  static final String UNIQUE_KEYS = "unique_keys";

  private final Firestore firestore;

  FirestoreAcademicStore(Firestore firestore) {
    this.firestore = firestore;
  }

  @Override
  public CourseId newCourseId() {
    return new CourseId(firestore.collection(COURSES).document().getId());
  }

  @Override
  public ClassId newClassId() {
    return new ClassId(firestore.collection(CLASSES).document().getId());
  }

  @Override
  public SubjectId newSubjectId() {
    return new SubjectId(firestore.collection(SUBJECTS).document().getId());
  }

  @Override
  public TimeSlotId newTimeSlotId() {
    return new TimeSlotId(firestore.collection(TIME_SLOTS).document().getId());
  }

  @Override
  public CalendarEventId newCalendarEventId() {
    return new CalendarEventId(firestore.collection(EVENTS).document().getId());
  }

  @Override
  public TeachingScheduleId newTeachingScheduleId() {
    return new TeachingScheduleId(firestore.collection(SCHEDULES).document().getId());
  }

  @Override
  public Optional<Teacher> findTeacher(UserId id) {
    return Optional.of(await(document(UserDocuments.COLLECTION, id.value()).get()))
        .filter(DocumentSnapshot::exists)
        .map(doc -> teacherOf(id, doc));
  }

  @Override
  public List<TeachingSchedule> activeLessonsOf(UserId teacherId) {
    return await(
            firestore
                .collection(SCHEDULES)
                .whereEqualTo("teacher_id", teacherId.value())
                .whereEqualTo("is_active", true)
                .get())
        .getDocuments()
        .stream()
        .map(AcademicMapping::teachingSchedule)
        .toList();
  }

  @Override
  public List<TeachingSchedule> activeLessonsOn(DayOfWeek weekday) {
    return await(
            firestore
                .collection(SCHEDULES)
                .whereEqualTo("weekday", weekday.name())
                .whereEqualTo("is_active", true)
                .get())
        .getDocuments()
        .stream()
        .map(AcademicMapping::teachingSchedule)
        .toList();
  }

  @Override
  public List<CalendarEvent> findCalendarEventsOverlapping(LocalDate from, LocalDate to) {
    return await(eventsAround(from, to).get()).getDocuments().stream()
        .map(AcademicMapping::calendarEvent)
        .filter(event -> event.overlaps(from, to))
        .toList();
  }

  @Override
  public Map<SubjectOfferingId, SubjectOffering> findOfferings(Collection<SubjectOfferingId> ids) {
    Map<SubjectOfferingId, SubjectOffering> found = new LinkedHashMap<>();
    getAll(OFFERINGS, ids.stream().map(SubjectOfferingId::value).toList())
        .forEach(
            doc -> found.put(new SubjectOfferingId(doc.getId()), AcademicMapping.offering(doc)));
    return found;
  }

  @Override
  public Map<ClassId, SchoolClass> findClasses(Collection<ClassId> ids) {
    Map<ClassId, SchoolClass> found = new LinkedHashMap<>();
    getAll(CLASSES, ids.stream().map(ClassId::value).toList())
        .forEach(doc -> found.put(new ClassId(doc.getId()), AcademicMapping.schoolClass(doc)));
    return found;
  }

  @Override
  public List<AcademicTerm> findAcademicTerms() {
    return await(firestore.collection(TERMS).get()).getDocuments().stream()
        .map(AcademicMapping::academicTerm)
        .toList();
  }

  @Override
  public List<Course> findCourses() {
    return all(COURSES, AcademicMapping::course);
  }

  @Override
  public List<Subject> findSubjects() {
    return all(SUBJECTS, AcademicMapping::subject);
  }

  @Override
  public List<TimeSlot> findAllTimeSlots() {
    return all(TIME_SLOTS, AcademicMapping::timeSlot);
  }

  @Override
  public List<CalendarEvent> findCalendarEvents() {
    return all(EVENTS, AcademicMapping::calendarEvent);
  }

  @Override
  public List<SchoolClass> findAllClasses() {
    return all(CLASSES, AcademicMapping::schoolClass);
  }

  @Override
  public List<SubjectOffering> findAllOfferings() {
    return all(OFFERINGS, AcademicMapping::offering);
  }

  @Override
  public List<TeachingSchedule> findAllLessons() {
    return all(SCHEDULES, AcademicMapping::teachingSchedule);
  }

  @Override
  public List<Teacher> findAllTeachers() {
    return all(UserDocuments.COLLECTION, doc -> teacherOf(new UserId(doc.getId()), doc));
  }

  private <T> List<T> all(String collection, Function<DocumentSnapshot, T> mapping) {
    return await(firestore.collection(collection).get()).getDocuments().stream()
        .map(mapping)
        .toList();
  }

  @Override
  public Optional<Course> findCourse(CourseId id) {
    return Optional.of(await(document(COURSES, id.value()).get()))
        .filter(DocumentSnapshot::exists)
        .map(AcademicMapping::course);
  }

  @Override
  public List<TeachingSchedule> activeLessonsOfClass(ClassId classId) {
    return await(
            firestore
                .collection(SCHEDULES)
                .whereEqualTo("class_id", classId.value())
                .whereEqualTo("is_active", true)
                .get())
        .getDocuments()
        .stream()
        .map(AcademicMapping::teachingSchedule)
        .toList();
  }

  @Override
  public Optional<TeachingSchedule> findTeachingSchedule(TeachingScheduleId id) {
    return Optional.of(await(document(SCHEDULES, id.value()).get()))
        .filter(DocumentSnapshot::exists)
        .map(AcademicMapping::teachingSchedule);
  }

  @Override
  public Optional<Subject> findSubject(SubjectId id) {
    return Optional.of(await(document(SUBJECTS, id.value()).get()))
        .filter(DocumentSnapshot::exists)
        .map(AcademicMapping::subject);
  }

  @Override
  public Map<TimeSlotId, TimeSlot> findTimeSlots(Collection<TimeSlotId> ids) {
    Map<TimeSlotId, TimeSlot> found = new LinkedHashMap<>();
    getAll(TIME_SLOTS, ids.stream().map(TimeSlotId::value).toList())
        .forEach(doc -> found.put(new TimeSlotId(doc.getId()), AcademicMapping.timeSlot(doc)));
    return found;
  }

  @Override
  public List<TimeSlot> findActiveTimeSlots() {
    return await(firestore.collection(TIME_SLOTS).whereEqualTo("is_active", true).get())
        .getDocuments()
        .stream()
        .map(AcademicMapping::timeSlot)
        .toList();
  }

  @Override
  public boolean exists(RecordKind kind, String id) {
    return await(firestore.collection(collection(kind)).document(id).get()).exists();
  }

  @Override
  public <T> T inTransaction(Function<AcademicTransaction, T> work) {
    try {
      return await(firestore.runTransaction(tx -> work.apply(new FirestoreTransaction(tx))));
    } catch (RuntimeException e) {
      if (FirestoreCalls.alreadyExists(e)) {
        throw new DomainException(
            ProblemCode.DUPLICATE_RESOURCE, "Another record already has this key");
      }
      throw e;
    }
  }

  private List<DocumentSnapshot> getAll(String collection, List<String> ids) {
    if (ids.isEmpty()) {
      return List.of();
    }
    DocumentReference[] refs =
        ids.stream().map(id -> document(collection, id)).toArray(DocumentReference[]::new);
    return await(firestore.getAll(refs)).stream().filter(DocumentSnapshot::exists).toList();
  }

  private Query eventsAround(LocalDate from, LocalDate to) {
    return firestore
        .collection(EVENTS)
        .whereGreaterThanOrEqualTo(
            "start_date", CalendarEvent.earliestStartOverlapping(from).toString())
        .whereLessThanOrEqualTo("start_date", to.toString());
  }

  private static Teacher teacherOf(UserId id, DocumentSnapshot doc) {
    Long count = doc.getLong(UserDocuments.ACTIVE_SCHEDULE_COUNT);
    return new Teacher(
        id,
        doc.getString(UserDocuments.NAME),
        Role.valueOf(doc.getString(UserDocuments.ROLE)),
        Boolean.TRUE.equals(doc.getBoolean(UserDocuments.IS_ACTIVE)),
        count == null ? 0 : count);
  }

  static String collection(RecordKind kind) {
    return switch (kind) {
      case COURSE -> COURSES;
      case SCHOOL_CLASS -> CLASSES;
      case SUBJECT -> SUBJECTS;
      case SUBJECT_OFFERING -> OFFERINGS;
      case TIME_SLOT -> TIME_SLOTS;
      case TEACHING_SCHEDULE -> SCHEDULES;
    };
  }

  static String uniqueKeyId(UniqueKey key) {
    try {
      byte[] hash =
          MessageDigest.getInstance("SHA-256").digest(key.value().getBytes(StandardCharsets.UTF_8));
      return key.kind() + "__" + HexFormat.of().formatHex(hash);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is always available", e);
    }
  }

  private final class FirestoreTransaction implements AcademicTransaction {

    private final Transaction tx;

    FirestoreTransaction(Transaction tx) {
      this.tx = tx;
    }

    @Override
    public Optional<Course> course(CourseId id) {
      return read(COURSES, id.value()).map(AcademicMapping::course);
    }

    @Override
    public Optional<SchoolClass> schoolClass(ClassId id) {
      return read(CLASSES, id.value()).map(AcademicMapping::schoolClass);
    }

    @Override
    public Optional<Subject> subject(SubjectId id) {
      return read(SUBJECTS, id.value()).map(AcademicMapping::subject);
    }

    @Override
    public Optional<SubjectOffering> offering(SubjectOfferingId id) {
      return read(OFFERINGS, id.value()).map(AcademicMapping::offering);
    }

    @Override
    public Optional<TimeSlot> timeSlot(TimeSlotId id) {
      return read(TIME_SLOTS, id.value()).map(AcademicMapping::timeSlot);
    }

    @Override
    public Optional<AcademicTerm> academicTerm(AcademicTermId id) {
      return read(TERMS, id.value()).map(AcademicMapping::academicTerm);
    }

    @Override
    public List<AcademicTerm> academicTerms(Collection<AcademicTermId> ids) {
      DocumentReference[] refs =
          ids.stream().map(id -> document(TERMS, id.value())).toArray(DocumentReference[]::new);
      return await(tx.getAll(refs)).stream()
          .filter(DocumentSnapshot::exists)
          .map(AcademicMapping::academicTerm)
          .toList();
    }

    @Override
    public Optional<CalendarEvent> calendarEvent(CalendarEventId id) {
      return read(EVENTS, id.value()).map(AcademicMapping::calendarEvent);
    }

    @Override
    public List<CalendarEvent> calendarEventsOverlapping(LocalDate from, LocalDate to) {
      return await(tx.get(eventsAround(from, to))).getDocuments().stream()
          .map(AcademicMapping::calendarEvent)
          .filter(event -> event.overlaps(from, to))
          .toList();
    }

    @Override
    public Optional<Teacher> teacher(UserId id) {
      return read(UserDocuments.COLLECTION, id.value()).map(doc -> teacherOf(id, doc));
    }

    @Override
    public Optional<TeachingSchedule> teachingSchedule(TeachingScheduleId id) {
      return read(SCHEDULES, id.value()).map(AcademicMapping::teachingSchedule);
    }

    @Override
    public List<TeachingSchedule> teachingSchedules(Collection<TeachingScheduleId> ids) {
      if (ids.isEmpty()) {
        return List.of();
      }
      DocumentReference[] refs =
          ids.stream().map(id -> document(SCHEDULES, id.value())).toArray(DocumentReference[]::new);
      return await(tx.getAll(refs)).stream()
          .filter(DocumentSnapshot::exists)
          .map(AcademicMapping::teachingSchedule)
          .toList();
    }

    @Override
    public GridLock gridLock(String id) {
      return read(GRID_LOCKS, id)
          .map(AcademicMapping::gridLock)
          .orElseGet(() -> GridLock.empty(id));
    }

    @Override
    public List<SubjectOffering> offeringsOfClass(ClassId classId) {
      return query(OFFERINGS, "class_id", classId.value()).stream()
          .map(AcademicMapping::offering)
          .toList();
    }

    @Override
    public List<SubjectOffering> offeringsOfSubject(SubjectId subjectId) {
      return query(OFFERINGS, "subject_id", subjectId.value()).stream()
          .map(AcademicMapping::offering)
          .toList();
    }

    @Override
    public List<SchoolClass> classesOf(CourseId courseId) {
      return query(CLASSES, "course_id", courseId.value()).stream()
          .map(AcademicMapping::schoolClass)
          .toList();
    }

    @Override
    public Optional<String> uniqueKeyOwner(UniqueKey key) {
      return Optional.of(await(tx.get(uniqueKey(key))))
          .filter(DocumentSnapshot::exists)
          .map(doc -> doc.getString("owner_id"));
    }

    @Override
    public void save(Course course) {
      tx.set(document(COURSES, course.id().value()), AcademicMapping.fields(course));
    }

    @Override
    public void add(MaintenanceTask task) {
      tx.set(
          document(MaintenanceTaskDocuments.MAINTENANCE_TASKS, task.id()),
          MaintenanceTaskDocuments.fields(task));
    }

    @Override
    public void save(SchoolClass schoolClass) {
      tx.set(document(CLASSES, schoolClass.id().value()), AcademicMapping.fields(schoolClass));
    }

    @Override
    public void save(Subject subject) {
      tx.set(document(SUBJECTS, subject.id().value()), AcademicMapping.fields(subject));
    }

    @Override
    public void copyCourseName(ClassId classId, String courseName) {
      tx.update(document(CLASSES, classId.value()), "course_name", courseName);
    }

    @Override
    public void copyClassName(SubjectOfferingId offeringId, String className) {
      tx.update(document(OFFERINGS, offeringId.value()), "class_name", className);
    }

    @Override
    public void copySubjectName(SubjectOfferingId offeringId, String subjectName) {
      tx.update(document(OFFERINGS, offeringId.value()), "subject_name", subjectName);
    }

    @Override
    public void save(SubjectOffering offering) {
      tx.set(document(OFFERINGS, offering.id().value()), AcademicMapping.fields(offering));
    }

    @Override
    public void save(TimeSlot timeSlot) {
      tx.set(document(TIME_SLOTS, timeSlot.id().value()), AcademicMapping.fields(timeSlot));
    }

    @Override
    public void save(AcademicTerm term) {
      tx.set(document(TERMS, term.id().value()), AcademicMapping.fields(term));
    }

    @Override
    public void save(CalendarEvent event) {
      tx.set(document(EVENTS, event.id().value()), AcademicMapping.fields(event));
    }

    @Override
    public void save(TeachingSchedule lesson) {
      tx.set(document(SCHEDULES, lesson.id().value()), AcademicMapping.fields(lesson));
    }

    @Override
    public void save(GridLock lock) {
      tx.set(document(GRID_LOCKS, lock.id()), AcademicMapping.fields(lock));
    }

    @Override
    public void saveLessonCount(Teacher teacher) {
      tx.update(
          document(UserDocuments.COLLECTION, teacher.id().value()),
          UserDocuments.ACTIVE_SCHEDULE_COUNT,
          teacher.activeScheduleCount());
      tx.set(
          document(UserDocuments.DIRECTORY, teacher.id().value()),
          Map.of(
              UserDocuments.HAS_SCHEDULE,
              teacher.hasSchedule(),
              UserDocuments.CAN_SUBSTITUTE,
              teacher.canSubstitute()),
          SetOptions.merge());
    }

    @Override
    public void insert(AcademicTerm term) {
      tx.create(document(TERMS, term.id().value()), AcademicMapping.fields(term));
    }

    @Override
    public void insert(SubjectOffering offering) {
      tx.create(document(OFFERINGS, offering.id().value()), AcademicMapping.fields(offering));
    }

    @Override
    public void createUniqueKey(UniqueKey key, String ownerId) {
      tx.create(
          uniqueKey(key), Map.of("kind", key.kind(), "value", key.value(), "owner_id", ownerId));
    }

    @Override
    public void deleteUniqueKey(UniqueKey key) {
      tx.delete(uniqueKey(key));
    }

    private List<QueryDocumentSnapshot> query(String collection, String field, String value) {
      return await(tx.get(firestore.collection(collection).whereEqualTo(field, value)))
          .getDocuments();
    }

    private Optional<DocumentSnapshot> read(String collection, String id) {
      return Optional.of(await(tx.get(document(collection, id)))).filter(DocumentSnapshot::exists);
    }
  }

  private DocumentReference document(String collection, String id) {
    return firestore.collection(collection).document(id);
  }

  private DocumentReference uniqueKey(UniqueKey key) {
    return document(UNIQUE_KEYS, uniqueKeyId(key));
  }
}
