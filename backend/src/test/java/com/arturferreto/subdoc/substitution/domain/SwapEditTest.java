package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M4;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class SwapEditTest {

  private static final Instant LATER = NOW.plusSeconds(60);
  private static final Person CID = new Person(new UserId("cid"), "Cid Moura");
  private static final ClassSwap CID_ON_FRIDAY = new ClassSwap(CID, MATH_2, FRIDAY, List.of(M4));

  private final Substitution waiting = swap("s1", CHEMISTRY_2, WEDNESDAY, MARIA_ON_FRIDAY, M1);
  private final Substitution confirmed = waiting.accept(MARIA, false, NOW);

  private static Changes side(ClassSwap side) {
    return new Changes(null, null, null, null, Patch.absent(), null, Patch.of(side));
  }

  @Test
  void row3ASwapWithoutItsSideGetsANewTeacherAndLesson() {
    Substitution declined = waiting.decline(MARIA, false, "Tenho banca", NOW).substitution();

    Edited edited = declined.edit(JOAO, false, side(CID_ON_FRIDAY), false, LATER);

    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(edited.after().substitute()).isEqualTo(CID);
    assertThat(edited.after().classSwap()).isEqualTo(CID_ON_FRIDAY);
    assertThat(edited.substituteChanged()).isTrue();
    assertThat(SubstitutionEvent.edited(edited))
        .extracting(SubstitutionEvent::type)
        .containsExactly(SubstitutionEventType.SUBSTITUTE_CHANGED);
  }

  @Test
  void row4AnotherSwapTeacherReplacesTheWholeSwapSide() {
    Edited edited = confirmed.edit(JOAO, false, side(CID_ON_FRIDAY), false, LATER);

    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(edited.after().substitute()).isEqualTo(CID);
    assertThat(edited.after().confirmation()).isNull();
    assertThat(edited.requiresReconfirmation()).isTrue();
    assertThat(edited.after().readerIds()).containsExactly(JOAO.id(), CID.id());
    assertThat(SubstitutionEvent.edited(edited))
        .extracting(SubstitutionEvent::type)
        .containsExactly(
            SubstitutionEventType.SUBSTITUTE_CHANGED,
            SubstitutionEventType.RECONFIRMATION_REQUIRED);
  }

  @Test
  void row5RemovingTheSwapTeacherUndoesTheSwapSide() {
    Edited edited =
        confirmed.edit(
            JOAO,
            false,
            new Changes(null, null, null, null, Patch.of(null), null, Patch.absent()),
            false,
            LATER);

    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(edited.after().classSwap()).isNull();
    assertThat(edited.after().type()).isEqualTo(SubstitutionType.CLASS_SWAP);
    assertThat(edited.after().lockEntries()).noneMatch(e -> e.side() == ScheduleSide.SWAP);
  }

  @Test
  void row7AChangeOfTheSwapLessonIsRelevantAndAsksForANewAcceptance() {
    ClassSwap later = new ClassSwap(MARIA, MATH_2, FRIDAY.plusDays(7), List.of(M3));

    Edited edited = confirmed.edit(JOAO, false, side(later), false, LATER);

    assertThat(edited.changedFields()).containsExactly("class_swap");
    assertThat(edited.substituteChanged()).isFalse();
    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(edited.requiresReconfirmation()).isTrue();
    assertThat(edited.after().weekStarts()).hasSize(2);
  }

  @Test
  void m5_3AnEditOfTheOriginalLessonThatBreaksTheSwapIsRefused() {
    Substitution twoSlots =
        swap(
            "s2",
            CHEMISTRY_2,
            WEDNESDAY,
            new ClassSwap(MARIA, MATH_2, FRIDAY, List.of(M3, M4)),
            M1,
            M2);

    assertSwapRule(
        () -> twoSlots.edit(JOAO, false, new Changes(null, null, List.of(M1), null), false, LATER),
        FieldErrorCode.SWAP_TOO_MANY_TIME_SLOTS);
    assertSwapRule(
        () ->
            waiting.edit(
                JOAO, false, new Changes(null, FRIDAY.plusDays(1), null, null), false, LATER),
        FieldErrorCode.SWAP_DATE_BEFORE_ORIGINAL);
    Edited composite =
        waiting.edit(
            JOAO,
            false,
            new Changes(
                null,
                WEDNESDAY.plusDays(7),
                null,
                null,
                Patch.absent(),
                null,
                Patch.of(new ClassSwap(MARIA, MATH_2, FRIDAY.plusDays(7), List.of(M3)))),
            false,
            LATER);
    assertThat(composite.changedFields()).containsExactly("substitution_date", "class_swap");
  }

  @Test
  void row8FromSwapToActivityTheSwapTeacherStaysAsTheSubstitute() {
    Changes toActivity =
        new Changes(
            null, null, null, null, Patch.absent(), SubstitutionType.ACTIVITY_APPLICATION, null);

    assertThatThrownBy(() -> confirmed.edit(JOAO, false, toActivity, false, LATER))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::code)
                    .containsExactly(FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED));
    Edited edited = confirmed.edit(JOAO, false, toActivity, true, LATER);

    assertThat(edited.after().type()).isEqualTo(SubstitutionType.ACTIVITY_APPLICATION);
    assertThat(edited.after().classSwap()).isNull();
    assertThat(edited.after().substitute()).isEqualTo(MARIA);
    assertThat(edited.after().activityDeclaredById()).isEqualTo(JOAO.id());
    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(edited.changedFields()).containsExactly("substitution_type");
    assertThat(edited.requiresReconfirmation()).isTrue();
  }

  @Test
  void row9FromActivityToSwapTheSwapTeacherBecomesTheSubstitute() {
    Substitution activity =
        inStatus(
            pending("s3", JOAO, CHEMISTRY_2, WEDNESDAY, M1), SubstitutionStatus.CONFIRMED, CID);
    Changes toSwap =
        new Changes(
            null,
            null,
            null,
            null,
            Patch.absent(),
            SubstitutionType.CLASS_SWAP,
            Patch.of(MARIA_ON_FRIDAY));

    Edited edited = activity.edit(JOAO, false, toSwap, false, LATER);

    assertThat(edited.after().type()).isEqualTo(SubstitutionType.CLASS_SWAP);
    assertThat(edited.after().substitute()).isEqualTo(MARIA);
    assertThat(edited.after().activityDeclaredById()).isNull();
    assertThat(edited.substituteChanged()).isTrue();
    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    Changes withoutSide =
        new Changes(
            null, null, null, null, Patch.absent(), SubstitutionType.CLASS_SWAP, Patch.absent());
    assertThatThrownBy(() -> activity.edit(JOAO, false, withoutSide, false, LATER))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(
                            "class_swap", FieldErrorCode.REQUIRED)));
  }

  @Test
  void row19AnAdminEditOfACompletedSwapAsksForANewAcceptance() {
    Substitution completed = inStatus(waiting, SubstitutionStatus.COMPLETED, MARIA);

    Edited edited =
        completed.edit(
            ADMIN, true, side(new ClassSwap(MARIA, MATH_2, FRIDAY, List.of(M4))), false, LATER);

    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(edited.requiresReconfirmation()).isTrue();
  }

  @Test
  void aBadgeOfTheSwapSideLeavesWithTheSwapTeacher() {
    Substitution flagged =
        confirmed.flagged(ReviewReasonCode.NON_SCHOOL_DAY, ScheduleSide.SWAP, NOW);

    assertThat(flagged.review().side()).isEqualTo(ScheduleSide.SWAP);
    assertThat(
            flagged
                .withdraw(
                    MARIA,
                    "Fiquei doente",
                    Instant.parse("2026-10-14T11:00:00Z"),
                    SubstitutionFixtures.CAMPUS)
                .substitution()
                .review())
        .isNull();
    assertThat(flagged.flagged(ReviewReasonCode.NON_SCHOOL_DAY, ScheduleSide.MAIN, LATER).review())
        .isEqualTo(new Review(ReviewReasonCode.NON_SCHOOL_DAY, ScheduleSide.MAIN, LATER));
  }

  private static void assertSwapRule(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable call, FieldErrorCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.SWAP_RULE_VIOLATION);
              assertThat(ex.violations()).extracting(FieldViolation::code).contains(code);
            });
  }
}
