package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.slot;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy.Notice;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class StartingSoonTest {

  private final Substitution confirmed =
      inStatus(
          pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M3), SubstitutionStatus.CONFIRMED, MARIA);

  private static Substitution confirmedAt(Substitution s, Instant at) {
    return new Substitution(
        s.id(),
        s.requester(),
        s.substitute(),
        s.createdBy(),
        s.updatedById(),
        s.lesson(),
        s.date(),
        s.timeSlots(),
        s.justification(),
        s.type(),
        s.status(),
        s.activityDeclaredById(),
        s.activityDeclaredAt(),
        s.createdAt(),
        s.updatedAt(),
        s.version(),
        s.cancellation(),
        s.reopening(),
        new Confirmation(at, s.substitute()),
        s.review(),
        s.classSwap(),
        s.dependents(),
        s.reliesOnIds(),
        s.importJobId(),
        s.leave());
  }

  private static Instant at(LocalDate day, String time) {
    return day.atTime(java.time.LocalTime.parse(time)).atZone(CAMPUS).toInstant();
  }

  private static final Instant LONG_AGO = Instant.parse("2026-10-10T12:00:00Z");

  @Test
  void theSubstituteHearsOfItBetweenAnHourAndTheStart() {
    Substitution s = confirmedAt(confirmed, LONG_AGO);

    List<Notice> notices = NotificationPolicy.startingSoon(s, at(WEDNESDAY, "09:20"), CAMPUS);

    assertThat(notices)
        .singleElement()
        .satisfies(
            n -> {
              assertThat(n.to()).isEqualTo(MARIA.id());
              assertThat(n.type()).isEqualTo(NotificationType.SUBSTITUTION_STARTING_SOON);
              assertThat(n.title()).isEqualTo("Substituição daqui a cerca de 1 hora");
              assertThat(n.message()).isEqualTo("Qua, 14/10 · 10:20–11:10 · Química · 2º Ano");
            });
    assertThat(NotificationPolicy.startingSoon(s, at(WEDNESDAY, "10:19"), CAMPUS)).hasSize(1);
    assertThat(NotificationPolicy.startingSoon(s, at(WEDNESDAY, "09:19"), CAMPUS)).isEmpty();
    assertThat(NotificationPolicy.startingSoon(s, at(WEDNESDAY, "10:20"), CAMPUS)).isEmpty();
  }

  @Test
  void nothingForAnEarlyLessonARecentConfirmationOrOneNotConfirmed() {
    Substitution early =
        confirmedAt(
            inStatus(
                pending("s2", JOAO, CHEMISTRY_2, WEDNESDAY, slot("e1", "1º", "07:45", "08:20", 1)),
                SubstitutionStatus.CONFIRMED,
                MARIA),
            LONG_AGO);
    Substitution justConfirmed = confirmedAt(confirmed, at(WEDNESDAY, "09:10"));
    Substitution waiting =
        inStatus(
            pending("s3", JOAO, CHEMISTRY_2, WEDNESDAY, M3),
            SubstitutionStatus.WAITING_CONFIRMATION,
            MARIA);

    assertThat(NotificationPolicy.startingSoon(early, at(WEDNESDAY, "07:00"), CAMPUS)).isEmpty();
    assertThat(NotificationPolicy.startingSoon(justConfirmed, at(WEDNESDAY, "09:24"), CAMPUS))
        .isEmpty();
    assertThat(NotificationPolicy.startingSoon(justConfirmed, at(WEDNESDAY, "09:25"), CAMPUS))
        .hasSize(1);
    assertThat(NotificationPolicy.startingSoon(waiting, at(WEDNESDAY, "09:30"), CAMPUS)).isEmpty();
  }

  @Test
  void inASwapEachTeacherHearsOfTheLessonTheyGiveInTheOthersPlace() {
    Substitution s =
        confirmedAt(
            inStatus(
                swap("s4", CHEMISTRY_2, WEDNESDAY, MARIA_ON_FRIDAY, M1),
                SubstitutionStatus.CONFIRMED,
                MARIA),
            LONG_AGO);

    assertThat(NotificationPolicy.startingSoon(s, at(WEDNESDAY, "07:40"), CAMPUS))
        .singleElement()
        .satisfies(
            n -> {
              assertThat(n.to()).isEqualTo(MARIA.id());
              assertThat(n.title()).isEqualTo("Troca de aula daqui a cerca de 1 hora");
              assertThat(n.message())
                  .isEqualTo(
                      "Você dá a aula de João Silva · Qua, 14/10 · 08:20–09:10 · Matemática · 2º Ano");
            });
    assertThat(NotificationPolicy.startingSoon(s, at(FRIDAY, "09:40"), CAMPUS))
        .singleElement()
        .satisfies(
            n -> {
              assertThat(n.to()).isEqualTo(JOAO.id());
              assertThat(n.message())
                  .isEqualTo(
                      "Você dá a aula de Maria Souza · Sex, 16/10 · 10:20–11:10 · Química · 2º Ano");
            });
  }
}
