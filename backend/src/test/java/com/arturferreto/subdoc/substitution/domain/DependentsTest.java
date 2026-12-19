package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M4;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class DependentsTest {

  private static final Instant LATER = NOW.plusSeconds(60);
  private static final LocalDate NEXT_WEDNESDAY = WEDNESDAY.plusWeeks(1);
  private static final LocalDate NEXT_FRIDAY = FRIDAY.plusWeeks(1);
  private static final Person CID = new Person(new UserId("cid"), "Cid Moura");

  private static final DependentRef MARIAS =
      new DependentRef(
          new SubstitutionId("s2"),
          MARIA.id(),
          MARIA.name(),
          new UserId("ana"),
          "Ana Lima",
          MARIA.id(),
          MARIA.name(),
          NEXT_FRIDAY,
          M3.range(),
          "1º Ano",
          SubstitutionStatus.WAITING_CONFIRMATION,
          ScheduleSide.SWAP);

  private final Substitution waiting =
      swap(
          "s1",
          CHEMISTRY_2,
          NEXT_WEDNESDAY,
          new ClassSwap(MARIA, MATH_2, NEXT_FRIDAY, List.of(M3)),
          M1);
  private final Substitution confirmed =
      waiting.accept(MARIA, false, NOW).withDependents(List.of(MARIAS));

  private static Changes changes(
      LocalDate date, Patch<Person> substitute, SubstitutionType type, Patch<ClassSwap> side) {
    return new Changes(null, date, null, null, substitute, type, side);
  }

  @Test
  void rows17And18NobodyCancelsIt() {
    assertBlocked(() -> confirmed.cancel(JOAO, false, "Mudou a agenda", LATER));
    assertBlocked(
        () ->
            inStatus(confirmed, SubstitutionStatus.COMPLETED, MARIA)
                .cancel(ADMIN, true, "Registro errado", LATER));
  }

  @Test
  void row16TheSwapTeacherDoesNotWithdraw() {
    assertBlocked(() -> confirmed.withdraw(MARIA, "Imprevisto", LATER, CAMPUS));
  }

  @Test
  void row15EvenADeclineIsRefused() {
    assertBlocked(
        () -> waiting.withDependents(List.of(MARIAS)).decline(MARIA, false, "Tenho banca", LATER));
  }

  @Test
  void rows4To10NoRelevantEditNorAnotherSwapTeacher() {
    ClassSwap cids = new ClassSwap(CID, MATH_2, NEXT_FRIDAY, List.of(M4));

    assertBlocked(
        () ->
            confirmed.edit(
                JOAO, false, changes(null, Patch.absent(), null, Patch.of(cids)), false, LATER));
    assertBlocked(
        () ->
            confirmed.edit(
                JOAO, false, changes(null, Patch.of(null), null, Patch.absent()), false, LATER));
    assertBlocked(
        () ->
            confirmed.edit(
                JOAO,
                false,
                changes(NEXT_WEDNESDAY.plusDays(1), Patch.absent(), null, Patch.absent()),
                false,
                LATER));
    assertBlocked(
        () ->
            confirmed.edit(
                JOAO,
                false,
                changes(
                    null, Patch.absent(), SubstitutionType.ACTIVITY_APPLICATION, Patch.absent()),
                true,
                LATER));
  }

  @Test
  void row19NotEvenAnAdminOnACompletedOne() {
    Substitution completed = inStatus(confirmed, SubstitutionStatus.COMPLETED, MARIA);

    assertBlocked(
        () ->
            completed.edit(
                ADMIN,
                true,
                changes(NEXT_WEDNESDAY.plusDays(1), Patch.absent(), null, Patch.absent()),
                false,
                LATER));
  }

  @Test
  void row12TheJustificationStaysFree() {
    Edited edited =
        confirmed.edit(
            JOAO,
            false,
            new Changes(null, null, null, Justification.of("Congresso adiado")),
            false,
            LATER);

    assertThat(edited.after().justification().value()).isEqualTo("Congresso adiado");
    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(edited.after().dependents()).containsExactly(MARIAS);
  }

  @Test
  void rows24To27TheBadgesAndTheCascadeAreNotCommandsOnTheSwap() {
    assertThat(confirmed.flagged(ReviewReasonCode.NON_SCHOOL_DAY, LATER).review()).isNotNull();
    assertThat(confirmed.substituteDeactivated(ADMIN.id(), LATER).status())
        .isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(confirmed.requesterDeactivated(ADMIN.id(), LATER).status())
        .isEqualTo(SubstitutionStatus.CANCELLED);
  }

  @Test
  void theIndexIsATechnicalWriteThatKeepsTheVersion() {
    Substitution pruned = confirmed.withDependents(List.of());

    assertThat(pruned.version()).isEqualTo(confirmed.version());
    assertThat(pruned.updatedAt()).isEqualTo(confirmed.updatedAt());
    assertThat(pruned.cancel(JOAO, false, "Mudou a agenda", LATER).status())
        .isEqualTo(SubstitutionStatus.CANCELLED);
    assertThat(confirmed.withReliance(List.of(new SubstitutionId("s0"))).version())
        .isEqualTo(confirmed.version());
  }

  private static void assertBlocked(ThrowingCallable command) {
    assertThatThrownBy(command)
        .isInstanceOfSatisfying(
            DependentSubstitutionException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.DEPENDENT_SUBSTITUTION_EXISTS);
              @SuppressWarnings("unchecked")
              List<Map<String, Object>> conflicts =
                  (List<Map<String, Object>>) ex.extensions().get("conflicts");
              assertThat(conflicts)
                  .singleElement()
                  .satisfies(
                      item -> {
                        assertThat(item)
                            .containsEntry("code", "DEPENDENT_SUBSTITUTION")
                            .containsEntry("conflicting_substitution_id", "s2")
                            .containsEntry("teacher_name", MARIA.name())
                            .containsEntry("date", NEXT_FRIDAY.toString())
                            .containsEntry("start_time", "10:20")
                            .containsEntry("side", "SWAP");
                      });
            });
  }
}
