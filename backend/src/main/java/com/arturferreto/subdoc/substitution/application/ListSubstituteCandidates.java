package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.EffectiveScheduleService;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictDetector;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.SubstituteEligibility;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SwapShapePolicy;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class ListSubstituteCandidates {

  public record CandidatesQuery(
      String mode,
      String requesterId,
      String subjectOfferingId,
      String date,
      List<String> timeSlotIds,
      String excludeSubstitutionId) {}

  public record Candidate(Member member, Conflict conflict, Map<String, Object> conflictItem) {

    public boolean available() {
      return conflict == null;
    }
  }

  private static final SubstitutionId DRAFT = new SubstitutionId("draft");

  private final SubstitutionStore store;
  private final AcademicStore academic;
  private final Clock clock;
  private final RequesterChecks checks;
  private final EffectiveScheduleService schedule = new EffectiveScheduleService();
  private final ConflictDetector detector = new ConflictDetector();

  public ListSubstituteCandidates(SubstitutionStore store, AcademicStore academic, Clock clock) {
    this.store = store;
    this.academic = academic;
    this.clock = clock;
    this.checks = new RequesterChecks(store, academic, clock);
  }

  public List<Candidate> list(CurrentUser actor, CandidatesQuery query) {
    List<FieldViolation> violations = new ArrayList<>();
    if (query.mode() == null) {
      violations.add(CreateSubstitution.required("mode"));
    } else if (!query.mode().equals("SUBSTITUTE") && !query.mode().equals("SWAP")) {
      violations.add(CreateSubstitution.invalidValue("mode", "SUBSTITUTE or SWAP"));
    }
    Optional<UserId> requesterId = Optional.empty();
    if (query.requesterId() != null) {
      requesterId = UserId.parse(query.requesterId());
      if (requesterId.isEmpty()) {
        violations.add(CreateSubstitution.invalidFormat("requester_id"));
      }
    }
    SubjectOfferingId offeringId = null;
    if (query.subjectOfferingId() == null) {
      violations.add(CreateSubstitution.required("subject_offering_id"));
    } else {
      offeringId = SubjectOfferingId.parse(query.subjectOfferingId()).orElse(null);
      if (offeringId == null) {
        violations.add(CreateSubstitution.invalidFormat("subject_offering_id"));
      }
    }
    LocalDate date = null;
    if (query.date() == null) {
      violations.add(CreateSubstitution.required("date"));
    } else {
      try {
        date = LocalDate.parse(query.date());
      } catch (DateTimeParseException e) {
        violations.add(CreateSubstitution.invalidFormat("date"));
      }
    }
    List<TimeSlotId> slotIds = CreateSubstitution.timeSlotIds(query.timeSlotIds(), violations);
    SubstitutionId excluded = DRAFT;
    if (query.excludeSubstitutionId() != null) {
      excluded = SubstitutionId.parse(query.excludeSubstitutionId()).orElse(null);
      if (excluded == null) {
        violations.add(CreateSubstitution.invalidFormat("exclude_substitution_id"));
      }
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    UserId requester = requesterId.orElse(actor.id());
    if (!actor.isAdmin() && !requester.equals(actor.id())) {
      throw new DomainException(
          ProblemCode.FORBIDDEN_REQUESTER, "A TEACHER only looks for their own substitutes");
    }
    Substitution proposed = draft(excluded, requester, offeringId, date, slotIds);
    LocalDate onDate = date;
    LocalDate lastSwapDate = date.plusDays(SwapShapePolicy.MAX_DAYS_AFTER);
    Set<UserId> swappers =
        query.mode().equals("SWAP")
            ? academic.activeLessonsOfClass(proposed.lesson().classId()).stream()
                .filter(
                    lesson -> lesson.validUntil() == null || !lesson.validUntil().isBefore(onDate))
                .filter(
                    lesson ->
                        lesson.validFrom() == null || !lesson.validFrom().isAfter(lastSwapDate))
                .map(TeachingSchedule::teacherId)
                .collect(Collectors.toSet())
            : null;
    Day day =
        day(
            date,
            store.activeMembers().stream()
                .filter(member -> !member.id().equals(requester))
                .filter(member -> swappers == null || swappers.contains(member.id()))
                .filter(member -> eligible(member, onDate))
                .toList());
    Map<Member, Conflict> firstConflicts = firstConflicts(proposed, day);
    ConflictNames names = ConflictNames.of(firstConflicts.values(), store, academic);
    Collator byName = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
    return day.members().stream()
        .map(
            member -> {
              Conflict conflict = firstConflicts.get(member);
              return new Candidate(
                  member, conflict, conflict == null ? null : names.item(conflict));
            })
        .sorted(
            Comparator.comparing((Candidate c) -> !c.available())
                .thenComparing(c -> c.member().name(), byName))
        .toList();
  }

  record Day(
      LocalDate date,
      List<CalendarEvent> events,
      Map<UserId, List<TeachingSchedule>> lessons,
      List<Member> members,
      Map<String, ScheduleLock> locks) {}

  Day day(LocalDate date, List<Member> members) {
    List<CalendarEvent> events = academic.findCalendarEventsOverlapping(date, date);
    Map<UserId, List<TeachingSchedule>> lessonsOfTheDay = new HashMap<>();
    schedule
        .lessonsWeekday(date, events)
        .ifPresent(
            weekday ->
                academic
                    .activeLessonsOn(weekday)
                    .forEach(
                        lesson ->
                            lessonsOfTheDay
                                .computeIfAbsent(lesson.teacherId(), id -> new ArrayList<>())
                                .add(lesson)));
    Map<String, ScheduleLock> locks = new HashMap<>();
    store
        .findLocks(members.stream().map(m -> ScheduleLock.forTeacher(m.id(), date)).toList())
        .forEach(lock -> locks.put(lock.id(), lock));
    return new Day(date, events, lessonsOfTheDay, members, locks);
  }

  List<Member> free(Substitution s, Day day) {
    Map<Member, Conflict> conflicts = firstConflicts(s, day);
    return day.members().stream()
        .filter(member -> !member.id().equals(s.requester().id()))
        .filter(member -> !conflicts.containsKey(member))
        .toList();
  }

  private Map<Member, Conflict> firstConflicts(Substitution proposed, Day day) {
    Map<Member, Conflict> firstConflicts = new HashMap<>();
    for (Member member : day.members()) {
      List<TeachingSchedule> lessons =
          schedule
              .dayOf(day.date(), day.lessons().getOrDefault(member.id(), List.of()), day.events())
              .lessons();
      List<Conflict> conflicts =
          detector.substitute(
              proposed,
              member.id(),
              day.locks().get(ScheduleLock.teacherLockId(member.id(), day.date())),
              lessons);
      if (!conflicts.isEmpty()) {
        firstConflicts.put(member, conflicts.getFirst());
      }
    }
    return firstConflicts;
  }

  private boolean eligible(Member member, LocalDate date) {
    if (member.role() == Role.TEACHER) {
      return true;
    }
    if (member.activeScheduleCount() == 0) {
      return false;
    }
    Teacher teacher =
        new Teacher(member.id(), member.name(), member.role(), true, member.activeScheduleCount());
    return SubstituteEligibility.canSubstitute(
        teacher, academic.activeLessonsOf(member.id()), date);
  }

  private Substitution draft(
      SubstitutionId id,
      UserId requesterId,
      SubjectOfferingId offeringId,
      LocalDate date,
      List<TimeSlotId> slotIds) {
    LessonRef lesson =
        checks
            .lessonOf(offeringId)
            .orElseThrow(
                () ->
                    DomainException.invalid(
                        List.of(
                            CreateSubstitution.invalidValue(
                                "subject_offering_id", "No such offering"))));
    List<TimeSlotSnapshot> slots =
        checks
            .timeSlotsOf(slotIds)
            .orElseThrow(
                () ->
                    DomainException.invalid(
                        List.of(
                            CreateSubstitution.invalidValue("time_slot_ids", "No such time slot"))))
            .stream()
            .map(TimeSlotSnapshot::of)
            .toList();
    Person requester =
        academic
            .findTeacher(requesterId)
            .map(t -> new Person(t.id(), t.name()))
            .orElseThrow(
                () ->
                    DomainException.invalid(
                        List.of(CreateSubstitution.invalidValue("requester_id", "No such user"))));
    return Substitution.draft(id, requester, null, lesson, date, slots, clock.instant());
  }
}
