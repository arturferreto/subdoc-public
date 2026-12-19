package com.arturferreto.subdoc.academic.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.academic.application.ManageClasses.ClassPatch;
import com.arturferreto.subdoc.academic.application.ManageClasses.NewClass;
import com.arturferreto.subdoc.academic.application.ManageCourses.CoursePatch;
import com.arturferreto.subdoc.academic.application.ManageCourses.NewCourse;
import com.arturferreto.subdoc.academic.application.ManageSubjects.NewSubject;
import com.arturferreto.subdoc.academic.application.ManageSubjects.SubjectPatch;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.UniqueKey;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.maintenance.domain.Selector.Field;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class AcademicRecordsUseCasesTest {

  private static final Instant NOW = Instant.parse("2026-10-14T12:00:00Z");
  private static final CurrentUser ADMIN =
      new CurrentUser(new UserId("adm"), Role.ADMIN, "adm@school.example");

  private final InMemoryAcademicStore store = new InMemoryAcademicStore();
  private final Clock clock = Clock.fixed(NOW, ZoneId.of("UTC"));
  private final ManageCourses courses =
      new ManageCourses(store, FixedSubstitutionReferences.NONE, clock);
  private final ManageClasses classes =
      new ManageClasses(store, FixedSubstitutionReferences.NONE, clock);
  private final ManageSubjects subjects =
      new ManageSubjects(store, FixedSubstitutionReferences.NONE, clock);
  private final GetRecordDeactivationImpact impact =
      new GetRecordDeactivationImpact(store, FixedSubstitutionReferences.NONE);

  @Test
  void p40DeactivatingAClassRevalidatesItsSubstitutionsAndARenameDoesNot() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));
    SchoolClass created =
        classes.create(ADMIN, new NewClass(course.id().value(), "1º Ano", 2026, null));

    classes.update(
        ADMIN,
        created.id(),
        1,
        new ClassPatch(Patch.of("1º Ano A"), Patch.absent(), Patch.absent(), Patch.absent()));
    assertThat(store.tasks()).isEmpty();
    classes.update(
        ADMIN,
        created.id(),
        2,
        new ClassPatch(Patch.absent(), Patch.absent(), Patch.absent(), Patch.of(false)));

    assertThat(store.tasks())
        .singleElement()
        .satisfies(
            task -> {
              assertThat(task.selectors())
                  .containsExactly(Selector.where(Field.CLASS, created.id().value()));
              assertThat(task.createdById()).isEqualTo(ADMIN.id());
            });
  }

  @Test
  void aCourseIsCreatedWithItsUniqueKey() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));

    assertThat(store.course(course.id())).contains(course);
    assertThat(course.audit().createdById()).isEqualTo(ADMIN.id());
    assertThat(store.keys()).containsEntry(UniqueKey.courseAcronym("INF"), course.id().value());
  }

  @Test
  void theAcronymIsUniqueIgnoringCaseAndSpacesAndCountingInactiveCourses() {
    Course first = courses.create(ADMIN, new NewCourse("Informática", "INF"));
    courses.update(ADMIN, first.id(), 1, coursePatch(Patch.absent(), Patch.of(false)));

    assertCode(
        () -> courses.create(ADMIN, new NewCourse("Informática Integrado", " inf ")),
        ProblemCode.DUPLICATE_RESOURCE);
  }

  @Test
  void aNewAcronymMovesTheKeyAndFreesTheOldOne() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));

    courses.update(
        ADMIN, course.id(), 1, new CoursePatch(Patch.absent(), Patch.of("TI"), Patch.absent()));

    assertThat(store.keys())
        .containsEntry(UniqueKey.courseAcronym("TI"), course.id().value())
        .doesNotContainKey(UniqueKey.courseAcronym("INF"));
    assertThat(courses.create(ADMIN, new NewCourse("Outro", "INF")).acronym()).isEqualTo("INF");
  }

  @Test
  void anAcronymTakenByAnotherCourseIsRefused() {
    courses.create(ADMIN, new NewCourse("Informática", "INF"));
    Course other = courses.create(ADMIN, new NewCourse("Administração", "ADM"));

    assertCode(
        () ->
            courses.update(
                ADMIN,
                other.id(),
                1,
                new CoursePatch(Patch.absent(), Patch.of("Inf"), Patch.absent())),
        ProblemCode.DUPLICATE_RESOURCE);
    assertThat(store.course(other.id()).orElseThrow().acronym()).isEqualTo("ADM");
  }

  @Test
  void aStaleKeyOfTheSameCourseIsDroppedInsteadOfLeftBehind() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));
    store.putKey(UniqueKey.courseAcronym("TI"), course.id().value());

    courses.update(
        ADMIN, course.id(), 1, new CoursePatch(Patch.absent(), Patch.of("TI"), Patch.absent()));

    assertThat(store.keys())
        .containsEntry(UniqueKey.courseAcronym("TI"), course.id().value())
        .doesNotContainKey(UniqueKey.courseAcronym("INF"));
  }

  @Test
  void theAcronymIgnoresNoBreakSpaces() {
    courses.create(ADMIN, new NewCourse("Informática", "INF"));

    assertCode(
        () -> courses.create(ADMIN, new NewCourse("Outro", "inf" + (char) 0x00A0)),
        ProblemCode.DUPLICATE_RESOURCE);
  }

  @Test
  void changingOnlyTheCaseOfTheAcronymKeepsTheKey() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "inf"));

    Course edited =
        courses.update(
            ADMIN,
            course.id(),
            1,
            new CoursePatch(Patch.absent(), Patch.of("INF"), Patch.absent()));

    assertThat(edited.acronym()).isEqualTo("INF");
    assertThat(edited.audit().version()).isEqualTo(2);
    assertThat(store.keys()).containsEntry(UniqueKey.courseAcronym("INF"), course.id().value());
  }

  @Test
  void renamingACourseRewritesTheCourseNameOfItsClassesWithoutTouchingTheirVersion() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));
    SchoolClass first =
        classes.create(ADMIN, new NewClass(course.id().value(), "1º Ano", 2026, null));
    SchoolClass second =
        classes.create(ADMIN, new NewClass(course.id().value(), "2º Ano", 2026, null));
    Course other = courses.create(ADMIN, new NewCourse("Administração", "ADM"));
    SchoolClass unrelated =
        classes.create(ADMIN, new NewClass(other.id().value(), "1º Ano", 2026, null));

    courses.update(
        ADMIN, course.id(), 1, coursePatch(Patch.of("Informática Integrado"), Patch.absent()));

    for (SchoolClass schoolClass : new SchoolClass[] {first, second}) {
      SchoolClass stored = store.schoolClass(schoolClass.id()).orElseThrow();
      assertThat(stored.courseName()).isEqualTo("Informática Integrado");
      assertThat(stored.audit().version()).isEqualTo(1);
    }
    assertThat(store.schoolClass(unrelated.id()).orElseThrow().courseName())
        .isEqualTo("Administração");
  }

  @Test
  void anEditWithAStaleVersionIsRefused() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));

    assertCode(
        () -> courses.update(ADMIN, course.id(), 7, coursePatch(Patch.of("X"), Patch.absent())),
        ProblemCode.VERSION_MISMATCH);
    assertCode(
        () ->
            courses.update(
                ADMIN, new CourseId("ghost"), 1, coursePatch(Patch.of("X"), Patch.absent())),
        ProblemCode.NOT_FOUND);
  }

  @Test
  void anEditWithoutChangesKeepsTheVersion() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));

    Course same =
        courses.update(ADMIN, course.id(), 1, coursePatch(Patch.of("Informática"), Patch.of(true)));

    assertThat(same.audit().version()).isEqualTo(1);
  }

  @Test
  void aClassNeedsAnExistingActiveCourse() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));
    courses.update(ADMIN, course.id(), 1, coursePatch(Patch.absent(), Patch.of(false)));

    assertCode(
        () -> classes.create(ADMIN, new NewClass(course.id().value(), "1º Ano", 2026, null)),
        ProblemCode.INACTIVE_REFERENCE);
    assertField(
        () -> classes.create(ADMIN, new NewClass("ghost", "1º Ano", 2026, null)),
        "course_id",
        FieldErrorCode.INVALID_VALUE);
    assertField(
        () -> classes.create(ADMIN, new NewClass(null, "1º Ano", 2026, null)),
        "course_id",
        FieldErrorCode.REQUIRED);
    assertField(
        () -> classes.create(ADMIN, new NewClass("a/b", "1º Ano", 2026, null)),
        "course_id",
        FieldErrorCode.INVALID_FORMAT);
  }

  @Test
  void reactivatingAClassNeedsAnActiveCourse() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));
    SchoolClass created =
        classes.create(ADMIN, new NewClass(course.id().value(), "Turma A", 2026, 1));
    classes.update(
        ADMIN,
        created.id(),
        1,
        new ClassPatch(Patch.absent(), Patch.absent(), Patch.absent(), Patch.of(false)));
    courses.update(ADMIN, course.id(), 1, coursePatch(Patch.absent(), Patch.of(false)));

    ClassPatch reactivate =
        new ClassPatch(Patch.absent(), Patch.absent(), Patch.absent(), Patch.of(true));
    assertCode(
        () -> classes.update(ADMIN, created.id(), 2, reactivate), ProblemCode.INACTIVE_REFERENCE);

    courses.update(ADMIN, course.id(), 2, coursePatch(Patch.absent(), Patch.of(true)));
    assertThat(classes.update(ADMIN, created.id(), 2, reactivate).active()).isTrue();
  }

  @Test
  void courseNameAndYearAreUniqueAmongClasses() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));
    String courseId = course.id().value();
    SchoolClass first = classes.create(ADMIN, new NewClass(courseId, "Turma A", 2026, 1));

    assertCode(
        () -> classes.create(ADMIN, new NewClass(courseId, " turma a ", 2026, 2)),
        ProblemCode.DUPLICATE_RESOURCE);
    SchoolClass nextYear = classes.create(ADMIN, new NewClass(courseId, "Turma A", 2027, 1));
    assertCode(
        () -> classes.update(ADMIN, nextYear.id(), 1, classPatch(Patch.absent(), Patch.of(2026))),
        ProblemCode.DUPLICATE_RESOURCE);

    classes.update(ADMIN, first.id(), 1, classPatch(Patch.of("Turma B"), Patch.absent()));
    assertThat(classes.create(ADMIN, new NewClass(courseId, "Turma A", 2026, 1)).name())
        .isEqualTo("Turma A");
  }

  @Test
  void aClassEditChangesItsFields() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));
    SchoolClass created =
        classes.create(ADMIN, new NewClass(course.id().value(), "Turma A", 2026, 1));

    SchoolClass edited =
        classes.update(
            ADMIN,
            created.id(),
            1,
            new ClassPatch(Patch.absent(), Patch.absent(), Patch.of(null), Patch.of(false)));

    assertThat(edited.semester()).isNull();
    assertThat(edited.active()).isFalse();
    assertThat(store.schoolClass(created.id())).contains(edited);
    assertCode(
        () ->
            classes.update(
                ADMIN, new ClassId("ghost"), 1, classPatch(Patch.of("x"), Patch.absent())),
        ProblemCode.NOT_FOUND);
  }

  @Test
  void theSubjectNameIsUnique() {
    Subject physics = subjects.create(ADMIN, new NewSubject("Física"));
    Subject chemistry = subjects.create(ADMIN, new NewSubject("Química"));

    assertCode(
        () -> subjects.create(ADMIN, new NewSubject("FÍSICA")), ProblemCode.DUPLICATE_RESOURCE);
    assertCode(
        () ->
            subjects.update(
                ADMIN, chemistry.id(), 1, new SubjectPatch(Patch.of("física"), Patch.absent())),
        ProblemCode.DUPLICATE_RESOURCE);

    Subject renamed =
        subjects.update(
            ADMIN, physics.id(), 1, new SubjectPatch(Patch.of("Física I"), Patch.absent()));
    assertThat(renamed.audit().version()).isEqualTo(2);
    assertThat(store.keys()).doesNotContainKey(UniqueKey.subjectName("Física"));
    assertThat(subjects.create(ADMIN, new NewSubject("Física")).name()).isEqualTo("Física");
  }

  @Test
  void aSubjectCanBeDeactivatedAndReactivated() {
    Subject subject = subjects.create(ADMIN, new NewSubject("Física"));

    Subject inactive =
        subjects.update(ADMIN, subject.id(), 1, new SubjectPatch(Patch.absent(), Patch.of(false)));
    Subject active =
        subjects.update(ADMIN, subject.id(), 2, new SubjectPatch(Patch.absent(), Patch.of(true)));

    assertThat(inactive.active()).isFalse();
    assertThat(active.active()).isTrue();
    assertThat(active.audit().version()).isEqualTo(3);
  }

  @Test
  void theDeactivationImpactIsZeroUntilSubstitutionsExist() {
    Course course = courses.create(ADMIN, new NewCourse("Informática", "INF"));

    assertThat(impact.futureSubstitutionsCount(RecordKind.COURSE, course.id().value())).isZero();
    assertCode(
        () -> impact.futureSubstitutionsCount(RecordKind.SUBJECT, course.id().value()),
        ProblemCode.NOT_FOUND);
  }

  @Test
  void theImpactComesFromTheSubstitutions() {
    Subject subject = subjects.create(ADMIN, new NewSubject("Física"));
    GetRecordDeactivationImpact counted =
        new GetRecordDeactivationImpact(store, new FixedSubstitutionReferences(3, true));

    assertThat(counted.futureSubstitutionsCount(RecordKind.SUBJECT, subject.id().value()))
        .isEqualTo(3);
  }

  private static CoursePatch coursePatch(Patch<String> name, Patch<Boolean> active) {
    return new CoursePatch(name, Patch.absent(), active);
  }

  private static ClassPatch classPatch(Patch<String> name, Patch<Integer> year) {
    return new ClassPatch(name, year, Patch.absent(), Patch.absent());
  }

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  private static void assertField(ThrowingCallable call, String field, FieldErrorCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.VALIDATION_ERROR);
              assertThat(ex.violations().getFirst().field()).isEqualTo(field);
              assertThat(ex.violations().getFirst().code()).isEqualTo(code);
            });
  }
}
