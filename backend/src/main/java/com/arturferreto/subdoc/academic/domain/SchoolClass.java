package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import java.util.Objects;

public record SchoolClass(
    ClassId id,
    CourseId courseId,
    String courseName,
    String name,
    int year,
    Integer semester,
    RecordAudit audit) {

  static final int NAME_MAX_LENGTH = 60;
  static final int MIN_YEAR = 2000;
  static final int MAX_YEAR = 2100;

  public SchoolClass {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(courseId, "courseId");
    Objects.requireNonNull(courseName, "courseName");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(audit, "audit");
  }

  public static SchoolClass create(
      ClassId id,
      Course course,
      String name,
      Integer year,
      Integer semester,
      UserId by,
      Instant now) {
    FieldChecks checks = new FieldChecks();
    String checkedName = checks.text("name", name, NAME_MAX_LENGTH);
    Integer checkedYear = checks.between("year", year, MIN_YEAR, MAX_YEAR);
    checkSemester(checks, semester);
    checks.validated();
    requireActiveCourse(course);
    return new SchoolClass(
        id,
        course.id(),
        course.name(),
        checkedName,
        checkedYear,
        semester,
        RecordAudit.created(by, now));
  }

  public SchoolClass edit(
      Patch<String> newName,
      Patch<Integer> newYear,
      Patch<Integer> newSemester,
      Patch<Boolean> newActive,
      UserId by,
      Instant now) {
    FieldChecks checks = new FieldChecks();
    String editedName =
        newName.present() ? checks.text("name", newName.value(), NAME_MAX_LENGTH) : name;
    Integer editedYear =
        newYear.present()
            ? checks.between("year", newYear.value(), MIN_YEAR, MAX_YEAR)
            : Integer.valueOf(year);
    if (newSemester.present()) {
      checkSemester(checks, newSemester.value());
    }
    checks.validated();
    Integer editedSemester = newSemester.orElse(semester);
    boolean editedActive = newActive.orElse(active());
    if (editedName.equals(name)
        && editedYear == year
        && Objects.equals(editedSemester, semester)
        && editedActive == active()) {
      return this;
    }
    return new SchoolClass(
        id,
        courseId,
        courseName,
        editedName,
        editedYear,
        editedSemester,
        audit.edited(editedActive, by, now));
  }

  public static void requireActiveCourse(Course course) {
    if (!course.active()) {
      throw new DomainException(ProblemCode.INACTIVE_REFERENCE, "The course is inactive");
    }
  }

  public boolean active() {
    return audit.active();
  }

  public UniqueKey uniqueKey() {
    return UniqueKey.className(courseId, name, year);
  }

  private static void checkSemester(FieldChecks checks, Integer semester) {
    if (semester != null && semester != 1 && semester != 2) {
      checks.add("semester", FieldErrorCode.INVALID_VALUE, "semester must be 1, 2 or null");
    }
  }
}
