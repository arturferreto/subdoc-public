package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class VolunteerTransitionsTest {

  private static final Instant BEFORE_THE_LESSON = Instant.parse("2026-10-14T11:00:00Z");

  private static final Instant AT_THE_START = Instant.parse("2026-10-14T11:20:00Z");

  private final Substitution pending = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1);

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  @Test
  void whoVolunteersBecomesTheConfirmedSubstitute() {
    Substitution after = pending.volunteer(MARIA, BEFORE_THE_LESSON, CAMPUS);

    assertThat(after.status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(after.substitute()).isEqualTo(MARIA);
    assertThat(after.confirmation()).isEqualTo(new Confirmation(BEFORE_THE_LESSON, MARIA));
    assertThat(after.updatedById()).isEqualTo(MARIA.id());
    assertThat(after.version()).isEqualTo(pending.version() + 1);
    assertThat(after.lockEntries()).allMatch(LockEntry::confirmed);
    assertThat(after.activityDeclaredById()).isEqualTo(pending.activityDeclaredById());

    SubstitutionEvent event = SubstitutionEvent.volunteered(pending, after);
    assertThat(event.type()).isEqualTo(SubstitutionEventType.SUBSTITUTE_VOLUNTEERED);
    assertThat(event.userId()).isEqualTo(MARIA.id());
    assertThat(event.actingForId()).isNull();
    assertThat(event.metadata())
        .containsEntry("from_status", "PENDING_SUBSTITUTE")
        .containsEntry("to_status", "CONFIRMED")
        .containsEntry("substitute_id", "maria");
  }

  @Test
  void onlyAPendingNonSwapLessonThatHasNotStartedTakesAVolunteer() {
    Substitution waiting = inStatus(pending, SubstitutionStatus.WAITING_CONFIRMATION, MARIA);
    Substitution brokenSwap =
        swap("s2", CHEMISTRY_2, WEDNESDAY, MARIA_ON_FRIDAY, M1)
            .decline(MARIA, false, "x", BEFORE_THE_LESSON)
            .substitution();

    assertCode(
        () -> waiting.volunteer(ADMIN, BEFORE_THE_LESSON, CAMPUS),
        ProblemCode.INVALID_STATUS_TRANSITION);
    assertCode(
        () -> brokenSwap.volunteer(ADMIN, BEFORE_THE_LESSON, CAMPUS),
        ProblemCode.INVALID_STATUS_TRANSITION);
    assertCode(
        () -> pending.volunteer(JOAO, BEFORE_THE_LESSON, CAMPUS),
        ProblemCode.SUBSTITUTE_NOT_ELIGIBLE);
    assertCode(() -> pending.volunteer(MARIA, AT_THE_START, CAMPUS), ProblemCode.DATE_IN_PAST);

    assertThat(pending.canVolunteer(MARIA.id(), false, BEFORE_THE_LESSON, CAMPUS)).isTrue();
    assertThat(pending.canVolunteer(JOAO.id(), false, BEFORE_THE_LESSON, CAMPUS)).isFalse();
    assertThat(pending.canVolunteer(ADMIN.id(), true, BEFORE_THE_LESSON, CAMPUS)).isFalse();
    assertThat(pending.canVolunteer(MARIA.id(), false, AT_THE_START, CAMPUS)).isFalse();
    assertThat(waiting.canVolunteer(ADMIN.id(), false, BEFORE_THE_LESSON, CAMPUS)).isFalse();
    assertThat(brokenSwap.canVolunteer(ADMIN.id(), false, BEFORE_THE_LESSON, CAMPUS)).isFalse();
  }

  @Test
  void row35TellsTheRequesterAndEveryAdmin() {
    Substitution after = pending.volunteer(MARIA, BEFORE_THE_LESSON, CAMPUS);

    assertThat(NotificationPolicy.volunteered(after))
        .extracting(
            NotificationPolicy.Notice::to,
            NotificationPolicy.Notice::type,
            NotificationPolicy.Notice::title,
            NotificationPolicy.Notice::message)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(
                JOAO.id(),
                NotificationType.SUBSTITUTE_VOLUNTEERED,
                "Maria Souza vai substituir a sua aula",
                "Qua, 14/10 · 08:20–09:10 · Química · 2º Ano"),
            org.assertj.core.groups.Tuple.tuple(
                null,
                NotificationType.SUBSTITUTE_VOLUNTEERED,
                "Maria Souza vai substituir a aula de João Silva",
                "Qua, 14/10 · 08:20–09:10 · Química · 2º Ano"));
  }
}
