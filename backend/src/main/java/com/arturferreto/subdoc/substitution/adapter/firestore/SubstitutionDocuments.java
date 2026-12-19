package com.arturferreto.subdoc.substitution.adapter.firestore;

import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.instant;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.timestamp;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.Shift;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction.IdempotencyKey;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction.LeaveKey;
import com.arturferreto.subdoc.substitution.domain.Cancellation;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.Confirmation;
import com.arturferreto.subdoc.substitution.domain.DependentRef;
import com.arturferreto.subdoc.substitution.domain.Justification;
import com.arturferreto.subdoc.substitution.domain.LeaveLessonDrop;
import com.arturferreto.subdoc.substitution.domain.LeaveRef;
import com.arturferreto.subdoc.substitution.domain.LessonDrop;
import com.arturferreto.subdoc.substitution.domain.LessonProblem;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.LockEntry;
import com.arturferreto.subdoc.substitution.domain.LockRole;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Release;
import com.arturferreto.subdoc.substitution.domain.Reopening;
import com.arturferreto.subdoc.substitution.domain.Review;
import com.arturferreto.subdoc.substitution.domain.ReviewReasonCode;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.ScheduleSide;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import com.google.cloud.firestore.DocumentSnapshot;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class SubstitutionDocuments {

  static final String SUBSTITUTIONS = "substitutions";
  static final String PRIVATE = "private";
  static final String DETAILS = "details";
  static final String EVENTS = "events";
  static final String RELEASES = "releases";

  static final String REQUESTER_DEACTIVATED = "REQUESTER_DEACTIVATED";

  static final String LOCKS = "schedule_locks";
  static final String IDEMPOTENCY_KEYS = "idempotency_keys";

  private SubstitutionDocuments() {}

  static Map<String, Object> fields(Substitution s, ZoneId zone) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("requester_id", s.requester().id().value());
    doc.put("requester_name", s.requester().name());
    doc.put("substitute_teacher_id", s.substitute() == null ? null : s.substitute().id().value());
    doc.put("substitute_teacher_name", s.substitute() == null ? null : s.substitute().name());
    doc.put("created_by_id", s.createdBy().id().value());
    doc.put("created_by_name", s.createdBy().name());
    doc.put("updated_by_id", s.updatedById().value());
    LessonRef lesson = s.lesson();
    doc.put("subject_offering_id", lesson.offeringId().value());
    doc.put("course_id", lesson.courseId().value());
    doc.put("course_name", lesson.courseName());
    doc.put("course_acronym", lesson.courseAcronym());
    doc.put("class_id", lesson.classId().value());
    doc.put("class_name", lesson.className());
    doc.put("class_year", lesson.classYear());
    doc.put("class_semester", lesson.classSemester());
    doc.put("subject_id", lesson.subjectId().value());
    doc.put("subject_name", lesson.subjectName());
    doc.put("substitution_date", s.date().toString());
    doc.put("time_slots", s.timeSlots().stream().map(SubstitutionDocuments::slot).toList());
    doc.put("time_slot_ids", s.timeSlots().stream().map(t -> t.timeSlotId().value()).toList());
    doc.put("start_time", s.range().start().toString());
    doc.put("end_time", s.range().end().toString());
    doc.put("substitution_type", s.type().name());
    doc.put("status", s.status().name());
    doc.put("has_activity_declaration", s.activityDeclaredById() != null);
    doc.put("activity_declared_by_id", value(s.activityDeclaredById()));
    doc.put("activity_declared_at", timestamp(s.activityDeclaredAt()));
    Confirmation confirmation = s.confirmation();
    doc.put("confirmed_by_id", confirmation == null ? null : confirmation.by().id().value());
    doc.put("confirmed_by_name", confirmation == null ? null : confirmation.by().name());
    doc.put("confirmed_at", confirmation == null ? null : timestamp(confirmation.at()));
    doc.put("class_swap", s.classSwap() == null ? null : classSwap(s.classSwap()));
    doc.put("participant_ids", s.participantIds().stream().map(UserId::value).toList());
    doc.put("week_starts", s.weekStarts().stream().map(LocalDate::toString).toList());
    doc.put("completes_at", timestamp(s.completesAt(zone)));
    doc.put("version", s.version());
    Review review = s.review();
    doc.put("review_required", review != null);
    doc.put("review_reason_code", review == null ? null : review.reason().name());
    doc.put("review_side", review == null ? null : review.side().name());
    doc.put("review_flagged_at", review == null ? null : timestamp(review.flaggedAt()));
    doc.put("dependents", s.dependents().stream().map(SubstitutionDocuments::dependent).toList());
    doc.put("relies_on_ids", s.reliesOnIds().stream().map(SubstitutionId::value).toList());
    doc.put("has_dependents", !s.dependents().isEmpty());
    doc.put("origin", s.origin());
    doc.put("import_job_id", s.importJobId());
    doc.put("leave", s.leave() == null ? null : leave(s.leave()));
    doc.put("created_at", timestamp(s.createdAt()));
    doc.put("updated_at", timestamp(s.updatedAt()));
    Reopening reopening = s.reopening();
    doc.put("reopened_at", reopening == null ? null : timestamp(reopening.at()));
    doc.put("reopened_by_id", reopening == null ? null : reopening.by().id().value());
    doc.put("reopened_by_name", reopening == null ? null : reopening.by().name());
    Cancellation cancellation = s.cancellation();
    Person cancelledBy = cancellation == null ? null : cancellation.by();
    doc.put("cancelled_at", cancellation == null ? null : timestamp(cancellation.at()));
    doc.put("cancelled_by_id", cancelledBy == null ? null : cancelledBy.id().value());
    doc.put("cancelled_by_name", cancelledBy == null ? null : cancelledBy.name());
    doc.put("cancellation_reason", cancellation == null ? null : cancellation.reason());
    doc.put(
        "cancellation_reason_code",
        cancellation != null && cancellation.requesterDeactivated() ? REQUESTER_DEACTIVATED : null);
    return doc;
  }

  static Map<String, Object> details(Substitution s) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("justification", s.justification().value());
    doc.put("justification_updated_at", timestamp(s.updatedAt()));
    doc.put("reader_ids", s.readerIds().stream().map(UserId::value).toList());
    return doc;
  }

  static Substitution substitution(DocumentSnapshot doc, DocumentSnapshot details) {
    return substitution(doc, details.getString("justification"));
  }

  static Substitution substitution(DocumentSnapshot doc, String justification) {
    String substituteId = doc.getString("substitute_teacher_id");
    Long semester = doc.getLong("class_semester");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> slots = (List<Map<String, Object>>) doc.get("time_slots");
    LessonRef lesson =
        new LessonRef(
            new SubjectOfferingId(doc.getString("subject_offering_id")),
            new CourseId(doc.getString("course_id")),
            doc.getString("course_name"),
            doc.getString("course_acronym"),
            new ClassId(doc.getString("class_id")),
            doc.getString("class_name"),
            doc.getLong("class_year").intValue(),
            semester == null ? null : semester.intValue(),
            new SubjectId(doc.getString("subject_id")),
            doc.getString("subject_name"));
    @SuppressWarnings("unchecked")
    Map<String, Object> swap = (Map<String, Object>) doc.get("class_swap");
    return new Substitution(
        new SubstitutionId(doc.getId()),
        new Person(userId(doc.getString("requester_id")), doc.getString("requester_name")),
        substituteId == null
            ? null
            : new Person(userId(substituteId), doc.getString("substitute_teacher_name")),
        new Person(userId(doc.getString("created_by_id")), doc.getString("created_by_name")),
        userId(doc.getString("updated_by_id")),
        lesson,
        LocalDate.parse(doc.getString("substitution_date")),
        slots.stream().map(SubstitutionDocuments::slot).toList(),
        new Justification(justification),
        SubstitutionType.valueOf(doc.getString("substitution_type")),
        SubstitutionStatus.valueOf(doc.getString("status")),
        userIdOrNull(doc.getString("activity_declared_by_id")),
        instant(doc.getTimestamp("activity_declared_at")),
        instant(doc.getTimestamp("created_at")),
        instant(doc.getTimestamp("updated_at")),
        doc.getLong("version"),
        cancellation(doc),
        doc.getTimestamp("reopened_at") == null
            ? null
            : new Reopening(
                instant(doc.getTimestamp("reopened_at")),
                new Person(
                    userId(doc.getString("reopened_by_id")), doc.getString("reopened_by_name"))),
        doc.getTimestamp("confirmed_at") == null
            ? null
            : new Confirmation(
                instant(doc.getTimestamp("confirmed_at")),
                new Person(
                    userId(doc.getString("confirmed_by_id")), doc.getString("confirmed_by_name"))),
        doc.getString("review_reason_code") == null
            ? null
            : new Review(
                ReviewReasonCode.valueOf(doc.getString("review_reason_code")),
                doc.getString("review_side") == null
                    ? ScheduleSide.MAIN
                    : ScheduleSide.valueOf(doc.getString("review_side")),
                instant(doc.getTimestamp("review_flagged_at"))),
        swap == null ? null : classSwap(swap, lesson),
        dependents(doc),
        reliesOnIds(doc),
        doc.getString("import_job_id"),
        leave(doc));
  }

  static SubstitutionSummary summary(DocumentSnapshot doc) {
    String substituteId = doc.getString("substitute_teacher_id");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> slots = (List<Map<String, Object>>) doc.get("time_slots");
    @SuppressWarnings("unchecked")
    Map<String, Object> swap = (Map<String, Object>) doc.get("class_swap");
    @SuppressWarnings("unchecked")
    List<String> participants = (List<String>) doc.get("participant_ids");
    return new SubstitutionSummary(
        new SubstitutionId(doc.getId()),
        new Person(userId(doc.getString("requester_id")), doc.getString("requester_name")),
        substituteId == null
            ? null
            : new Person(userId(substituteId), doc.getString("substitute_teacher_name")),
        LocalDate.parse(doc.getString("substitution_date")),
        new LocalTimeRange(
            LocalTime.parse(doc.getString("start_time")),
            LocalTime.parse(doc.getString("end_time"))),
        slots.stream().map(SubstitutionDocuments::slot).toList(),
        SubstitutionStatus.valueOf(doc.getString("status")),
        SubstitutionType.valueOf(doc.getString("substitution_type")),
        swap == null ? null : LocalDate.parse((String) swap.get("swap_date")),
        swap == null
            ? null
            : new LocalTimeRange(
                LocalTime.parse((String) swap.get("swap_start_time")),
                LocalTime.parse((String) swap.get("swap_end_time"))),
        Boolean.TRUE.equals(doc.getBoolean("review_required")),
        doc.getLong("version"),
        participants.stream().map(SubstitutionDocuments::userId).toList(),
        new CourseId(doc.getString("course_id")),
        new ClassId(doc.getString("class_id")),
        new SubjectId(doc.getString("subject_id")),
        leave(doc));
  }

  private static Map<String, Object> leave(LeaveRef leave) {
    return Map.of(
        "id", leave.id(),
        "start_date", leave.startDate().toString(),
        "end_date", leave.endDate().toString());
  }

  private static LeaveRef leave(DocumentSnapshot doc) {
    @SuppressWarnings("unchecked")
    Map<String, Object> leave = (Map<String, Object>) doc.get("leave");
    return leave == null
        ? null
        : new LeaveRef(
            (String) leave.get("id"),
            LocalDate.parse((String) leave.get("start_date")),
            LocalDate.parse((String) leave.get("end_date")));
  }

  private static Map<String, Object> dependent(DependentRef ref) {
    Map<String, Object> map = new HashMap<>();
    map.put("substitution_id", ref.substitutionId().value());
    map.put("teacher_id", ref.teacherId().value());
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
    map.put("side", ref.side().name());
    return map;
  }

  @SuppressWarnings("unchecked")
  private static List<DependentRef> dependents(DocumentSnapshot doc) {
    List<Map<String, Object>> refs = (List<Map<String, Object>>) doc.get("dependents");
    return refs == null
        ? List.of()
        : refs.stream()
            .map(
                map ->
                    new DependentRef(
                        new SubstitutionId((String) map.get("substitution_id")),
                        userId((String) map.get("teacher_id")),
                        (String) map.get("teacher_name"),
                        userId((String) map.get("requester_id")),
                        (String) map.get("requester_name"),
                        userIdOrNull((String) map.get("substitute_id")),
                        (String) map.get("substitute_name"),
                        LocalDate.parse((String) map.get("substitution_date")),
                        new LocalTimeRange(
                            LocalTime.parse((String) map.get("start_time")),
                            LocalTime.parse((String) map.get("end_time"))),
                        (String) map.get("class_name"),
                        SubstitutionStatus.valueOf((String) map.get("status")),
                        ScheduleSide.valueOf((String) map.get("side"))))
            .toList();
  }

  @SuppressWarnings("unchecked")
  private static List<SubstitutionId> reliesOnIds(DocumentSnapshot doc) {
    List<String> ids = (List<String>) doc.get("relies_on_ids");
    return ids == null ? List.of() : ids.stream().map(SubstitutionId::new).toList();
  }

  private static Map<String, Object> classSwap(ClassSwap swap) {
    LessonRef lesson = swap.lesson();
    Map<String, Object> map = new HashMap<>();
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
    map.put("swap_time_slots", swap.timeSlots().stream().map(SubstitutionDocuments::slot).toList());
    map.put("swap_start_time", swap.range().start().toString());
    map.put("swap_end_time", swap.range().end().toString());
    return map;
  }

  private static ClassSwap classSwap(Map<String, Object> map, LessonRef lesson) {
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> slots = (List<Map<String, Object>>) map.get("swap_time_slots");
    return new ClassSwap(
        new Person(
            userId((String) map.get("swap_teacher_id")), (String) map.get("swap_teacher_name")),
        new LessonRef(
            new SubjectOfferingId((String) map.get("swap_subject_offering_id")),
            new CourseId((String) map.get("swap_course_id")),
            (String) map.get("swap_course_name"),
            lesson.courseAcronym(),
            new ClassId((String) map.get("swap_class_id")),
            (String) map.get("swap_class_name"),
            ((Number) map.get("swap_class_year")).intValue(),
            lesson.classSemester(),
            new SubjectId((String) map.get("swap_subject_id")),
            (String) map.get("swap_subject_name")),
        LocalDate.parse((String) map.get("swap_date")),
        slots.stream().map(SubstitutionDocuments::slot).toList());
  }

  static Map<String, Object> fields(Release release) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("kind", release.kind().name());
    doc.put("teacher_id", release.teacher().id().value());
    doc.put("teacher_name", release.teacher().name());
    doc.put("reason", release.reason());
    doc.put("released_at", timestamp(release.at()));
    doc.put("acted_by_id", release.actedBy() == null ? null : release.actedBy().id().value());
    doc.put("acted_by_name", release.actedBy() == null ? null : release.actedBy().name());
    doc.put("reader_ids", release.readerIds().stream().map(UserId::value).toList());
    return doc;
  }

  static Release release(DocumentSnapshot doc, UserId requesterId) {
    String actedBy = doc.getString("acted_by_id");
    return new Release(
        Release.Kind.valueOf(doc.getString("kind")),
        new Person(userId(doc.getString("teacher_id")), doc.getString("teacher_name")),
        doc.getString("reason"),
        instant(doc.getTimestamp("released_at")),
        actedBy == null ? null : new Person(userId(actedBy), doc.getString("acted_by_name")),
        requesterId);
  }

  private static Cancellation cancellation(DocumentSnapshot doc) {
    if (doc.getTimestamp("cancelled_at") == null) {
      return null;
    }
    String byId = doc.getString("cancelled_by_id");
    return new Cancellation(
        instant(doc.getTimestamp("cancelled_at")),
        byId == null ? null : new Person(userId(byId), doc.getString("cancelled_by_name")),
        doc.getString("cancellation_reason"),
        REQUESTER_DEACTIVATED.equals(doc.getString("cancellation_reason_code")));
  }

  static Map<String, Object> fields(SubstitutionEvent event) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("substitution_id", event.substitutionId().value());
    doc.put("user_id", value(event.userId()));
    doc.put("acting_for_id", value(event.actingForId()));
    doc.put("event_type", event.type().name());
    doc.put("description", event.description());
    doc.put("metadata", event.metadata());
    doc.put("created_at", timestamp(event.createdAt()));
    return doc;
  }

  @SuppressWarnings("unchecked")
  static SubstitutionEvent event(DocumentSnapshot doc) {
    Map<String, Object> metadata = (Map<String, Object>) doc.get("metadata");
    return new SubstitutionEvent(
        new SubstitutionId(doc.getString("substitution_id")),
        userIdOrNull(doc.getString("user_id")),
        userIdOrNull(doc.getString("acting_for_id")),
        SubstitutionEventType.valueOf(doc.getString("event_type")),
        doc.getString("description"),
        metadata == null ? Map.of() : metadata,
        instant(doc.getTimestamp("created_at")));
  }

  static Map<String, Object> fields(ScheduleLock lock, Instant now) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("kind", lock.kind().name());
    doc.put("owner_id", lock.ownerId());
    doc.put("date", lock.date().toString());
    doc.put("entries", lock.entries().stream().map(SubstitutionDocuments::entry).toList());
    doc.put("updated_at", timestamp(now));
    return doc;
  }

  static ScheduleLock lock(DocumentSnapshot doc) {
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> entries = (List<Map<String, Object>>) doc.get("entries");
    return new ScheduleLock(
        doc.getId(),
        ScheduleLock.Kind.valueOf(doc.getString("kind")),
        doc.getString("owner_id"),
        LocalDate.parse(doc.getString("date")),
        entries == null ? List.of() : entries.stream().map(SubstitutionDocuments::entry).toList());
  }

  static Map<String, Object> fields(IdempotencyKey key) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("request_hash", key.requestHash());
    doc.put("substitution_id", key.substitutionId().value());
    doc.put("created_at", timestamp(key.createdAt()));
    doc.put("expires_at", timestamp(key.expiresAt()));
    doc.put("drop", key.drop() == null ? null : drop(key.drop()));
    return doc;
  }

  static IdempotencyKey idempotencyKey(DocumentSnapshot doc) {
    @SuppressWarnings("unchecked")
    Map<String, Object> drop = (Map<String, Object>) doc.get("drop");
    return new IdempotencyKey(
        doc.getId(),
        doc.getString("request_hash"),
        new SubstitutionId(doc.getString("substitution_id")),
        instant(doc.getTimestamp("created_at")),
        instant(doc.getTimestamp("expires_at")),
        drop == null ? null : drop(drop));
  }

  static Map<String, Object> fields(LeaveKey key) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("request_hash", key.requestHash());
    doc.put("announced", key.announced().stream().sorted().toList());
    doc.put("created_at", timestamp(key.createdAt()));
    doc.put("expires_at", timestamp(key.expiresAt()));
    return doc;
  }

  static LeaveKey leaveKey(DocumentSnapshot doc) {
    @SuppressWarnings("unchecked")
    List<String> announced = (List<String>) doc.get("announced");
    return new LeaveKey(
        doc.getId(),
        doc.getString("request_hash"),
        announced == null ? Set.of() : Set.copyOf(announced),
        instant(doc.getTimestamp("created_at")),
        instant(doc.getTimestamp("expires_at")));
  }

  private static Map<String, Object> drop(LessonDrop drop) {
    Map<String, Object> map = new HashMap<>();
    map.put("kind", drop.kind().name());
    map.put("teacher_id", drop.teacherId().value());
    map.put("teacher_name", drop.teacherName());
    map.put("code", drop.problem().code().name());
    map.put("conflicts", drop.problem().conflicts());
    map.put(
        "errors",
        drop.problem().errors().stream()
            .map(
                error ->
                    Map.of(
                        "field", error.field(),
                        "code", error.code().name(),
                        "message", error.message()))
            .toList());
    return map;
  }

  @SuppressWarnings("unchecked")
  private static LessonDrop drop(Map<String, Object> map) {
    List<Map<String, Object>> errors = (List<Map<String, Object>>) map.get("errors");
    return new LessonDrop(
        LeaveLessonDrop.valueOf((String) map.get("kind")),
        userId((String) map.get("teacher_id")),
        (String) map.get("teacher_name"),
        new LessonProblem(
            ProblemCode.valueOf((String) map.get("code")),
            (List<Map<String, Object>>) map.get("conflicts"),
            errors.stream()
                .map(
                    error ->
                        new FieldViolation(
                            (String) error.get("field"),
                            FieldErrorCode.valueOf((String) error.get("code")),
                            (String) error.get("message")))
                .toList()));
  }

  private static Map<String, Object> slot(TimeSlotSnapshot slot) {
    Map<String, Object> map = new HashMap<>();
    map.put("time_slot_id", slot.timeSlotId().value());
    map.put("name", slot.name());
    map.put("shift", slot.shift().name());
    map.put("start_time", slot.range().start().toString());
    map.put("end_time", slot.range().end().toString());
    map.put("order", slot.order());
    return map;
  }

  private static TimeSlotSnapshot slot(Map<String, Object> map) {
    return new TimeSlotSnapshot(
        new TimeSlotId((String) map.get("time_slot_id")),
        (String) map.get("name"),
        Shift.valueOf((String) map.get("shift")),
        range(map),
        ((Number) map.get("order")).intValue());
  }

  private static Map<String, Object> entry(LockEntry entry) {
    Map<String, Object> map = new HashMap<>();
    map.put("substitution_id", entry.substitutionId().value());
    map.put("side", entry.side().name());
    map.put("role", entry.role().name());
    map.put("teacher_id", entry.teacherId().value());
    map.put("requester_id", entry.requesterId().value());
    map.put("class_id", entry.classId().value());
    map.put("start_time", entry.range().start().toString());
    map.put("end_time", entry.range().end().toString());
    map.put("time_slot_id", entry.timeSlotId().value());
    map.put("time_slot_name", entry.timeSlotName());
    map.put("substitution_type", entry.substitutionType().name());
    map.put("subject_offering_id", entry.subjectOfferingId().value());
    map.put("confirmed", entry.confirmed());
    map.put("relies_on_id", entry.reliesOnId() == null ? null : entry.reliesOnId().value());
    return map;
  }

  private static LockEntry entry(Map<String, Object> map) {
    String reliesOn = (String) map.get("relies_on_id");
    return new LockEntry(
        new SubstitutionId((String) map.get("substitution_id")),
        ScheduleSide.valueOf((String) map.get("side")),
        LockRole.valueOf((String) map.get("role")),
        userId((String) map.get("teacher_id")),
        userId((String) map.get("requester_id")),
        new ClassId((String) map.get("class_id")),
        range(map),
        new TimeSlotId((String) map.get("time_slot_id")),
        (String) map.get("time_slot_name"),
        SubstitutionType.valueOf((String) map.get("substitution_type")),
        new SubjectOfferingId((String) map.get("subject_offering_id")),
        Boolean.TRUE.equals(map.get("confirmed")),
        reliesOn == null ? null : new SubstitutionId(reliesOn));
  }

  private static LocalTimeRange range(Map<String, Object> map) {
    return new LocalTimeRange(
        LocalTime.parse((String) map.get("start_time")),
        LocalTime.parse((String) map.get("end_time")));
  }

  private static UserId userId(String value) {
    return new UserId(value);
  }

  private static UserId userIdOrNull(String value) {
    return value == null ? null : new UserId(value);
  }

  private static String value(UserId id) {
    return id == null ? null : id.value();
  }
}
