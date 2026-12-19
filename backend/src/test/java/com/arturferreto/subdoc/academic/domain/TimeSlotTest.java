package com.arturferreto.subdoc.academic.domain;

import static com.arturferreto.subdoc.academic.domain.CourseTest.ADMIN;
import static com.arturferreto.subdoc.academic.domain.CourseTest.NOW;
import static com.arturferreto.subdoc.academic.domain.CourseTest.OTHER_ADMIN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Instant;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class TimeSlotTest {

  private static final Instant LATER = NOW.plusSeconds(60);

  private final TimeSlot first =
      TimeSlot.create(
          new TimeSlotId("t1"), "1º período", "MORNING", "07:30", "08:20", 1, ADMIN, NOW);

  @Test
  void aTimeSlotHasAShiftAHalfOpenRangeAndAnOrder() {
    assertThat(first.shift()).isEqualTo(Shift.MORNING);
    assertThat(first.range())
        .isEqualTo(new LocalTimeRange(LocalTime.of(7, 30), LocalTime.of(8, 20)));
    assertThat(first.order()).isEqualTo(1);
    assertThat(first.uniqueKey()).isEqualTo(new UniqueKey("time_slot", "MORNING|07:30|08:20"));
  }

  @Test
  void theRangeIsHalfOpen() {
    LocalTimeRange morning = new LocalTimeRange(LocalTime.of(7, 30), LocalTime.of(8, 20));

    assertThat(morning.overlaps(new LocalTimeRange(LocalTime.of(8, 20), LocalTime.of(9, 10))))
        .isFalse();
    assertThat(morning.overlaps(new LocalTimeRange(LocalTime.of(8, 19), LocalTime.of(9, 10))))
        .isTrue();
    assertThat(morning.overlaps(new LocalTimeRange(LocalTime.of(7, 0), LocalTime.of(9, 0))))
        .isTrue();
    assertThatThrownBy(() -> new LocalTimeRange(LocalTime.NOON, LocalTime.NOON))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void theFieldsAreChecked() {
    assertThatThrownBy(
            () ->
                TimeSlot.create(new TimeSlotId("t1"), " ", "NIGHT", "7:30", "25:00", 0, ADMIN, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(
                        tuple("name", FieldErrorCode.REQUIRED),
                        tuple("shift", FieldErrorCode.INVALID_VALUE),
                        tuple("start_time", FieldErrorCode.INVALID_FORMAT),
                        tuple("end_time", FieldErrorCode.INVALID_FORMAT),
                        tuple("order", FieldErrorCode.INVALID_VALUE)));
  }

  @Test
  void theStartComesBeforeTheEnd() {
    for (String end : new String[] {"07:30", "07:00"}) {
      assertThatThrownBy(
              () ->
                  TimeSlot.create(
                      new TimeSlotId("t1"), "x", "MORNING", "07:30", end, 1, ADMIN, NOW))
          .isInstanceOfSatisfying(
              DomainException.class,
              ex ->
                  assertThat(ex.violations())
                      .extracting(FieldViolation::field, FieldViolation::code)
                      .containsExactly(tuple("end_time", FieldErrorCode.START_NOT_BEFORE_END)));
    }
  }

  @Test
  void anEditChangesOnlyTheSentFields() {
    TimeSlot edited =
        first.edit(
            Patch.of("Primeiro"),
            Patch.absent(),
            Patch.absent(),
            Patch.of("08:30"),
            Patch.of(2),
            Patch.absent(),
            OTHER_ADMIN,
            LATER);

    assertThat(edited.name()).isEqualTo("Primeiro");
    assertThat(edited.range().start()).isEqualTo(LocalTime.of(7, 30));
    assertThat(edited.range().end()).isEqualTo(LocalTime.of(8, 30));
    assertThat(edited.order()).isEqualTo(2);
    assertThat(edited.audit().version()).isEqualTo(2);
    assertThat(
            first.edit(
                Patch.of("1º período"),
                Patch.of("MORNING"),
                Patch.of("07:30"),
                Patch.absent(),
                Patch.of(1),
                Patch.of(true),
                ADMIN,
                LATER))
        .isSameAs(first);
  }

  @Test
  void anEditThatInvertsTheRangeIsRefused() {
    assertThatThrownBy(
            () ->
                first.edit(
                    Patch.absent(),
                    Patch.absent(),
                    Patch.of("09:00"),
                    Patch.absent(),
                    Patch.absent(),
                    Patch.absent(),
                    ADMIN,
                    LATER))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations().getFirst().code())
                    .isEqualTo(FieldErrorCode.START_NOT_BEFORE_END));
  }

  @Test
  void aNewVersionIsANewRecordAndTheOldOneIsDeactivated() {
    TimeSlot edited =
        first.edit(
            Patch.absent(),
            Patch.absent(),
            Patch.of("07:40"),
            Patch.absent(),
            Patch.absent(),
            Patch.absent(),
            OTHER_ADMIN,
            LATER);

    TimeSlot version = edited.newVersion(new TimeSlotId("t2"), OTHER_ADMIN, LATER);
    TimeSlot old = first.deactivate(OTHER_ADMIN, LATER);

    assertThat(version.id()).isEqualTo(new TimeSlotId("t2"));
    assertThat(version.range().start()).isEqualTo(LocalTime.of(7, 40));
    assertThat(version.audit())
        .isEqualTo(new RecordAudit(true, LATER, OTHER_ADMIN, LATER, OTHER_ADMIN, 1));
    assertThat(old.active()).isFalse();
    assertThat(old.range()).isEqualTo(first.range());
    assertThat(old.audit().version()).isEqualTo(2);
    assertThat(old.deactivate(ADMIN, LATER)).isSameAs(old);
  }
}
