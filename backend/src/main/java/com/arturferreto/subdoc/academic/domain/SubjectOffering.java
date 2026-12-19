package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import java.util.Objects;

public record SubjectOffering(
    SubjectOfferingId id,
    ClassId classId,
    SubjectId subjectId,
    CourseId courseId,
    String className,
    String subjectName,
    RecordAudit audit) {

  public SubjectOffering {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(classId, "classId");
    Objects.requireNonNull(subjectId, "subjectId");
    Objects.requireNonNull(courseId, "courseId");
    Objects.requireNonNull(className, "className");
    Objects.requireNonNull(subjectName, "subjectName");
    Objects.requireNonNull(audit, "audit");
  }

  public static SubjectOffering create(
      SchoolClass schoolClass, Subject subject, UserId by, Instant now) {
    requireActiveReferences(schoolClass, subject);
    return new SubjectOffering(
        SubjectOfferingId.of(schoolClass.id(), subject.id()),
        schoolClass.id(),
        subject.id(),
        schoolClass.courseId(),
        schoolClass.name(),
        subject.name(),
        RecordAudit.created(by, now));
  }

  public SubjectOffering reactivate(
      SchoolClass schoolClass, Subject subject, UserId by, Instant now) {
    if (active()) {
      throw new DomainException(
          ProblemCode.DUPLICATE_RESOURCE, "The subject is already offered to the class");
    }
    requireActiveReferences(schoolClass, subject);
    return new SubjectOffering(
        id,
        classId,
        subjectId,
        courseId,
        schoolClass.name(),
        subject.name(),
        audit.edited(true, by, now));
  }

  public SubjectOffering edit(Patch<Boolean> newActive, UserId by, Instant now) {
    boolean editedActive = newActive.orElse(active());
    if (editedActive == active()) {
      return this;
    }
    return new SubjectOffering(
        id,
        classId,
        subjectId,
        courseId,
        className,
        subjectName,
        audit.edited(editedActive, by, now));
  }

  public boolean active() {
    return audit.active();
  }

  public static void requireActiveReferences(SchoolClass schoolClass, Subject subject) {
    if (!schoolClass.active()) {
      throw new DomainException(ProblemCode.INACTIVE_REFERENCE, "The class is inactive");
    }
    if (!subject.active()) {
      throw new DomainException(ProblemCode.INACTIVE_REFERENCE, "The subject is inactive");
    }
  }
}
