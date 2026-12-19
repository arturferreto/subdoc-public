package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.Shift;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

public final class SubstitutionFixtures {

  public static final ZoneId CAMPUS = ZoneId.of("America/Sao_Paulo");

  public static final Instant NOW = Instant.parse("2026-10-14T13:00:00Z");

  public static final Clock CLOCK = Clock.fixed(NOW, CAMPUS);

  public static final LocalDate WEDNESDAY = LocalDate.parse("2026-10-14");

  public static final LocalDate FRIDAY = LocalDate.parse("2026-10-16");

  public static final Person JOAO = new Person(new UserId("joao"), "João Silva");
  public static final Person MARIA = new Person(new UserId("maria"), "Maria Souza");
  public static final Person ADMIN = new Person(new UserId("admin"), "Ana Admin");

  public static final LessonRef CHEMISTRY_2 =
      new LessonRef(
          new SubjectOfferingId("c2__chem"),
          new CourseId("tii"),
          "Técnico em Informática",
          "TII",
          new ClassId("c2"),
          "2º Ano",
          2026,
          null,
          new SubjectId("chem"),
          "Química");

  public static final LessonRef MATH_2 =
      new LessonRef(
          new SubjectOfferingId("c2__math"),
          new CourseId("tii"),
          "Técnico em Informática",
          "TII",
          new ClassId("c2"),
          "2º Ano",
          2026,
          null,
          new SubjectId("math"),
          "Matemática");

  public static final TimeSlotSnapshot M1 = slot("m1", "1º Período", "08:20", "09:10", 1);
  public static final TimeSlotSnapshot M2 = slot("m2", "2º Período", "09:10", "10:00", 2);
  public static final TimeSlotSnapshot M3 = slot("m3", "3º Período", "10:20", "11:10", 3);
  public static final TimeSlotSnapshot M4 = slot("m4", "4º Período", "11:10", "12:00", 4);

  public static final ClassSwap MARIA_ON_FRIDAY = new ClassSwap(MARIA, MATH_2, FRIDAY, List.of(M3));

  private SubstitutionFixtures() {}

  public static TimeSlotSnapshot slot(String id, String name, String start, String end, int order) {
    return new TimeSlotSnapshot(
        new TimeSlotId(id),
        name,
        Shift.MORNING,
        new LocalTimeRange(LocalTime.parse(start), LocalTime.parse(end)),
        order);
  }

  public static Substitution inStatus(
      Substitution s, SubstitutionStatus status, Person substitute) {
    return new Substitution(
        s.id(),
        s.requester(),
        status == SubstitutionStatus.PENDING_SUBSTITUTE ? null : substitute,
        s.createdBy(),
        s.updatedById(),
        s.lesson(),
        s.date(),
        s.timeSlots(),
        s.justification(),
        s.type(),
        status,
        s.activityDeclaredById(),
        s.activityDeclaredAt(),
        s.createdAt(),
        s.updatedAt(),
        s.version() + 2,
        status == SubstitutionStatus.CANCELLED ? new Cancellation(NOW, ADMIN, "x") : null,
        null,
        status == SubstitutionStatus.CONFIRMED || status == SubstitutionStatus.COMPLETED
            ? new Confirmation(NOW, substitute)
            : null,
        null,
        status == SubstitutionStatus.PENDING_SUBSTITUTE ? null : s.classSwap(),
        s.dependents(),
        s.reliesOnIds(),
        s.importJobId(),
        s.leave());
  }

  public static Substitution swap(
      String id, LessonRef lesson, LocalDate date, ClassSwap side, TimeSlotSnapshot... slots) {
    return Substitution.createSwap(
        new SubstitutionId(id),
        JOAO,
        JOAO,
        lesson,
        date,
        List.of(slots),
        Justification.of("Congresso"),
        side,
        NOW);
  }

  public static Substitution pending(
      String id, Person requester, LessonRef lesson, LocalDate date, TimeSlotSnapshot... slots) {
    return Substitution.create(
        new SubstitutionId(id),
        requester,
        requester,
        lesson,
        date,
        List.of(slots),
        Justification.of("Consulta médica"),
        SubstitutionType.ACTIVITY_APPLICATION,
        true,
        NOW);
  }
}
