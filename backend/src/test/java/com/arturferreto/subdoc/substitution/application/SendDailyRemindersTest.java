package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SendDailyRemindersTest {

  private static final String NEXT_WEDNESDAY = "2026-10-21";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN);
  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_BIA = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();

  private final AtomicInteger failures = new AtomicInteger();

  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher) {
        @Override
        public <T> T inTransaction(Function<SubstitutionTransaction, T> work) {
          if (failures.getAndUpdate(left -> Math.max(0, left - 1)) > 0) {
            throw new IllegalStateException("test: Firestore unavailable");
          }
          return super.inTransaction(work);
        }
      };
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final AnswerSubstitution answer = new AnswerSubstitution(store, academic, CLOCK);
  private final SendDailyReminders reminders = new SendDailyReminders(store, academic, CLOCK);

  private static Teacher teacher(String id, String name, Role role) {
    return new Teacher(new UserId(id), name, role, true, 1);
  }

  @BeforeEach
  void seed() {
    academic.add(COURSE);
    academic.add(FIRST_YEAR);
    academic.add(PHYSICS);
    academic.add(PHYSICS_1);
    academic.add(SECOND);
    List.of(ANA, BIA, DORA).forEach(academic::add);
    academic.add(new Teacher(JOAO.id(), JOAO.name(), Role.TEACHER, true, 1));
    academic.add(new Teacher(MARIA.id(), MARIA.name(), Role.TEACHER, true, 1));
    List.of(ANA, BIA, DORA).forEach(t -> store.name(t.id(), t.name()));
    academic.add(lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
  }

  private Substitution anaWithBia() {
    return create.create(
        AS_ANA,
        null,
        new NewSubstitution(
            null,
            PHYSICS_1.id().value(),
            NEXT_WEDNESDAY,
            List.of(SECOND.id().value()),
            "Consulta",
            "ACTIVITY_APPLICATION",
            true,
            BIA.id().value(),
            null));
  }

  private List<String> reminded() {
    return store.notifications().stream()
        .filter(n -> n.type() == NotificationType.DAILY_REMINDER)
        .map(n -> n.userId().value() + " " + n.substitutionId())
        .toList();
  }

  @Test
  void theRequesterAndTheSubstituteOfAConfirmedOneOnceADay() {
    Substitution waiting = anaWithBia();
    LocalDate day = LocalDate.parse(NEXT_WEDNESDAY);

    assertThat(reminders.send(day).created()).isZero();
    answer.accept(AS_BIA, waiting.id().value(), 1);

    assertThat(reminders.send(day)).isEqualTo(new SendDailyReminders.Sent(2, true));
    assertThat(reminded())
        .containsExactly("ana " + waiting.id().value(), "bia " + waiting.id().value());
    assertThat(store.notifications().getLast().id())
        .isEqualTo(Notification.reminderId(waiting.id().value(), day, BIA.id()));
    assertThat(reminders.send(day).created()).isZero();
    assertThat(reminded()).hasSize(2);
  }

  @Test
  void aDayWhoseTimeRanOutIsIncompleteAndTheRetrySendsTheRest() {
    Substitution waiting = anaWithBia();
    answer.accept(AS_BIA, waiting.id().value(), 1);
    LocalDate day = LocalDate.parse(NEXT_WEDNESDAY);

    assertThat(new SendDailyReminders(store, academic, CLOCK, Duration.ZERO).send(day))
        .isEqualTo(new SendDailyReminders.Sent(0, false));
    assertThat(reminders.send(day)).isEqualTo(new SendDailyReminders.Sent(2, true));
  }

  @Test
  void aFailedReminderLeavesTheDayIncomplete() {
    Substitution waiting = anaWithBia();
    answer.accept(AS_BIA, waiting.id().value(), 1);
    LocalDate day = LocalDate.parse(NEXT_WEDNESDAY);
    failures.set(1);

    assertThat(reminders.send(day)).isEqualTo(new SendDailyReminders.Sent(0, false));
    assertThat(reminders.send(day)).isEqualTo(new SendDailyReminders.Sent(2, true));
  }

  @Test
  void notOnADayWithoutLessons() {
    Substitution waiting = anaWithBia();
    answer.accept(AS_BIA, waiting.id().value(), 1);
    academic.add(
        CalendarEvent.create(
            new CalendarEventId("e1"),
            "HOLIDAY",
            NEXT_WEDNESDAY,
            NEXT_WEDNESDAY,
            "Feriado",
            null,
            DORA.id(),
            NOW));

    assertThat(reminders.send(LocalDate.parse(NEXT_WEDNESDAY)))
        .isEqualTo(new SendDailyReminders.Sent(0, true));
    assertThat(reminded()).isEmpty();
  }

  @Test
  void aSwapRemindsBothTeachersOnEachOfItsDays() {
    Substitution confirmedSwap =
        inStatus(
            swap("s1", CHEMISTRY_2, LocalDate.parse("2026-10-14"), MARIA_ON_FRIDAY, M1),
            SubstitutionStatus.CONFIRMED,
            MARIA);
    store.inTransaction(
        tx -> {
          tx.save(confirmedSwap);
          return null;
        });

    assertThat(reminders.send(LocalDate.parse("2026-10-14")).created()).isEqualTo(2);
    assertThat(reminders.send(FRIDAY).created()).isEqualTo(2);
    assertThat(reminded()).containsExactly("joao s1", "maria s1", "joao s1", "maria s1");
  }
}
