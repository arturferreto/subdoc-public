package com.arturferreto.subdoc.achievement.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.Shift;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.achievement.domain.AchievementRules.Tally;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AchievementRulesTest {

  private static final Person ANA = new Person(new UserId("ana"), "Ana Lima");
  private static final Person BIA = new Person(new UserId("bia"), "Bia Reis");
  private static final Person CID = new Person(new UserId("cid"), "Cid Melo");
  private static final Person DORA = new Person(new UserId("dora"), "Dora Paz");
  private static final Person EDU = new Person(new UserId("edu"), "Edu Costa");

  private final Map<SubstitutionId, List<SubstitutionEvent>> events = new HashMap<>();

  @Test
  void onlyTheSubstitutionsCompletedInTheAppCount() {
    Substitution confirmed =
        inStatus(
            pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1), SubstitutionStatus.CONFIRMED, MARIA);
    Substitution cancelled =
        inStatus(
            pending("s2", JOAO, CHEMISTRY_2, WEDNESDAY, M2), SubstitutionStatus.CANCELLED, MARIA);
    Substitution imported = imported(took("s3", JOAO, MARIA, WEDNESDAY, M3));

    Tally tally = tally(MARIA, confirmed, cancelled, imported);

    assertThat(tally.totalPeriods()).isZero();
    assertThat(tally.reached()).isEmpty();
  }

  @Test
  void eachPeriodTakenCountsOneAndALevelUnlocksWhereItsThresholdIsCrossed() {
    List<Substitution> taken = new ArrayList<>();
    taken.add(took("s1", JOAO, MARIA, day(1), periods(Shift.MORNING, 4)));
    assertThat(tally(MARIA, taken).reached()).doesNotContainKey(AchievementCode.LEVEL_BRONZE);
    assertThat(tally(MARIA, taken).progress(AchievementCode.LEVEL_BRONZE))
        .isEqualTo(new AchievementProgress(4, 5));

    Substitution crossing = took("s2", JOAO, MARIA, day(2), periods(Shift.MORNING, 2));
    taken.add(crossing);
    Tally tally = tally(MARIA, taken);
    assertThat(tally.totalPeriods()).isEqualTo(6);
    assertThat(tally.reached().get(AchievementCode.LEVEL_BRONZE))
        .isEqualTo(reachedBy(crossing, crossing.date(), crossing.range(), "Química"));
    assertThat(tally.progress(AchievementCode.LEVEL_BRONZE))
        .isEqualTo(new AchievementProgress(5, 5));
    assertThat(tally.progress(AchievementCode.LEVEL_SILVER))
        .isEqualTo(new AchievementProgress(6, 10));

    for (int i = 3; i <= 7; i++) {
      taken.add(took("s" + i, JOAO, MARIA, day(i), periods(Shift.MORNING, 10)));
    }
    assertThat(tally(MARIA, taken).totalPeriods()).isEqualTo(56);
    assertThat(tally(MARIA, taken).reached())
        .containsKeys(
            AchievementCode.LEVEL_BRONZE,
            AchievementCode.LEVEL_SILVER,
            AchievementCode.LEVEL_GOLD,
            AchievementCode.LEVEL_DIAMOND);
  }

  @Test
  void inASwapEachSideCountsTheLessonItTookAndBothMadeTheirFirstSwap() {
    Substitution done =
        inStatus(
            swap("s1", CHEMISTRY_2, WEDNESDAY, MARIA_ON_FRIDAY, M1, M2),
            SubstitutionStatus.COMPLETED,
            MARIA);

    Tally maria = tally(MARIA, done);
    Tally joao = tally(JOAO, done);

    assertThat(maria.totalPeriods()).isEqualTo(2);
    assertThat(joao.totalPeriods()).isEqualTo(1);
    assertThat(maria.reached().get(AchievementCode.FIRST_SWAP))
        .isEqualTo(reachedBy(done, WEDNESDAY, done.range(), "Química"));
    assertThat(joao.reached().get(AchievementCode.FIRST_SWAP))
        .isEqualTo(reachedBy(done, FRIDAY, MARIA_ON_FRIDAY.range(), "Matemática"));
    assertThat(joao.reached())
        .containsOnlyKeys(AchievementCode.FIRST_SUBSTITUTION, AchievementCode.FIRST_SWAP);
  }

  @Test
  void theFirstSubstitutionIsTheFirstLessonTakenAndTheRequesterTakesNone() {
    Substitution done = took("s1", JOAO, MARIA, WEDNESDAY, M1);

    assertThat(tally(MARIA, done).reached()).containsOnlyKeys(AchievementCode.FIRST_SUBSTITUTION);
    assertThat(tally(JOAO, done).reached()).isEmpty();
    assertThat(tally(JOAO, done).totalPeriods()).isZero();
  }

  @Test
  void theSupportNetworkCountsDifferentColleagues() {
    List<Substitution> taken = new ArrayList<>();
    List<Person> colleagues = List.of(JOAO, ANA, BIA, CID, JOAO);
    for (int i = 0; i < colleagues.size(); i++) {
      taken.add(took("s" + i, colleagues.get(i), MARIA, day(i + 1), M1));
    }
    assertThat(tally(MARIA, taken).progress(AchievementCode.SUPPORT_NETWORK))
        .isEqualTo(new AchievementProgress(4, 5));
    assertThat(tally(MARIA, taken).reached()).doesNotContainKey(AchievementCode.SUPPORT_NETWORK);

    Substitution fifth = took("s9", DORA, MARIA, day(9), M1);
    taken.add(fifth);
    assertThat(tally(MARIA, taken).reached().get(AchievementCode.SUPPORT_NETWORK).lesson())
        .isEqualTo(lessonOf(fifth, day(9), fifth.range(), "Química"));
  }

  @Test
  void multiCourseCountsDifferentCourses() {
    Substitution first = took("s1", JOAO, MARIA, day(1), M1);
    Substitution second = took("s2", JOAO, MARIA, lesson("adm"), day(2), M1);
    Substitution sameCourse = took("s3", ANA, MARIA, lesson("adm"), day(3), M1);
    assertThat(tally(MARIA, first, second, sameCourse).progress(AchievementCode.MULTI_COURSE))
        .isEqualTo(new AchievementProgress(2, 3));

    Substitution third = took("s4", BIA, MARIA, lesson("agro"), day(4), M1);
    assertThat(tally(MARIA, first, second, sameCourse, third).reached())
        .containsKey(AchievementCode.MULTI_COURSE);
  }

  @Test
  void allShiftsNeedsAMorningAnAfternoonAndAnEveningLesson() {
    Substitution morning = took("s1", JOAO, MARIA, day(1), M1);
    Substitution evening = took("s2", ANA, MARIA, day(2), periods(Shift.EVENING, 1));
    Tally two = tally(MARIA, morning, evening);
    assertThat(two.shifts()).containsExactly(Shift.MORNING, Shift.EVENING);
    assertThat(two.progress(AchievementCode.ALL_SHIFTS)).isEqualTo(new AchievementProgress(2, 3));

    Substitution afternoon = took("s3", BIA, MARIA, day(3), periods(Shift.AFTERNOON, 1));
    assertThat(tally(MARIA, morning, evening, afternoon).reached())
        .containsKey(AchievementCode.ALL_SHIFTS);
  }

  @Test
  void aSaturdayClassIsALessonTakenOnASaturdayOnTheSideEachOneTook() {
    LocalDate saturday = LocalDate.parse("2026-10-17");
    assertThat(tally(MARIA, took("s1", JOAO, MARIA, saturday, M1)).reached())
        .containsKey(AchievementCode.SATURDAY_CLASS);

    Substitution done =
        inStatus(
            swap(
                "s2",
                CHEMISTRY_2,
                WEDNESDAY,
                new ClassSwap(MARIA, MARIA_ON_FRIDAY.lesson(), saturday, List.of(M3)),
                M1),
            SubstitutionStatus.COMPLETED,
            MARIA);
    assertThat(tally(JOAO, done).reached()).containsKey(AchievementCode.SATURDAY_CLASS);
    assertThat(tally(MARIA, done).reached()).doesNotContainKey(AchievementCode.SATURDAY_CLASS);
  }

  @Test
  void aPlannerCreatedTheirOwnRequestSevenDaysOrMoreBeforeTheLessonInTheCampusZone() {
    LocalDate date = LocalDate.parse("2026-10-13");
    Instant sixthLate = Instant.parse("2026-10-07T02:30:00Z");
    Substitution planned = created(took("s1", JOAO, MARIA, date, M1), JOAO, sixthLate);
    assertThat(tally(JOAO, planned).reached().get(AchievementCode.PLANNER))
        .isEqualTo(reachedBy(planned, date, planned.range(), "Química"));
    assertThat(tally(MARIA, planned).reached()).doesNotContainKey(AchievementCode.PLANNER);

    Instant seventhLate = Instant.parse("2026-10-08T02:30:00Z");
    assertThat(tally(JOAO, created(took("s2", JOAO, MARIA, date, M1), JOAO, seventhLate)).reached())
        .doesNotContainKey(AchievementCode.PLANNER);
    Instant tenDaysBefore = Instant.parse("2026-10-03T12:00:00Z");
    assertThat(
            tally(JOAO, created(took("s3", JOAO, MARIA, date, M1), ADMIN, tenDaysBefore)).reached())
        .doesNotContainKey(AchievementCode.PLANNER);
  }

  @Test
  void aLifesaverWasPickedForOneWaitingForASubstitute() {
    Substitution rescued = took("s1", JOAO, MARIA, WEDNESDAY, M1);
    on(rescued, changed(rescued, ADMIN, "PENDING_SUBSTITUTE", MARIA, "2026-10-12T12:00:00Z"));
    Substitution swapped = took("s2", JOAO, MARIA, day(2), M1);
    on(swapped, changed(swapped, JOAO, "WAITING_CONFIRMATION", MARIA, "2026-10-12T12:00:00Z"));

    assertThat(tally(MARIA, rescued).reached()).containsKey(AchievementCode.LIFESAVER);
    assertThat(tally(MARIA, swapped).reached()).doesNotContainKey(AchievementCode.LIFESAVER);
  }

  @Test
  void whoVolunteersIsALifesaverAndOnTheDayOfTheLessonLastMinuteButNeverAQuickResponse() {
    Substitution sameDay = took("s1", JOAO, MARIA, WEDNESDAY, M1);
    on(
        sameDay,
        event(sameDay, SubstitutionEventType.CREATED, JOAO, null, Map.of(), "2026-10-14T10:00:00Z"),
        volunteered(sameDay, MARIA, "2026-10-14T10:10:00Z"));
    Substitution dayBefore = took("s2", JOAO, MARIA, WEDNESDAY, M2);
    on(dayBefore, volunteered(dayBefore, MARIA, "2026-10-13T12:00:00Z"));

    assertThat(tally(MARIA, sameDay).reached())
        .containsKeys(AchievementCode.LIFESAVER, AchievementCode.LAST_MINUTE)
        .doesNotContainKey(AchievementCode.QUICK_RESPONSE);
    assertThat(tally(MARIA, dayBefore).reached())
        .containsKey(AchievementCode.LIFESAVER)
        .doesNotContainKey(AchievementCode.LAST_MINUTE);
    assertThat(tally(JOAO, sameDay).reached()).doesNotContainKey(AchievementCode.LIFESAVER);
  }

  @Test
  void lastMinuteIsAnAcceptanceOnTheDayOfTheLessonInTheCampusZoneAlsoByAnAdmin() {
    Substitution late = took("s1", JOAO, MARIA, WEDNESDAY, M1);
    on(late, accepted(late, MARIA, "2026-10-15T02:30:00Z"));
    Substitution dayBefore = took("s2", JOAO, MARIA, WEDNESDAY, M2);
    on(dayBefore, accepted(dayBefore, MARIA, "2026-10-14T02:30:00Z"));
    Substitution byAdmin = took("s3", JOAO, MARIA, WEDNESDAY, M3);
    on(byAdmin, acceptedFor(byAdmin, "2026-10-14T11:00:00Z"));

    assertThat(tally(MARIA, late).reached()).containsKey(AchievementCode.LAST_MINUTE);
    assertThat(tally(MARIA, dayBefore).reached()).doesNotContainKey(AchievementCode.LAST_MINUTE);
    assertThat(tally(MARIA, byAdmin).reached()).containsKey(AchievementCode.LAST_MINUTE);
  }

  @Test
  void aQuickResponseIsTheSubstitutesOwnAcceptanceWithinAnHourOfBeingAsked() {
    Substitution quick = took("s1", JOAO, MARIA, WEDNESDAY, M1);
    on(
        quick,
        changed(quick, JOAO, "PENDING_SUBSTITUTE", MARIA, "2026-10-12T13:00:00Z"),
        accepted(quick, MARIA, "2026-10-12T13:59:59Z"));
    Substitution hour = took("s2", JOAO, MARIA, day(2), M1);
    on(
        hour,
        changed(hour, JOAO, "PENDING_SUBSTITUTE", MARIA, "2026-10-12T13:00:00Z"),
        accepted(hour, MARIA, "2026-10-12T14:00:00Z"));
    Substitution byAdmin = took("s3", JOAO, MARIA, day(3), M1);
    on(
        byAdmin,
        changed(byAdmin, JOAO, "PENDING_SUBSTITUTE", MARIA, "2026-10-12T13:00:00Z"),
        acceptedFor(byAdmin, "2026-10-12T13:10:00Z"));

    assertThat(tally(MARIA, quick).reached()).containsKey(AchievementCode.QUICK_RESPONSE);
    assertThat(tally(MARIA, hour).reached()).doesNotContainKey(AchievementCode.QUICK_RESPONSE);
    assertThat(tally(MARIA, byAdmin).reached()).doesNotContainKey(AchievementCode.QUICK_RESPONSE);
  }

  @Test
  void theAskIsTheCreationTheDesignationOrTheReconfirmationRightBeforeTheAcceptance() {
    Substitution reconfirmed = took("s1", JOAO, MARIA, WEDNESDAY, M1);
    on(
        reconfirmed,
        created(reconfirmed, "2026-10-10T12:00:00Z"),
        accepted(reconfirmed, MARIA, "2026-10-10T15:00:00Z"),
        event(
            reconfirmed,
            SubstitutionEventType.RECONFIRMATION_REQUIRED,
            JOAO,
            null,
            Map.of(),
            "2026-10-11T12:00:00Z"),
        accepted(reconfirmed, MARIA, "2026-10-11T12:20:00Z"));
    Substitution atCreation = took("s2", JOAO, MARIA, day(2), M1);
    on(
        atCreation,
        created(atCreation, "2026-10-10T12:00:00Z"),
        accepted(atCreation, MARIA, "2026-10-10T12:30:00Z"));

    assertThat(tally(MARIA, reconfirmed).reached()).containsKey(AchievementCode.QUICK_RESPONSE);
    assertThat(tally(MARIA, atCreation).reached()).containsKey(AchievementCode.QUICK_RESPONSE);
  }

  @Test
  void aReopeningThatKeepsTheSubstituteAsksAgainAndACancellationDoesNot() {
    Substitution reopened = took("s1", JOAO, MARIA, WEDNESDAY, M1);
    on(
        reopened,
        created(reopened, "2026-10-10T12:00:00Z"),
        accepted(reopened, MARIA, "2026-10-10T15:00:00Z"),
        event(
            reopened,
            SubstitutionEventType.CANCELLED,
            JOAO,
            null,
            Map.of(),
            "2026-10-12T11:30:00Z"),
        event(
            reopened,
            SubstitutionEventType.REOPENED,
            JOAO,
            null,
            Map.of("substitute_dropped", false),
            "2026-10-12T12:00:00Z"),
        accepted(reopened, MARIA, "2026-10-12T12:40:00Z"));
    Substitution cancelled = took("s2", JOAO, MARIA, day(2), M1);
    on(
        cancelled,
        created(cancelled, "2026-10-10T12:00:00Z"),
        event(
            cancelled,
            SubstitutionEventType.CANCELLED,
            JOAO,
            null,
            Map.of(),
            "2026-10-12T11:30:00Z"),
        accepted(cancelled, MARIA, "2026-10-12T12:00:00Z"));

    assertThat(tally(MARIA, reopened).reached()).containsKey(AchievementCode.QUICK_RESPONSE);
    assertThat(tally(MARIA, cancelled).reached()).doesNotContainKey(AchievementCode.QUICK_RESPONSE);
  }

  @Test
  void theAcceptanceAchievementsAreTheSubstitutesOnly() {
    Substitution done =
        inStatus(
            swap("s1", CHEMISTRY_2, WEDNESDAY, MARIA_ON_FRIDAY, M1),
            SubstitutionStatus.COMPLETED,
            MARIA);
    on(
        done,
        changed(done, JOAO, "PENDING_SUBSTITUTE", MARIA, "2026-10-14T11:00:00Z"),
        accepted(done, MARIA, "2026-10-14T11:10:00Z"));

    assertThat(tally(MARIA, done).reached())
        .containsKeys(
            AchievementCode.LIFESAVER, AchievementCode.LAST_MINUTE, AchievementCode.QUICK_RESPONSE);
    assertThat(tally(JOAO, done).reached())
        .doesNotContainKeys(
            AchievementCode.LIFESAVER, AchievementCode.LAST_MINUTE, AchievementCode.QUICK_RESPONSE);
  }

  @Test
  void theEventsAreReadOnlyForTheSubstitutionsTheSubstituteTook() {
    Substitution asked = took("s1", MARIA, EDU, WEDNESDAY, M1);
    Substitution taken = took("s2", JOAO, MARIA, day(2), M1);
    List<SubstitutionId> read = new ArrayList<>();

    AchievementRules.tally(
        MARIA.id(),
        List.of(asked, taken),
        s -> {
          read.add(s.id());
          return List.of();
        },
        CAMPUS);

    assertThat(read).containsExactly(taken.id());
  }

  private Tally tally(Person person, Substitution... substitutions) {
    return tally(person, List.of(substitutions));
  }

  private Tally tally(Person person, List<Substitution> substitutions) {
    return AchievementRules.tally(
        person.id(), substitutions, s -> events.getOrDefault(s.id(), List.of()), CAMPUS);
  }

  private void on(Substitution s, SubstitutionEvent... happened) {
    events.put(s.id(), List.of(happened));
  }

  private static LocalDate day(int n) {
    return LocalDate.of(2026, 10, n);
  }

  private static Substitution took(
      String id, Person requester, Person substitute, LocalDate date, TimeSlotSnapshot... slots) {
    return took(id, requester, substitute, CHEMISTRY_2, date, slots);
  }

  private static Substitution took(
      String id,
      Person requester,
      Person substitute,
      LessonRef lesson,
      LocalDate date,
      TimeSlotSnapshot... slots) {
    return inStatus(
        pending(id, requester, lesson, date, slots), SubstitutionStatus.COMPLETED, substitute);
  }

  private static TimeSlotSnapshot[] periods(Shift shift, int count) {
    LocalTime start =
        switch (shift) {
          case MORNING -> LocalTime.of(7, 0);
          case AFTERNOON -> LocalTime.of(13, 0);
          case EVENING -> LocalTime.of(18, 0);
        };
    TimeSlotSnapshot[] slots = new TimeSlotSnapshot[count];
    for (int i = 0; i < count; i++) {
      LocalTime from = start.plusMinutes(50L * i);
      slots[i] =
          new TimeSlotSnapshot(
              new TimeSlotId(shift.name().toLowerCase() + i),
              (i + 1) + "º Período",
              shift,
              new LocalTimeRange(from, from.plusMinutes(50)),
              i + 1);
    }
    return slots;
  }

  private static LessonRef lesson(String course) {
    return new LessonRef(
        new SubjectOfferingId(course + "__chem"),
        new CourseId(course),
        "Curso " + course,
        course.toUpperCase(),
        new ClassId(course + "1"),
        "1º Ano",
        2026,
        null,
        new SubjectId("chem"),
        "Química");
  }

  private static Substitution imported(Substitution s) {
    return copy(s, s.createdBy(), s.createdAt(), "import-1");
  }

  private static Substitution created(Substitution s, Person by, Instant at) {
    return copy(s, by, at, s.importJobId());
  }

  private static Substitution copy(
      Substitution s, Person createdBy, Instant createdAt, String importJobId) {
    return new Substitution(
        s.id(),
        s.requester(),
        s.substitute(),
        createdBy,
        s.updatedById(),
        s.lesson(),
        s.date(),
        s.timeSlots(),
        s.justification(),
        s.type(),
        s.status(),
        s.activityDeclaredById(),
        s.activityDeclaredAt(),
        createdAt,
        s.updatedAt(),
        s.version(),
        s.cancellation(),
        s.reopening(),
        s.confirmation(),
        s.review(),
        s.classSwap(),
        s.dependents(),
        s.reliesOnIds(),
        importJobId,
        null);
  }

  private static AchievementRules.Reached reachedBy(
      Substitution s, LocalDate date, LocalTimeRange range, String subject) {
    return new AchievementRules.Reached(s.completesAt(CAMPUS), lessonOf(s, date, range, subject));
  }

  private static UnlockingLesson lessonOf(
      Substitution s, LocalDate date, LocalTimeRange range, String subject) {
    return new UnlockingLesson(s.id(), date, range, subject, s.lesson().className());
  }

  private static SubstitutionEvent created(Substitution s, String at) {
    return event(
        s,
        SubstitutionEventType.CREATED,
        JOAO,
        null,
        Map.of("to_status", "WAITING_CONFIRMATION"),
        at);
  }

  private static SubstitutionEvent changed(
      Substitution s, Person by, String fromStatus, Person to, String at) {
    Map<String, Object> metadata = new HashMap<>();
    metadata.put("previous_substitute_id", null);
    metadata.put("substitute_id", to.id().value());
    metadata.put("from_status", fromStatus);
    metadata.put("to_status", "WAITING_CONFIRMATION");
    return event(s, SubstitutionEventType.SUBSTITUTE_CHANGED, by, null, metadata, at);
  }

  private static SubstitutionEvent accepted(Substitution s, Person by, String at) {
    return event(s, SubstitutionEventType.SUBSTITUTE_ACCEPTED, by, null, Map.of(), at);
  }

  private static SubstitutionEvent volunteered(Substitution s, Person by, String at) {
    return event(
        s,
        SubstitutionEventType.SUBSTITUTE_VOLUNTEERED,
        by,
        null,
        Map.of(
            "from_status",
            "PENDING_SUBSTITUTE",
            "to_status",
            "CONFIRMED",
            "substitute_id",
            by.id().value()),
        at);
  }

  private static SubstitutionEvent acceptedFor(Substitution s, String at) {
    return event(s, SubstitutionEventType.SUBSTITUTE_ACCEPTED, ADMIN, MARIA, Map.of(), at);
  }

  private static SubstitutionEvent event(
      Substitution s,
      SubstitutionEventType type,
      Person by,
      Person actingFor,
      Map<String, Object> metadata,
      String at) {
    return new SubstitutionEvent(
        s.id(),
        by.id(),
        actingFor == null ? null : actingFor.id(),
        type,
        type.name(),
        metadata,
        Instant.parse(at));
  }
}
