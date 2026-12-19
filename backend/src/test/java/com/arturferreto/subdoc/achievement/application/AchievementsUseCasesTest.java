package com.arturferreto.subdoc.achievement.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M4;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.achievement.domain.AchievementCode;
import com.arturferreto.subdoc.achievement.domain.AchievementLevel;
import com.arturferreto.subdoc.achievement.domain.AchievementProgress;
import com.arturferreto.subdoc.achievement.domain.UserAchievements;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.substitution.application.AnswerSubstitution;
import com.arturferreto.subdoc.substitution.application.CascadeDeactivation;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.InMemorySubstitutionStore;
import com.arturferreto.subdoc.substitution.application.ReviewSubstitutions;
import com.arturferreto.subdoc.substitution.application.SubstitutionTick;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AchievementsUseCasesTest {

  private static final String WEDNESDAY = "2026-10-14";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER, true);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER, true);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN, true);
  private static final Teacher EVA = teacher("eva", "Eva Rocha", Role.TEACHER, false);
  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_BIA = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher);
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final AnswerSubstitution answer = new AnswerSubstitution(store, academic, CLOCK);
  private final SubstitutionTick tick =
      new SubstitutionTick(
          store,
          new ReviewSubstitutions(store, academic, CLOCK),
          new CascadeDeactivation(store, CLOCK),
          CLOCK);
  private final EvaluateAchievements achievements = new EvaluateAchievements(store, CLOCK);
  private final GetMyAchievements mine = new GetMyAchievements(store, CLOCK);
  private final CelebrateAchievements celebrate = new CelebrateAchievements(store);

  private static Teacher teacher(String id, String name, Role role, boolean active) {
    return new Teacher(new UserId(id), name, role, active, 1);
  }

  @BeforeEach
  void seed() {
    academic.add(COURSE);
    academic.add(FIRST_YEAR);
    academic.add(PHYSICS);
    academic.add(PHYSICS_1);
    academic.add(SECOND);
    List.of(ANA, BIA, DORA, EVA).forEach(academic::add);
    for (Teacher t : List.of(ANA, BIA, DORA)) {
      store.member(new Member(t.id(), t.name(), t.id().value() + "@x", null, t.role(), 1));
    }
    store.inactiveUser(EVA.id());
    academic.add(lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
  }

  @Test
  void theReleaseUnlocksEveryonesHistorySilentlyOnce() {
    confirmedByBia();
    assertThat(tick.run().completed()).isEqualTo(1);
    int notified = store.notifications().size();

    assertThat(achievements.run()).isEqualTo(new EvaluateAchievements.Result(4, 3));

    UserAchievements bia = store.achievements().get(BIA.id());
    assertThat(bia.unlocked().keySet())
        .containsExactly(
            AchievementCode.FIRST_SUBSTITUTION,
            AchievementCode.LAST_MINUTE,
            AchievementCode.QUICK_RESPONSE);
    assertThat(bia.unlocked().values())
        .allSatisfy(
            unlocked -> {
              assertThat(unlocked.fromHistory()).isTrue();
              assertThat(unlocked.celebrated()).isFalse();
            });
    assertThat(store.achievements())
        .containsOnlyKeys(ANA.id(), BIA.id(), DORA.id(), EVA.id())
        .allSatisfy((id, each) -> assertThat(each.stale()).isFalse());
    assertThat(store.notifications()).hasSize(notified);
    assertThat(achievements.run()).isEqualTo(new EvaluateAchievements.Result(0, 0));
  }

  @Test
  void afterTheReleaseACompletionNotifiesEachParticipantWhoUnlocksOnce() {
    achievements.run();
    Substitution done = confirmedByBia();
    tick.run();
    assertThat(store.achievements().get(ANA.id()).stale()).isTrue();
    assertThat(store.achievements().get(BIA.id()).stale()).isTrue();

    assertThat(achievements.run()).isEqualTo(new EvaluateAchievements.Result(2, 3));

    assertThat(store.lastNotified()).containsExactly("bia ACHIEVEMENT_UNLOCKED");
    Notification notice = store.notifications().getLast();
    assertThat(notice.title()).isEqualTo("3 novas conquistas");
    assertThat(notice.achievementCode()).isNull();
    assertThat(notice.substitutionId()).isEqualTo(done.id().value());
    assertThat(store.achievements().get(BIA.id()).unlocked().values())
        .allSatisfy(unlocked -> assertThat(unlocked.fromHistory()).isFalse());
    int dispatched = store.dispatched().size();
    assertThat(achievements.run()).isEqualTo(new EvaluateAchievements.Result(0, 0));
    assertThat(store.dispatched()).hasSize(dispatched);
  }

  @Test
  void twoCompletionsOfOnePersonInOneTickGiveOneNotification() {
    achievements.run();
    put(confirmed("s1", "2026-10-12", M1));
    put(confirmed("s2", "2026-10-13", M2));

    assertThat(tick.run().completed()).isEqualTo(2);
    achievements.run();

    assertThat(store.lastNotified()).containsExactly("bia ACHIEVEMENT_UNLOCKED");
    assertThat(store.notifications().getLast().title())
        .isEqualTo("Nova conquista: Primeira substituição");
    assertThat(store.notifications().getLast().achievementCode()).isEqualTo("FIRST_SUBSTITUTION");
    assertThat(store.notifications().getLast().substitutionId()).isEqualTo("s1");
  }

  @Test
  void aFailedReadEvaluatesNobodyAndNeverFailsTheTick() {
    InMemorySubstitutionStore broken =
        new InMemorySubstitutionStore(academic::findTeacher) {
          @Override
          public List<UserId> findStaleAchievements(int limit) {
            throw new IllegalStateException("Firestore unavailable");
          }
        };

    assertThat(new EvaluateAchievements(broken, CLOCK).run())
        .isEqualTo(new EvaluateAchievements.Result(0, 0));
  }

  @Test
  void anInactiveUserIsEvaluatedButNeverNotified() {
    achievements.run();
    int notified = store.notifications().size();
    put(confirmed("s1", "2026-10-13", EVA, M1));
    tick.run();

    achievements.run();

    assertThat(store.achievements().get(EVA.id()).unlocked())
        .containsOnlyKeys(AchievementCode.FIRST_SUBSTITUTION);
    assertThat(store.achievements().get(EVA.id()).stale()).isFalse();
    assertThat(store.notifications()).hasSize(notified);
  }

  @Test
  void oneUserWhoseEvaluationFailsDoesNotStopTheOthers() {
    achievements.run();
    put(confirmed("s1", "2026-10-12", M1));
    put(confirmed("s2", "2026-10-13", DORA, M2));
    tick.run();
    store.unreadableEvents(new SubstitutionId("s1"));

    EvaluateAchievements.Result result = achievements.run();

    assertThat(result.evaluated()).isEqualTo(2);
    assertThat(store.achievements().get(BIA.id()).stale()).isTrue();
    assertThat(store.achievements().get(DORA.id()).unlocked())
        .containsKey(AchievementCode.FIRST_SUBSTITUTION);
  }

  @Test
  void anAdminCancellingACompletedOneLowersTheTotalButKeepsTheBadgeAndCompletingAgainSaysNothing() {
    achievements.run();
    Substitution four = confirmed("s1", "2026-10-12", M1, M2, M3, M4);
    put(four);
    put(confirmed("s2", "2026-10-13", M1));
    tick.run();
    achievements.run();
    assertThat(store.notifications().getLast().type())
        .isEqualTo(NotificationType.ACHIEVEMENT_UNLOCKED);
    assertThat(mine.get(AS_BIA).stored().level()).isEqualTo(AchievementLevel.BRONZE);
    int notified = store.notifications().size();

    put(inStatus(store.find(four.id()).orElseThrow(), SubstitutionStatus.CANCELLED, bia()));
    GetMyAchievements.View cancelled = mine.get(AS_BIA);
    assertThat(cancelled.tally().totalPeriods()).isEqualTo(1);
    assertThat(cancelled.tally().progress(AchievementCode.LEVEL_BRONZE))
        .isEqualTo(new AchievementProgress(1, 5));
    assertThat(cancelled.stored().level()).isEqualTo(AchievementLevel.BRONZE);
    put(inStatus(store.find(four.id()).orElseThrow(), SubstitutionStatus.CONFIRMED, bia()));
    tick.run();
    achievements.run();

    assertThat(store.notifications()).hasSize(notified);
    assertThat(mine.get(AS_BIA).tally().totalPeriods()).isEqualTo(5);
  }

  @Test
  void theEventsAreNotReadAgainOnceTheThreeAcceptanceOnesAreUnlocked() {
    achievements.run();
    Substitution rescued = confirmed("s1", "2026-10-13", M1);
    put(rescued);
    store.event(
        new SubstitutionEvent(
            rescued.id(),
            ANA.id(),
            null,
            SubstitutionEventType.SUBSTITUTE_CHANGED,
            "Substitute changed",
            Map.of(
                "from_status", "PENDING_SUBSTITUTE",
                "to_status", "WAITING_CONFIRMATION",
                "substitute_id", BIA.id().value()),
            Instant.parse("2026-10-13T10:00:00Z")));
    store.event(
        new SubstitutionEvent(
            rescued.id(),
            BIA.id(),
            null,
            SubstitutionEventType.SUBSTITUTE_ACCEPTED,
            "Substitute accepted",
            Map.of(),
            Instant.parse("2026-10-13T10:30:00Z")));
    tick.run();
    achievements.run();
    assertThat(store.achievements().get(BIA.id()).unlocked())
        .containsKeys(
            AchievementCode.LIFESAVER, AchievementCode.LAST_MINUTE, AchievementCode.QUICK_RESPONSE);
    List<SubstitutionId> reads = store.eventReads();

    put(confirmed("s9", "2026-10-13", M2));
    tick.run();
    achievements.run();

    assertThat(store.eventReads()).isEqualTo(reads);
  }

  @Test
  void theSheetMarksOnlyWhatIsUnlockedOnceAndTheGetIsTheUsersOwn() {
    confirmedByBia();
    tick.run();
    achievements.run();

    celebrate.celebrate(AS_BIA, List.of("FIRST_SUBSTITUTION", "FIRST_SUBSTITUTION", "PLANNER"));
    UserAchievements once = store.achievements().get(BIA.id());
    celebrate.celebrate(AS_BIA, List.of("FIRST_SUBSTITUTION"));

    assertThat(store.achievements().get(BIA.id())).isEqualTo(once);
    assertThat(once.unlocked().get(AchievementCode.FIRST_SUBSTITUTION).celebrated()).isTrue();
    assertThat(once.unlocked().get(AchievementCode.LAST_MINUTE).celebrated()).isFalse();
    assertThat(once.unlocked()).doesNotContainKey(AchievementCode.PLANNER);
    assertThat(mine.get(AS_ANA).stored().unlocked()).isEmpty();
    assertThat(mine.get(AS_BIA).tally().totalPeriods()).isEqualTo(1);
  }

  @Test
  void theSheetTakesOneToFourteenCodesOfTheEnum() {
    assertThatThrownBy(() -> celebrate.celebrate(AS_BIA, List.of()))
        .isInstanceOfSatisfying(
            DomainException.class,
            e -> assertThat(e.violations().getFirst().code()).isEqualTo(FieldErrorCode.REQUIRED));
    assertThatThrownBy(
            () -> celebrate.celebrate(AS_BIA, Collections.nCopies(15, "FIRST_SUBSTITUTION")))
        .isInstanceOfSatisfying(
            DomainException.class,
            e ->
                assertThat(e.violations().getFirst().code())
                    .isEqualTo(FieldErrorCode.INVALID_VALUE));
    assertThatThrownBy(() -> celebrate.celebrate(AS_BIA, List.of("PLANNER", "RANKING")))
        .isInstanceOfSatisfying(
            DomainException.class,
            e -> assertThat(e.violations().getFirst().field()).isEqualTo("codes[1]"));
  }

  private Substitution confirmedByBia() {
    Substitution waiting =
        create.create(
            AS_ANA,
            null,
            new NewSubstitution(
                null,
                PHYSICS_1.id().value(),
                WEDNESDAY,
                List.of(SECOND.id().value()),
                "Consulta",
                "ACTIVITY_APPLICATION",
                true,
                BIA.id().value(),
                null));
    return answer.accept(AS_BIA, waiting.id().value(), 1).substitution();
  }

  private static Substitution confirmed(String id, String date, TimeSlotSnapshot... slots) {
    return confirmed(id, date, BIA, slots);
  }

  private static Substitution confirmed(
      String id, String date, Teacher substitute, TimeSlotSnapshot... slots) {
    return inStatus(
        pending(id, new Person(ANA.id(), ANA.name()), CHEMISTRY_2, LocalDate.parse(date), slots),
        SubstitutionStatus.CONFIRMED,
        new Person(substitute.id(), substitute.name()));
  }

  private static Person bia() {
    return new Person(BIA.id(), BIA.name());
  }

  private void put(Substitution s) {
    store.inTransaction(
        tx -> {
          tx.save(s);
          return null;
        });
  }
}
