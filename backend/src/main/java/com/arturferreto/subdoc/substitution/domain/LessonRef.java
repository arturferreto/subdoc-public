package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import java.util.Objects;

public record LessonRef(
    SubjectOfferingId offeringId,
    CourseId courseId,
    String courseName,
    String courseAcronym,
    ClassId classId,
    String className,
    int classYear,
    Integer classSemester,
    SubjectId subjectId,
    String subjectName) {

  public LessonRef {
    Objects.requireNonNull(offeringId, "offeringId");
    Objects.requireNonNull(courseId, "courseId");
    Objects.requireNonNull(courseName, "courseName");
    Objects.requireNonNull(classId, "classId");
    Objects.requireNonNull(className, "className");
    Objects.requireNonNull(subjectId, "subjectId");
    Objects.requireNonNull(subjectName, "subjectName");
  }

  public static LessonRef of(
      SubjectOffering offering, SchoolClass schoolClass, Course course, Subject subject) {
    return new LessonRef(
        offering.id(),
        course.id(),
        course.name(),
        course.acronym(),
        schoolClass.id(),
        schoolClass.name(),
        schoolClass.year(),
        schoolClass.semester(),
        subject.id(),
        subject.name());
  }
}
