package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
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
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.slot;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

class SwapTransitionsTest {

  private static final Instant LATER = NOW.plusSeconds(60);

  private final Substitution waiting = swap("s1", CHEMISTRY_2, WEDNESDAY, MARIA_ON_FRIDAY, M1);

  @Test
  void row2ASwapWaitsForTheSwapTeacher() {
    assertThat(waiting.type()).isEqualTo(SubstitutionType.CLASS_SWAP);
    assertThat(waiting.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(waiting.classSwap()).isEqualTo(MARIA_ON_FRIDAY);
    assertThat(waiting.substitute()).isEqualTo(MARIA);
    assertThat(waiting.activityDeclaredById()).isNull();
    assertThat(waiting.participantIds()).containsExactly(JOAO.id(), MARIA.id());
    assertThat(waiting.readerIds()).isEqualTo(waiting.participantIds());
  }

  @Test
  void itHoldsBothSidesWithTheOfferingTaughtAtEachTime() {
    assertThat(waiting.lockEntries())
        .extracting(
            LockEntry::side,
            LockEntry::role,
            LockEntry::teacherId,
            LockEntry::subjectOfferingId,
            LockEntry::confirmed)
        .containsExactlyInAnyOrder(
            tuple(
                ScheduleSide.MAIN, LockRole.REQUESTER, JOAO.id(), CHEMISTRY_2.offeringId(), false),
            tuple(ScheduleSide.MAIN, LockRole.CLASS, JOAO.id(), MATH_2.offeringId(), false),
            tuple(ScheduleSide.MAIN, LockRole.SUBSTITUTE, MARIA.id(), MATH_2.offeringId(), false),
            tuple(
                ScheduleSide.SWAP,
                LockRole.SWAP_REQUESTER,
                JOAO.id(),
                CHEMISTRY_2.offeringId(),
                false),
            tuple(ScheduleSide.SWAP, LockRole.SWAP_ABSENT, MARIA.id(), MATH_2.offeringId(), false),
            tuple(ScheduleSide.SWAP, LockRole.CLASS, JOAO.id(), CHEMISTRY_2.offeringId(), false));
    assertThat(waiting.lockIds())
        .containsExactlyInAnyOrder(
            "teacher_joao_2026-10-14",
            "class_c2_2026-10-14",
            "teacher_maria_2026-10-14",
            "teacher_joao_2026-10-16",
            "teacher_maria_2026-10-16",
            "class_c2_2026-10-16");
    assertThat(waiting.emptyLocks())
        .extracting(ScheduleLock::id, ScheduleLock::date)
        .contains(tuple("class_c2_2026-10-16", FRIDAY), tuple("teacher_maria_2026-10-16", FRIDAY));
  }

  @Test
  void itEndsAfterTheLaterSideAndShowsInBothWeeks() {
    assertThat(waiting.completesAt(CAMPUS)).isEqualTo(Instant.parse("2026-10-16T14:10:00Z"));
    assertThat(waiting.startsAt(CAMPUS)).isEqualTo(Instant.parse("2026-10-14T11:20:00Z"));
    assertThat(waiting.weekStarts()).containsExactly(LocalDate.parse("2026-10-12"));

    ClassSwap nextWeek = new ClassSwap(MARIA, MATH_2, FRIDAY.plusDays(7), List.of(M3));
    assertThat(swap("s2", CHEMISTRY_2, WEDNESDAY, nextWeek, M1).weekStarts())
        .containsExactly(LocalDate.parse("2026-10-12"), LocalDate.parse("2026-10-19"));
  }

  @Test
  void theSwapSideFollowsTheRulesOfM03() {
    LessonRef otherClass =
        new LessonRef(
            new SubjectOfferingId("c3__math"),
            MATH_2.courseId(),
            MATH_2.courseName(),
            MATH_2.courseAcronym(),
            new ClassId("c3"),
            "3º Ano",
            2026,
            null,
            MATH_2.subjectId(),
            MATH_2.subjectName());

    assertThat(violations(new ClassSwap(MARIA, otherClass, FRIDAY, List.of(M3)), M1))
        .containsExactly(
            tuple("class_swap.swap_subject_offering_id", FieldErrorCode.SWAP_DIFFERENT_CLASS));
    assertThat(violations(new ClassSwap(MARIA, MATH_2, FRIDAY, List.of(M3, M4)), M1))
        .containsExactly(
            tuple("class_swap.swap_time_slot_ids", FieldErrorCode.SWAP_TOO_MANY_TIME_SLOTS));
    TimeSlotSnapshot longer = slot("long", "Aula dupla", "10:20", "12:00", 9);
    assertThat(violations(new ClassSwap(MARIA, MATH_2, FRIDAY, List.of(longer)), M1)).isEmpty();
    assertThat(violations(new ClassSwap(MARIA, MATH_2, WEDNESDAY.minusDays(1), List.of(M3)), M1))
        .containsExactly(tuple("class_swap.swap_date", FieldErrorCode.SWAP_DATE_BEFORE_ORIGINAL));
  }

  @Test
  void theSwapLessonIsAtMostFourWeeksAway() {
    assertThat(violations(new ClassSwap(MARIA, MATH_2, WEDNESDAY.plusDays(27), List.of(M3)), M1))
        .isEmpty();
    assertThat(violations(new ClassSwap(MARIA, MATH_2, WEDNESDAY.plusDays(28), List.of(M3)), M1))
        .containsExactly(tuple("class_swap.swap_date", FieldErrorCode.SWAP_DATE_TOO_FAR));
  }

  @Test
  void onTheSameDayTheTwoLessonsDoNotOverlap() {
    assertThat(violations(new ClassSwap(MARIA, MATH_2, WEDNESDAY, List.of(M3)), M1)).isEmpty();
    assertThat(violations(new ClassSwap(MARIA, MATH_2, WEDNESDAY, List.of(M2)), M1, M2))
        .containsExactly(
            tuple("class_swap.swap_time_slot_ids", FieldErrorCode.SWAP_OVERLAPS_ORIGINAL));
  }

  @Test
  void everyBrokenRuleComesInOneAnswer() {
    ClassSwap broken = new ClassSwap(MARIA, MATH_2, WEDNESDAY.minusDays(1), List.of(M3, M4));

    assertThat(violations(broken, M1))
        .containsExactlyInAnyOrder(
            tuple("class_swap.swap_date", FieldErrorCode.SWAP_DATE_BEFORE_ORIGINAL),
            tuple("class_swap.swap_time_slot_ids", FieldErrorCode.SWAP_TOO_MANY_TIME_SLOTS));
  }

  @Test
  void row14TheAcceptanceConfirmsBothSides() {
    Substitution confirmed = waiting.accept(MARIA, false, LATER);

    assertThat(confirmed.status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(confirmed.classSwap()).isEqualTo(MARIA_ON_FRIDAY);
    assertThat(confirmed.lockEntries()).hasSize(6).allMatch(LockEntry::confirmed);
  }

  @Test
  void row15ADeclineUndoesTheSwapSide() {
    Released released = waiting.decline(MARIA, false, "Tenho banca", LATER);
    Substitution after = released.substitution();

    assertThat(after.type()).isEqualTo(SubstitutionType.CLASS_SWAP);
    assertThat(after.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(after.substitute()).isNull();
    assertThat(after.classSwap()).isNull();
    assertThat(after.readerIds()).containsExactly(JOAO.id());
    assertThat(after.lockEntries())
        .extracting(LockEntry::side, LockEntry::role)
        .containsExactlyInAnyOrder(
            tuple(ScheduleSide.MAIN, LockRole.REQUESTER), tuple(ScheduleSide.MAIN, LockRole.CLASS));
    assertThat(released.release().teacher()).isEqualTo(MARIA);
  }

  @Test
  void row16TheSwapTeacherWithdrawsOnlyBeforeTheOriginalLesson() {
    Substitution confirmed = waiting.accept(MARIA, false, LATER);
    Instant wednesdayEarly = Instant.parse("2026-10-14T11:00:00Z");
    Instant wednesdayLate = Instant.parse("2026-10-14T12:00:00Z");

    Substitution after =
        confirmed.withdraw(MARIA, "Fiquei doente", wednesdayEarly, CAMPUS).substitution();
    assertThat(after.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(after.classSwap()).isNull();
    assertThatThrownBy(() -> confirmed.withdraw(MARIA, "Fiquei doente", wednesdayLate, CAMPUS))
        .isInstanceOf(DomainException.class)
        .extracting(e -> ((DomainException) e).code())
        .isEqualTo(ProblemCode.WITHDRAWAL_DEADLINE_PASSED);
  }

  @Test
  void rows17And21TheCancellationKeepsTheSwapForTheReopening() {
    Substitution cancelled = waiting.cancel(JOAO, false, "Congresso adiado", LATER);
    assertThat(cancelled.classSwap()).isEqualTo(MARIA_ON_FRIDAY);
    assertThat(cancelled.substitute()).isEqualTo(MARIA);

    Substitution reopened = cancelled.reopen(JOAO, false, true, LATER);
    assertThat(reopened.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(reopened.classSwap()).isEqualTo(MARIA_ON_FRIDAY);
    Substitution dropped = cancelled.reopen(JOAO, false, false, LATER);
    assertThat(dropped.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(dropped.substitute()).isNull();
    assertThat(dropped.classSwap()).isNull();
    assertThat(dropped.type()).isEqualTo(SubstitutionType.CLASS_SWAP);
  }

  @Test
  void rows26And27TheDeactivationKeepsOrUndoesTheSwapSide() {
    Substitution confirmed = waiting.accept(MARIA, false, LATER);

    Substitution left = confirmed.substituteDeactivated(ADMIN.id(), LATER);
    assertThat(left.classSwap()).isNull();
    assertThat(left.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    Substitution cancelled = confirmed.requesterDeactivated(ADMIN.id(), LATER);
    assertThat(cancelled.classSwap()).isEqualTo(MARIA_ON_FRIDAY);
  }

  @Test
  void aSwapAlwaysHasItsSideWhileItHasTheSwapTeacher() {
    assertThatThrownBy(
            () ->
                Substitution.create(
                    new SubstitutionId("s9"),
                    JOAO,
                    JOAO,
                    MARIA,
                    CHEMISTRY_2,
                    WEDNESDAY,
                    List.of(M1),
                    Justification.of("x"),
                    SubstitutionType.CLASS_SWAP,
                    false,
                    NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                swap(
                    "s9",
                    CHEMISTRY_2,
                    WEDNESDAY,
                    new ClassSwap(JOAO, MATH_2, FRIDAY, List.of(M3)),
                    M1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ClassSwap(MARIA, MATH_2, FRIDAY, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ClassSwap(MARIA, MATH_2, FRIDAY, List.of(M3, M3)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static List<Tuple> violations(ClassSwap side, TimeSlotSnapshot... slots) {
    try {
      swap("s1", CHEMISTRY_2, WEDNESDAY, side, slots);
      return List.of();
    } catch (DomainException e) {
      assertThat(e.code()).isEqualTo(ProblemCode.SWAP_RULE_VIOLATION);
      return e.violations().stream().map(v -> tuple(v.field(), v.code())).toList();
    }
  }
}
