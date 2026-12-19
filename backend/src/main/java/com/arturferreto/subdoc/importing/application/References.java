package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.UniqueKey;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.importing.domain.ImportRow.CellError;
import com.arturferreto.subdoc.importing.domain.ImportTexts;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import java.util.HashMap;
import java.util.Map;

final class References {

  static final class Refused extends RuntimeException {

    final transient CellError error;

    private Refused(CellError error) {
      super(error.code() + " on " + error.column());
      this.error = error;
    }

    static Refused of(CellError error) {
      return new Refused(error);
    }

    static Refused notFound(String column, String text, String value) {
      return new Refused(
          new CellError(
              column, "REFERENCE_NOT_FOUND", ImportTexts.text("reference." + text, value)));
    }
  }

  private final Map<String, Course> courses = new HashMap<>();
  private final Map<CourseId, Course> coursesById = new HashMap<>();
  private final Map<String, SchoolClass> classes = new HashMap<>();
  private final Map<String, Subject> subjects = new HashMap<>();
  private final Map<SubjectOfferingId, SubjectOffering> offerings = new HashMap<>();
  private final Map<String, Teacher> teachers = new HashMap<>();
  private final Map<UserId, Teacher> teachersById = new HashMap<>();
  private final Map<String, TimeSlot> timeSlots = new HashMap<>();

  References(AcademicStore academic, IdentityStore identity) {
    for (Course course : academic.findCourses()) {
      courses.put(course.uniqueKey().value(), course);
      coursesById.put(course.id(), course);
    }
    academic.findAllClasses().forEach(c -> classes.put(c.uniqueKey().value(), c));
    academic.findSubjects().forEach(subject -> subjects.put(subject.uniqueKey().value(), subject));
    academic.findAllOfferings().forEach(offering -> offerings.put(offering.id(), offering));
    academic.findAllTimeSlots().forEach(slot -> timeSlots.put(slot.uniqueKey().value(), slot));
    academic.findAllTeachers().forEach(teacher -> teachersById.put(teacher.id(), teacher));
    identity
        .findUsers()
        .forEach(
            user -> {
              Teacher teacher = teachersById.get(user.id());
              if (teacher != null) {
                teachers.put(user.email().value(), teacher);
              }
            });
  }

  Course course(Map<String, String> line) {
    String acronym = required("course_acronym", line.get("course_acronym"));
    Course course = courses.get(UniqueKey.courseAcronym(acronym).value());
    if (course == null) {
      throw Refused.notFound("course_acronym", "course_acronym", acronym);
    }
    return course;
  }

  Course course(CourseId id) {
    return coursesById.get(id);
  }

  SchoolClass schoolClass(Map<String, String> line) {
    Course course = course(line);
    String name = required("class_name", line.get("class_name"));
    Integer year = Importer.integer(line, "class_year");
    if (year == null) {
      throw DomainException.invalid(
          "class_year", FieldErrorCode.REQUIRED, "The year of the class is required");
    }
    SchoolClass schoolClass = classes.get(UniqueKey.className(course.id(), name, year).value());
    if (schoolClass == null) {
      throw Refused.notFound("class_name", "class_name", name + " " + year);
    }
    return schoolClass;
  }

  SchoolClass schoolClass(UniqueKey key) {
    return classes.get(key.value());
  }

  Subject subject(Map<String, String> line) {
    return subject("subject_name", line.get("subject_name"));
  }

  Subject subject(String column, String name) {
    Subject subject = subjects.get(UniqueKey.subjectName(required(column, name)).value());
    if (subject == null) {
      throw Refused.notFound(column, "subject_name", name);
    }
    return subject;
  }

  SubjectOffering offering(Map<String, String> line) {
    return offering(schoolClass(line), subject(line), "subject_name");
  }

  SubjectOffering offering(SchoolClass schoolClass, Subject subject, String column) {
    SubjectOffering offering = offerings.get(SubjectOfferingId.of(schoolClass.id(), subject.id()));
    if (offering == null) {
      throw Refused.notFound(column, "subject_offering", subject.name());
    }
    return offering;
  }

  boolean offers(SubjectOfferingId id) {
    return offerings.containsKey(id);
  }

  Teacher teacher(Map<String, String> line) {
    return teacher("teacher_email", line.get("teacher_email"));
  }

  Teacher teacher(String column, String email) {
    String normalized = EmailDomainPolicy.normalize(required(column, email));
    Teacher teacher = teachers.get(normalized);
    if (teacher == null) {
      throw Refused.notFound(column, "teacher_email", normalized);
    }
    return teacher;
  }

  Teacher teacher(UserId id) {
    return teachersById.get(id);
  }

  TimeSlot timeSlot(Map<String, String> line) {
    return timeSlot("start_time", line.get("shift"), line.get("start_time"), line.get("end_time"));
  }

  TimeSlot timeSlot(String column, String shift, String start, String end) {
    TimeSlot slot = timeSlots.get(TimeSlot.key(shift, start, end).value());
    if (slot == null) {
      throw Refused.notFound(
          column,
          "start_time",
          shift + " (" + ImportTexts.text("shift." + shift) + ") " + start + "–" + end);
    }
    return slot;
  }

  static void requireActive(String column, boolean active) {
    if (!active) {
      throw Refused.of(RowPlan.error(column, "INACTIVE_REFERENCE"));
    }
  }

  private static String required(String column, String value) {
    if (value == null) {
      throw DomainException.invalid(column, FieldErrorCode.REQUIRED, "The column is required");
    }
    return value;
  }
}
