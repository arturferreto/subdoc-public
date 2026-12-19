package com.arturferreto.subdoc.academic.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.academic.application.ManageClasses.ClassPatch;
import com.arturferreto.subdoc.academic.application.ManageSubjectOfferings.NewSubjectOffering;
import com.arturferreto.subdoc.academic.application.ManageSubjects.SubjectPatch;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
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
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OfferingsUseCasesTest {

  private static final Instant NOW = Instant.parse("2026-10-14T12:00:00Z");
  private static final CurrentUser ADMIN =
      new CurrentUser(new UserId("adm"), Role.ADMIN, "adm@school.example");

  private final InMemoryAcademicStore store = new InMemoryAcademicStore();
  private final Clock clock = Clock.fixed(NOW, ZoneId.of("UTC"));
  private final ManageSubjectOfferings offerings =
      new ManageSubjectOfferings(store, FixedSubstitutionReferences.NONE, clock);
  private final ManageClasses classes =
      new ManageClasses(store, FixedSubstitutionReferences.NONE, clock);
  private final ManageSubjects subjects =
      new ManageSubjects(store, FixedSubstitutionReferences.NONE, clock);

  private Course course;
  private SchoolClass first;
  private Subject physics;

  @BeforeEach
  void seed() {
    course = store.add(Course.create(new CourseId("c1"), "Informática", "INF", null, NOW));
    first =
        store.add(SchoolClass.create(new ClassId("k1"), course, "1º Ano", 2026, null, null, NOW));
    physics = store.add(Subject.create(new SubjectId("s1"), "Física", null, NOW));
  }

  @Test
  void anOfferingIsCreatedUnderItsDeterministicId() {
    SubjectOffering offering = offerings.create(ADMIN, new NewSubjectOffering("k1", "s1"));

    assertThat(offering.id().value()).isEqualTo("k1__s1");
    assertThat(store.offering(offering.id())).contains(offering);
    assertThat(offering.audit().createdById()).isEqualTo(ADMIN.id());
  }

  @Test
  void offeringAgainIsADuplicateUntilDeactivatedThenReactivates() {
    SubjectOffering offering = offerings.create(ADMIN, new NewSubjectOffering("k1", "s1"));
    assertCode(
        () -> offerings.create(ADMIN, new NewSubjectOffering("k1", "s1")),
        ProblemCode.DUPLICATE_RESOURCE);

    offerings.update(ADMIN, offering.id(), 1, Patch.of(false));
    SubjectOffering reactivated = offerings.create(ADMIN, new NewSubjectOffering("k1", "s1"));

    assertThat(reactivated.active()).isTrue();
    assertThat(reactivated.audit().version()).isEqualTo(3);
  }

  @Test
  void p40DeactivatingOrReactivatingAnOfferingRevalidatesItsSubstitutions() {
    SubjectOffering offering = offerings.create(ADMIN, new NewSubjectOffering("k1", "s1"));
    assertThat(store.tasks()).isEmpty();

    offerings.update(ADMIN, offering.id(), 1, Patch.of(false));
    offerings.create(ADMIN, new NewSubjectOffering("k1", "s1"));

    Selector usingTheOffering = Selector.where(Field.OFFERING, "k1__s1");
    assertThat(store.tasks())
        .extracting(task -> task.selectors())
        .containsExactly(List.of(usingTheOffering), List.of(usingTheOffering));
  }

  @Test
  void theClassAndTheSubjectMustExistAndBeActive() {
    assertField(
        () -> offerings.create(ADMIN, new NewSubjectOffering("ghost", "s1")),
        "class_id",
        FieldErrorCode.INVALID_VALUE);
    assertField(
        () -> offerings.create(ADMIN, new NewSubjectOffering("k1", "ghost")),
        "subject_id",
        FieldErrorCode.INVALID_VALUE);
    assertField(
        () -> offerings.create(ADMIN, new NewSubjectOffering(null, "s1")),
        "class_id",
        FieldErrorCode.REQUIRED);
    assertField(
        () -> offerings.create(ADMIN, new NewSubjectOffering("k1", "a/b")),
        "subject_id",
        FieldErrorCode.INVALID_FORMAT);

    subjects.update(ADMIN, physics.id(), 1, new SubjectPatch(Patch.absent(), Patch.of(false)));
    assertCode(
        () -> offerings.create(ADMIN, new NewSubjectOffering("k1", "s1")),
        ProblemCode.INACTIVE_REFERENCE);
  }

  @Test
  void renamingTheClassOrTheSubjectRewritesItsOfferings() {
    SubjectOffering offering = offerings.create(ADMIN, new NewSubjectOffering("k1", "s1"));
    SchoolClass second =
        store.add(SchoolClass.create(new ClassId("k2"), course, "2º Ano", 2026, null, null, NOW));
    SubjectOffering other = offerings.create(ADMIN, new NewSubjectOffering("k2", "s1"));

    classes.update(
        ADMIN,
        first.id(),
        1,
        new ClassPatch(Patch.of("1º Ano A"), Patch.absent(), Patch.absent(), Patch.absent()));
    subjects.update(ADMIN, physics.id(), 1, new SubjectPatch(Patch.of("Física I"), Patch.absent()));

    SubjectOffering stored = store.offering(offering.id()).orElseThrow();
    assertThat(stored.className()).isEqualTo("1º Ano A");
    assertThat(stored.subjectName()).isEqualTo("Física I");
    assertThat(stored.audit().version()).isEqualTo(1);
    SubjectOffering storedOther = store.offering(other.id()).orElseThrow();
    assertThat(storedOther.className()).isEqualTo(second.name());
    assertThat(storedOther.subjectName()).isEqualTo("Física I");
  }

  @Test
  void anOfferingIsDeactivatedWithItsVersion() {
    SubjectOffering offering = offerings.create(ADMIN, new NewSubjectOffering("k1", "s1"));

    assertCode(
        () -> offerings.update(ADMIN, offering.id(), 9, Patch.of(false)),
        ProblemCode.VERSION_MISMATCH);
    SubjectOffering inactive = offerings.update(ADMIN, offering.id(), 1, Patch.of(false));
    SubjectOffering same = offerings.update(ADMIN, offering.id(), 2, Patch.of(false));

    assertThat(inactive.active()).isFalse();
    assertThat(same.audit().version()).isEqualTo(2);
  }

  @Test
  void reactivatingThroughThePatchChecksTheReferencesLikeThePost() {
    SubjectOffering offering = offerings.create(ADMIN, new NewSubjectOffering("k1", "s1"));
    offerings.update(ADMIN, offering.id(), 1, Patch.of(false));
    subjects.update(ADMIN, physics.id(), 1, new SubjectPatch(Patch.absent(), Patch.of(false)));

    assertCode(
        () -> offerings.update(ADMIN, offering.id(), 2, Patch.of(true)),
        ProblemCode.INACTIVE_REFERENCE);

    subjects.update(ADMIN, physics.id(), 2, new SubjectPatch(Patch.absent(), Patch.of(true)));
    assertThat(offerings.update(ADMIN, offering.id(), 2, Patch.of(true)).active()).isTrue();
    assertThat(offerings.update(ADMIN, offering.id(), 3, Patch.of(false)).active()).isFalse();
  }

  @Test
  void anOfferingHasADeactivationImpact() {
    SubjectOffering offering = offerings.create(ADMIN, new NewSubjectOffering("k1", "s1"));
    GetRecordDeactivationImpact impact =
        new GetRecordDeactivationImpact(store, FixedSubstitutionReferences.NONE);

    assertThat(impact.futureSubstitutionsCount(RecordKind.SUBJECT_OFFERING, offering.id().value()))
        .isZero();
    assertCode(
        () -> impact.futureSubstitutionsCount(RecordKind.SUBJECT_OFFERING, "k9__s1"),
        ProblemCode.NOT_FOUND);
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
