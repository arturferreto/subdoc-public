package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M4;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class SubstitutionTest {

  @Test
  void row1CreatesWithoutSubstituteInPendingSubstitute() {
    Substitution created = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1);

    assertThat(created.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(created.substitute()).isNull();
    assertThat(created.version()).isEqualTo(1);
    assertThat(created.createdBy()).isEqualTo(JOAO);
    assertThat(created.activityDeclaredById()).isEqualTo(JOAO.id());
    assertThat(created.activityDeclaredAt()).isEqualTo(NOW);
    SubstitutionEvent event = SubstitutionEvent.created(created);
    assertThat(event.type()).isEqualTo(SubstitutionEventType.CREATED);
    assertThat(event.userId()).isEqualTo(JOAO.id());
    assertThat(event.metadata()).containsEntry("to_status", "PENDING_SUBSTITUTE");
  }

  @Test
  void anAdminCreatesOnBehalfAndMakesTheDeclaration() {
    Substitution created =
        Substitution.create(
            new SubstitutionId("s1"),
            JOAO,
            ADMIN,
            CHEMISTRY_2,
            WEDNESDAY,
            List.of(M1),
            Justification.of("Escrita pelo ADMIN"),
            SubstitutionType.ACTIVITY_APPLICATION,
            true,
            NOW);

    assertThat(created.requester()).isEqualTo(JOAO);
    assertThat(created.createdBy()).isEqualTo(ADMIN);
    assertThat(created.updatedById()).isEqualTo(ADMIN.id());
    assertThat(created.activityDeclaredById()).isEqualTo(ADMIN.id());
    assertThat(created.participantIds()).containsExactly(JOAO.id());
  }

  @Test
  void activityApplicationRequiresTheDeclaration() {
    assertThatThrownBy(
            () ->
                Substitution.create(
                    new SubstitutionId("s1"),
                    JOAO,
                    JOAO,
                    CHEMISTRY_2,
                    WEDNESDAY,
                    List.of(M1),
                    Justification.of("x"),
                    SubstitutionType.ACTIVITY_APPLICATION,
                    false,
                    NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(
                        tuple(
                            "has_activity_declaration",
                            FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED)));
  }

  @Test
  void multipleTimeSlotsAreSortedAndMayBeNonConsecutive() {
    Substitution created = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M4, M1, M2);

    assertThat(created.timeSlots()).containsExactly(M1, M2, M4);
    assertThat(created.range().start()).isEqualTo(LocalTime.parse("08:20"));
    assertThat(created.range().end()).isEqualTo(LocalTime.parse("12:00"));
  }

  @Test
  void aTimeSlotCannotRepeat() {
    assertThatThrownBy(() -> pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1, M1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void completesAtTheEndOfTheLastTimeSlotInSaoPaulo() {
    Substitution created = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1, M4);

    assertThat(created.completesAt(CAMPUS)).isEqualTo(Instant.parse("2026-10-14T15:00:00Z"));
  }

  @Test
  void theWeekStartsOnTheMondayOfTheDate() {
    assertThat(pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1).weekStarts())
        .containsExactly(LocalDate.parse("2026-10-12"));
    assertThat(pending("s1", JOAO, CHEMISTRY_2, LocalDate.parse("2026-10-12"), M1).weekStarts())
        .containsExactly(LocalDate.parse("2026-10-12"));
  }

  @Test
  void theReadersOfTheJustificationAreExactlyTheParticipants() {
    Substitution created = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1);

    assertThat(created.readerIds()).isEqualTo(created.participantIds());
    assertThat(created.canReadJustification(JOAO.id(), false)).isTrue();
    assertThat(created.canReadJustification(new UserId("other"), false)).isFalse();
    assertThat(created.canReadJustification(new UserId("other"), true)).isTrue();
  }

  @Test
  void holdsTheRequesterAndClassLocksOfEachTimeSlot() {
    Substitution created = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1, M2);

    assertThat(created.lockEntries())
        .extracting(LockEntry::role, LockEntry::timeSlotId, LockEntry::confirmed)
        .containsExactlyInAnyOrder(
            tuple(LockRole.REQUESTER, M1.timeSlotId(), false),
            tuple(LockRole.REQUESTER, M2.timeSlotId(), false),
            tuple(LockRole.CLASS, M1.timeSlotId(), false),
            tuple(LockRole.CLASS, M2.timeSlotId(), false));
    assertThat(created.lockIds())
        .containsExactlyInAnyOrder("teacher_joao_2026-10-14", "class_c2_2026-10-14");
    assertThat(created.emptyLocks())
        .extracting(ScheduleLock::id)
        .containsExactlyElementsOf(created.lockIds());
  }
}
