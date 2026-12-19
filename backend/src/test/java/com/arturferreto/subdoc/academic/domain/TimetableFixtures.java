package com.arturferreto.subdoc.academic.domain;

import static com.arturferreto.subdoc.academic.domain.CourseTest.ADMIN;
import static com.arturferreto.subdoc.academic.domain.CourseTest.NOW;

import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;

public final class TimetableFixtures {

  public static final Course COURSE =
      Course.create(new CourseId("c1"), "Informática", "INF", ADMIN, NOW);
  public static final SchoolClass FIRST_YEAR =
      SchoolClass.create(new ClassId("k1"), COURSE, "1º Ano", 2026, null, ADMIN, NOW);
  public static final SchoolClass SECOND_YEAR =
      SchoolClass.create(new ClassId("k2"), COURSE, "2º Ano", 2026, null, ADMIN, NOW);
  public static final Subject PHYSICS = Subject.create(new SubjectId("s1"), "Física", ADMIN, NOW);
  public static final Subject MATH = Subject.create(new SubjectId("s2"), "Matemática", ADMIN, NOW);
  public static final SubjectOffering PHYSICS_1 =
      SubjectOffering.create(FIRST_YEAR, PHYSICS, ADMIN, NOW);
  public static final SubjectOffering MATH_1 = SubjectOffering.create(FIRST_YEAR, MATH, ADMIN, NOW);
  public static final SubjectOffering PHYSICS_2 =
      SubjectOffering.create(SECOND_YEAR, PHYSICS, ADMIN, NOW);
  public static final TimeSlot FIRST =
      TimeSlot.create(
          new TimeSlotId("t1"), "1º período", "MORNING", "07:30", "08:20", 1, ADMIN, NOW);
  public static final TimeSlot SECOND =
      TimeSlot.create(
          new TimeSlotId("t2"), "2º período", "MORNING", "08:20", "09:10", 2, ADMIN, NOW);
  public static final TimeSlot THIRD =
      TimeSlot.create(
          new TimeSlotId("t3"), "3º período", "MORNING", "09:10", "10:00", 3, ADMIN, NOW);

  public static final TimeSlot FOURTH =
      TimeSlot.create(
          new TimeSlotId("t4"), "4º período", "MORNING", "10:20", "11:10", 4, ADMIN, NOW);

  public static final TimeSlot AFTERNOON_FIRST =
      TimeSlot.create(
          new TimeSlotId("t5"), "1º período", "AFTERNOON", "13:30", "14:20", 1, ADMIN, NOW);
  public static final TimeSlot EARLY_LONG =
      TimeSlot.create(
          new TimeSlotId("t9"), "Aula dupla", "MORNING", "07:00", "08:00", 9, ADMIN, NOW);
  public static final Teacher ANA = new Teacher(new UserId("ana"), "Ana", Role.TEACHER, true, 0);
  public static final Teacher BIA = new Teacher(new UserId("bia"), "Bia", Role.TEACHER, true, 0);

  private TimetableFixtures() {}

  public static TeachingSchedule lesson(
      String id,
      Teacher teacher,
      SubjectOffering offering,
      TimeSlot timeSlot,
      String weekday,
      String validFrom,
      String validUntil) {
    return TeachingSchedule.create(
        new TeachingScheduleId(id),
        teacher,
        offering,
        timeSlot,
        weekday,
        validFrom,
        validUntil,
        ADMIN,
        NOW);
  }

  public static TeachingSchedule lesson(
      String id, Teacher teacher, SubjectOffering offering, TimeSlot timeSlot, String weekday) {
    return lesson(id, teacher, offering, timeSlot, weekday, null, null);
  }
}
