package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.EffectiveScheduleService;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.Eligibility;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.AvailabilityReleasePolicy;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictDetector;
import com.arturferreto.subdoc.substitution.domain.DatePolicy;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.ReviewReasonCode;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.ScheduleSide;
import com.arturferreto.subdoc.substitution.domain.SubstituteEligibility;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SwapShapePolicy;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class RequesterChecks {

  private final SubstitutionStore store;
  private final AcademicStore academic;
  private final DatePolicy datePolicy;
  private final EffectiveScheduleService schedule = new EffectiveScheduleService();

  RequesterChecks(SubstitutionStore store, AcademicStore academic, Clock clock) {
    this.store = store;
    this.academic = academic;
    this.datePolicy = new DatePolicy(clock);
  }

  record Requester(Teacher teacher, Set<TimeSlotId> received) {}

  Requester require(
      UserId requesterId,
      LocalDate date,
      SubjectOfferingId offeringId,
      List<TimeSlotId> slotIds,
      SubstitutionId self) {
    requireSchoolDayFromToday(date);
    Teacher requester = requireEligible(requesterId);
    return new Requester(
        requester, requireInSchedule(requesterId, date, offeringId, slotIds, self));
  }

  void requireSchoolDayFromToday(LocalDate date) {
    datePolicy.requireNotPast("substitution_date", date);
    if (!isSchoolDay(date)) {
      throw rule(ProblemCode.NON_SCHOOL_DAY, "substitution_date", "No lessons on this date");
    }
  }

  boolean isSchoolDay(LocalDate date) {
    return schedule.isSchoolDay(date, academic.findCalendarEventsOverlapping(date, date));
  }

  Teacher requireEligible(UserId requesterId) {
    return academic
        .findTeacher(requesterId)
        .filter(t -> Eligibility.canSubstitute(t.active(), t.role(), t.activeScheduleCount()))
        .orElseThrow(
            () ->
                rule(
                    ProblemCode.REQUESTER_NOT_ELIGIBLE,
                    "requester_id",
                    "The requester is inactive or has no timetable"));
  }

  Set<TimeSlotId> requireInSchedule(
      UserId requesterId,
      LocalDate date,
      SubjectOfferingId offeringId,
      List<TimeSlotId> slotIds,
      SubstitutionId self) {
    ScheduleLock lock =
        store.findLocks(List.of(ScheduleLock.forTeacher(requesterId, date))).getFirst();
    return requireInSchedule(requesterId, date, offeringId, slotIds, self, lock);
  }

  Set<TimeSlotId> requireInSchedule(
      UserId requesterId,
      LocalDate date,
      SubjectOfferingId offeringId,
      List<TimeSlotId> slotIds,
      SubstitutionId self,
      ScheduleLock requesterLock) {
    Set<TimeSlotId> regular =
        taught(
            lessonsOf(requesterId, date, offeringId).stream()
                .filter(lesson -> !AvailabilityReleasePolicy.released(lesson, requesterLock, self))
                .toList());
    Set<TimeSlotId> received = new HashSet<>();
    AvailabilityReleasePolicy.received(requesterLock, self).stream()
        .filter(entry -> entry.subjectOfferingId().equals(offeringId))
        .forEach(entry -> received.add(entry.timeSlotId()));
    received.removeAll(regular);
    Set<TimeSlotId> effective = new HashSet<>(regular);
    effective.addAll(received);
    if (effective.isEmpty() || !effective.containsAll(slotIds)) {
      throw rule(
          ProblemCode.LESSON_NOT_IN_REQUESTER_SCHEDULE,
          effective.isEmpty() ? "subject_offering_id" : "time_slot_ids",
          effective.isEmpty()
              ? "The offering is not a lesson of the requester on this date"
              : "A time slot, kept or new, is not a lesson of the requester on this date");
    }
    received.retainAll(slotIds);
    return received;
  }

  static void requireStillReceived(
      Set<TimeSlotId> received, Substitution s, ScheduleLock requesterLock) {
    for (TimeSlotSnapshot slot : s.timeSlots()) {
      if (received.contains(slot.timeSlotId())
          && AvailabilityReleasePolicy.received(requesterLock, s.id(), slot.range())
              .filter(entry -> entry.subjectOfferingId().equals(s.lesson().offeringId()))
              .isEmpty()) {
        throw rule(
            ProblemCode.LESSON_NOT_IN_REQUESTER_SCHEDULE,
            "time_slot_ids",
            "A lesson received in a swap is no longer the requester's");
      }
    }
  }

  private List<TeachingSchedule> lessonsOf(
      UserId teacherId, LocalDate date, SubjectOfferingId offeringId) {
    return lessonsOn(teacherId, date).stream()
        .filter(lesson -> lesson.subjectOfferingId().equals(offeringId))
        .toList();
  }

  private static Set<TimeSlotId> taught(List<TeachingSchedule> lessons) {
    Set<TimeSlotId> taught = new HashSet<>();
    lessons.forEach(lesson -> taught.add(lesson.timeSlotId()));
    return taught;
  }

  Teacher requireEligibleSubstitute(UserId substituteId, LocalDate date) {
    return requireEligibleSubstitute(substituteId, date, "substitute_teacher_id");
  }

  Teacher requireEligibleSubstitute(UserId substituteId, LocalDate date, String field) {
    return academic
        .findTeacher(substituteId)
        .filter(
            t ->
                SubstituteEligibility.canSubstitute(
                    t,
                    t.role() == Role.TEACHER ? List.of() : academic.activeLessonsOf(t.id()),
                    date))
        .orElseThrow(
            () ->
                rule(
                    ProblemCode.SUBSTITUTE_NOT_ELIGIBLE,
                    field,
                    "The substitute is inactive or, as an ADMIN, has no lesson in effect"));
  }

  record SwapSide(ClassSwap swap, Teacher teacher) {}

  SwapSide requireSwapSide(
      UserId teacherId,
      SubjectOfferingId offeringId,
      LocalDate swapDate,
      List<TimeSlotId> slotIds,
      LessonRef lesson,
      LocalDate date,
      List<TimeSlotSnapshot> slots) {
    requireSwapDate(swapDate);
    Teacher teacher = requireEligibleSubstitute(teacherId, date, "class_swap.swap_teacher_id");
    ClassSwap swap =
        new ClassSwap(
            new Person(teacher.id(), teacher.name()),
            activeLesson(offeringId),
            swapDate,
            activeTimeSlots(slotIds).stream().map(TimeSlotSnapshot::of).toList());
    List<FieldViolation> violations = swapRuleViolations(swap, lesson, date, slots);
    if (!violations.isEmpty()) {
      throw SwapShapePolicy.rejected(violations);
    }
    return new SwapSide(swap, teacher);
  }

  void requireSwapDate(LocalDate swapDate) {
    datePolicy.requireNotPast("class_swap.swap_date", swapDate);
    if (!isSchoolDay(swapDate)) {
      throw rule(ProblemCode.NON_SCHOOL_DAY, "class_swap.swap_date", "No lessons on the swap date");
    }
  }

  List<FieldViolation> swapRuleViolations(
      ClassSwap swap, LessonRef lesson, LocalDate date, List<TimeSlotSnapshot> slots) {
    List<FieldViolation> violations =
        new ArrayList<>(SwapShapePolicy.violations(lesson, date, slots, swap));
    UserId teacherId = swap.teacher().id();
    SubjectOfferingId offeringId = swap.lesson().offeringId();
    List<TeachingSchedule> lessons = lessonsOf(teacherId, swap.date(), offeringId);
    List<TimeSlotId> slotIds = swap.timeSlots().stream().map(TimeSlotSnapshot::timeSlotId).toList();
    if (lessons.isEmpty() || !taught(lessons).containsAll(slotIds)) {
      violations.add(
          new FieldViolation(
              lessons.isEmpty()
                  ? "class_swap.swap_subject_offering_id"
                  : "class_swap.swap_time_slot_ids",
              FieldErrorCode.SWAP_LESSON_NOT_IN_SCHEDULE,
              "The swap lesson is not in the swap teacher's timetable on the swap date"));
    }
    return violations;
  }

  static void requireRequesterStillEligible(Optional<Teacher> inTransaction) {
    if (inTransaction.isEmpty()
        || !Eligibility.canSubstitute(
            inTransaction.get().active(),
            inTransaction.get().role(),
            inTransaction.get().activeScheduleCount())) {
      throw rule(
          ProblemCode.REQUESTER_NOT_ELIGIBLE, "requester_id", "The requester is no longer active");
    }
  }

  static void requireSubstituteStillEligible(
      Optional<Teacher> inTransaction, List<TeachingSchedule> lessons, LocalDate date) {
    if (inTransaction.isEmpty()
        || !SubstituteEligibility.canSubstitute(inTransaction.get(), lessons, date)) {
      throw rule(
          ProblemCode.SUBSTITUTE_NOT_ELIGIBLE,
          "substitute_teacher_id",
          "The substitute is no longer active or eligible");
    }
  }

  List<TeachingSchedule> eligibilityLessons(Teacher teacher) {
    return teacher.role() == Role.TEACHER ? List.of() : academic.activeLessonsOf(teacher.id());
  }

  void requireNotRequester(Substitution proposed, UserId substituteId) {
    if (substituteId.equals(proposed.requester().id())) {
      throw conflictWithNames(
          new ConflictDetector()
              .substitute(
                  proposed,
                  substituteId,
                  ScheduleLock.forTeacher(substituteId, proposed.date()),
                  List.of()));
    }
  }

  List<TeachingSchedule> lessonsOn(UserId teacherId, LocalDate date) {
    return schedule
        .dayOf(
            date,
            academic.activeLessonsOf(teacherId),
            academic.findCalendarEventsOverlapping(date, date))
        .lessons();
  }

  Optional<LessonRef> lessonOf(SubjectOfferingId offeringId) {
    SubjectOffering offering = academic.findOfferings(List.of(offeringId)).get(offeringId);
    if (offering == null) {
      return Optional.empty();
    }
    SchoolClass schoolClass =
        academic.findClasses(List.of(offering.classId())).get(offering.classId());
    Optional<Course> course = academic.findCourse(offering.courseId());
    Optional<Subject> subject = academic.findSubject(offering.subjectId());
    if (schoolClass == null || course.isEmpty() || subject.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(LessonRef.of(offering, schoolClass, course.get(), subject.get()));
  }

  Optional<List<TimeSlot>> timeSlotsOf(List<TimeSlotId> ids) {
    Map<TimeSlotId, TimeSlot> found = academic.findTimeSlots(ids);
    return ids.stream().allMatch(found::containsKey)
        ? Optional.of(ids.stream().map(found::get).toList())
        : Optional.empty();
  }

  LessonRef activeLesson(SubjectOfferingId offeringId) {
    SubjectOffering offering = academic.findOfferings(List.of(offeringId)).get(offeringId);
    SchoolClass schoolClass =
        offering == null
            ? null
            : academic.findClasses(List.of(offering.classId())).get(offering.classId());
    Course course = offering == null ? null : academic.findCourse(offering.courseId()).orElse(null);
    Subject subject =
        offering == null ? null : academic.findSubject(offering.subjectId()).orElse(null);
    if (offering == null
        || schoolClass == null
        || course == null
        || subject == null
        || !offering.active()
        || !schoolClass.active()
        || !course.active()
        || !subject.active()) {
      throw inactiveReference();
    }
    return LessonRef.of(offering, schoolClass, course, subject);
  }

  List<TimeSlot> activeTimeSlots(List<TimeSlotId> ids) {
    Map<TimeSlotId, TimeSlot> found = academic.findTimeSlots(ids);
    List<TimeSlot> slots = ids.stream().map(found::get).toList();
    if (slots.stream().anyMatch(slot -> slot == null || !slot.active())) {
      throw inactiveReference();
    }
    return slots;
  }

  record ReviewProblem(ReviewReasonCode reason, ScheduleSide side) {}

  Optional<ReviewProblem> reviewProblemOf(Substitution s, Map<String, ScheduleLock> locks) {
    LocalDate today = datePolicy.today();
    if (!s.date().isBefore(today)) {
      Optional<ReviewReasonCode> main = mainProblemOf(s, locks);
      if (main.isPresent()) {
        return Optional.of(new ReviewProblem(main.get(), ScheduleSide.MAIN));
      }
    }
    ClassSwap swap = s.classSwap();
    if (swap == null || swap.date().isBefore(today)) {
      return Optional.empty();
    }
    return swapProblemOf(s, swap, locks).map(code -> new ReviewProblem(code, ScheduleSide.SWAP));
  }

  private Optional<ReviewReasonCode> swapProblemOf(
      Substitution s, ClassSwap swap, Map<String, ScheduleLock> locks) {
    SubjectOfferingId offeringId = swap.lesson().offeringId();
    List<TimeSlotId> slotIds = swap.timeSlots().stream().map(TimeSlotSnapshot::timeSlotId).toList();
    try {
      activeLesson(offeringId);
      activeTimeSlots(slotIds);
    } catch (DomainException e) {
      return Optional.of(ReviewReasonCode.INACTIVE_REFERENCE);
    }
    if (!isSchoolDay(swap.date())) {
      return Optional.of(ReviewReasonCode.NON_SCHOOL_DAY);
    }
    List<TeachingSchedule> lessons = lessonsOf(swap.teacher().id(), swap.date(), offeringId);
    if (lessons.isEmpty() || !taught(lessons).containsAll(slotIds)) {
      return Optional.of(ReviewReasonCode.SWAP_LESSON_NOT_IN_SCHEDULE);
    }
    UserId requester = s.requester().id();
    return new ConflictDetector()
            .swapSide(
                s,
                locks.get(ScheduleLock.teacherLockId(requester, swap.date())),
                locks.get(ScheduleLock.classLockId(s.lesson().classId(), swap.date())),
                lessonsOn(requester, swap.date()))
            .stream()
            .findFirst()
            .map(conflict -> ReviewReasonCode.valueOf(conflict.code().name()));
  }

  private Optional<ReviewReasonCode> mainProblemOf(
      Substitution s, Map<String, ScheduleLock> locks) {
    UserId requester = s.requester().id();
    List<TimeSlotId> slotIds = s.timeSlots().stream().map(TimeSlotSnapshot::timeSlotId).toList();
    try {
      activeLesson(s.lesson().offeringId());
      activeTimeSlots(slotIds);
      if (!isSchoolDay(s.date())) {
        return Optional.of(ReviewReasonCode.NON_SCHOOL_DAY);
      }
      requireInSchedule(
          requester,
          s.date(),
          s.lesson().offeringId(),
          slotIds,
          s.id(),
          locks.get(ScheduleLock.teacherLockId(requester, s.date())));
    } catch (DomainException e) {
      return Optional.of(ReviewReasonCode.valueOf(e.code().name()));
    }
    ConflictDetector detector = new ConflictDetector();
    List<Conflict> conflicts =
        new ArrayList<>(
            detector.requesterAndClass(
                s,
                locks.get(ScheduleLock.teacherLockId(requester, s.date())),
                locks.get(ScheduleLock.classLockId(s.lesson().classId(), s.date()))));
    if (s.substitute() != null) {
      UserId substitute = s.substitute().id();
      conflicts.addAll(
          detector.substitute(
              s,
              substitute,
              locks.get(ScheduleLock.teacherLockId(substitute, s.date())),
              lessonsOn(substitute, s.date())));
    }
    return conflicts.stream()
        .findFirst()
        .map(conflict -> ReviewReasonCode.valueOf(conflict.code().name()));
  }

  ScheduleConflictException conflictWithNames(List<Conflict> conflicts) {
    return new ScheduleConflictException(conflicts, ConflictNames.of(conflicts, store, academic));
  }

  private static DomainException rule(ProblemCode code, String field, String message) {
    return new DomainException(
        code,
        message,
        List.of(new FieldViolation(field, FieldErrorCode.valueOf(code.name()), message)));
  }

  private static DomainException inactiveReference() {
    return new DomainException(
        ProblemCode.INACTIVE_REFERENCE, "The lesson references an inactive record");
  }
}
