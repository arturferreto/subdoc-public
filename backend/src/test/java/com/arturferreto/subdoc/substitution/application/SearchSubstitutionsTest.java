package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.SearchSubstitutions.Page;
import com.arturferreto.subdoc.substitution.application.SearchSubstitutions.SearchQuery;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.HistoryField;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.HistoryFilter;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.HistoryPosition;
import com.arturferreto.subdoc.substitution.domain.LeaveRef;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.ReviewReasonCode;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchSubstitutionsTest {

  private static final Person ANA = new Person(new UserId("ana"), "Ana Lima");

  private static final LessonRef PHYSICS_1 =
      new LessonRef(
          new SubjectOfferingId("c1__phys"),
          new CourseId("adm"),
          "Técnico em Administração",
          "ADM",
          new ClassId("c1"),
          "1º Ano",
          2026,
          null,
          new SubjectId("phys"),
          "Física");

  private static final LocalDate OCT_01 = LocalDate.parse("2026-10-01");
  private static final LocalDate OCT_07 = LocalDate.parse("2026-10-07");
  private static final LocalDate OCT_14 = LocalDate.parse("2026-10-14");
  private static final LocalDate OCT_21 = LocalDate.parse("2026-10-21");

  private final List<HistoryFilter> indexed = new ArrayList<>();
  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore() {
        @Override
        public List<SubstitutionSummary> history(
            HistoryFilter filter, LocalDate from, LocalDate to, HistoryPosition after, int limit) {
          indexed.add(filter);
          return super.history(filter, from, to, after, limit);
        }
      };
  private final SearchSubstitutions search = new SearchSubstitutions(store, CLOCK);

  private Substitution saved(Substitution s) {
    store.inTransaction(
        tx -> {
          tx.save(s);
          return null;
        });
    return s;
  }

  private List<String> ids(Page page) {
    return page.items().stream().map(item -> item.id().value()).toList();
  }

  @Test
  void anAbsenceComesTogetherAtItsNewestLessonOncePerHistoryWithItsCounts() {
    LeaveRef leave = new LeaveRef("leave-1", OCT_01, OCT_21);
    saved(pending("l1", ANA, PHYSICS_1, OCT_21, M1).inLeave(leave));
    saved(
        inStatus(pending("l2", ANA, PHYSICS_1, OCT_07, M2), SubstitutionStatus.COMPLETED, JOAO)
            .inLeave(leave));
    saved(
        inStatus(pending("l3", ANA, PHYSICS_1, OCT_01, M1), SubstitutionStatus.CANCELLED, null)
            .inLeave(leave));
    saved(pending("x", JOAO, CHEMISTRY_2, OCT_14, M1));
    saved(pending("z", MARIA, MATH_2, OCT_01, M3));

    assertThat(ids(search.search(Query.all().build()))).containsExactly("l1", "x", "l2", "z", "l3");
    Page grouped = search.search(Query.all().grouped().build());
    assertThat(ids(grouped)).containsExactly("l1", "l2", "l3", "x", "z");
    SearchSubstitutions.LeaveCounts counts = grouped.leaves().get("leave-1");
    assertThat(counts.lessonCount()).isEqualTo(3);
    assertThat(counts.byStatus())
        .containsEntry(SubstitutionStatus.PENDING_SUBSTITUTE, 1)
        .containsEntry(SubstitutionStatus.COMPLETED, 1)
        .containsEntry(SubstitutionStatus.CANCELLED, 1);

    Page cancelled = search.search(Query.all().statuses("CANCELLED").grouped().build());
    assertThat(ids(cancelled)).containsExactly("l3");
    assertThat(cancelled.leaves().get("leave-1").lessonCount()).isEqualTo(3);

    Page first = search.search(Query.all().grouped().limit(2).build());
    assertThat(ids(first)).containsExactly("l1", "l2", "l3");
    Page next = search.search(Query.all().grouped().limit(2).cursor(first.nextCursor()).build());
    assertThat(ids(next)).containsExactly("x", "z");
  }

  @Test
  void theAbsenceIsTheIndexedFilterAndItsIdIsChecked() {
    LeaveRef leave = new LeaveRef("leave-1", OCT_01, OCT_21);
    saved(pending("l1", ANA, PHYSICS_1, OCT_21, M1).inLeave(leave));
    saved(pending("x", ANA, CHEMISTRY_2, OCT_14, M1));

    assertThat(ids(search.search(Query.all().teacher("ana").leave("leave-1").build())))
        .containsExactly("l1");
    assertThat(indexed.getLast()).isEqualTo(new HistoryFilter(HistoryField.LEAVE, "leave-1"));
    assertThatThrownBy(() -> search.search(Query.all().leave("bad/id").build()))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(tuple("leave_id", FieldErrorCode.INVALID_FORMAT)));
  }

  @Test
  void newestFirstByDateThenStartTimeWithTheCancelledIncluded() {
    saved(pending("s1", JOAO, CHEMISTRY_2, OCT_14, M1));
    saved(pending("s2", MARIA, MATH_2, OCT_14, M3));
    saved(inStatus(pending("s3", JOAO, PHYSICS_1, OCT_07, M1), SubstitutionStatus.CANCELLED, null));
    saved(pending("s4", MARIA, PHYSICS_1, OCT_21, M2));

    Page page = search.search(Query.all().build());

    assertThat(ids(page)).containsExactly("s4", "s2", "s1", "s3");
    assertThat(page.nextCursor()).isNull();
  }

  @Test
  void theTeacherIsTheRequesterTheSubstituteOrTheSwapTeacher() {
    saved(pending("a", JOAO, CHEMISTRY_2, OCT_14, M1));
    saved(
        inStatus(
            pending("b", ANA, PHYSICS_1, OCT_14, M2),
            SubstitutionStatus.WAITING_CONFIRMATION,
            JOAO));
    saved(swap("c", CHEMISTRY_2, OCT_07, MARIA_ON_FRIDAY, M1));
    saved(pending("d", ANA, PHYSICS_1, OCT_07, M3));

    assertThat(ids(search.search(Query.all().teacher("joao").build())))
        .containsExactly("b", "a", "c");
    assertThat(ids(search.search(Query.all().teacher("maria").build()))).containsExactly("c");
  }

  @Test
  void theFiltersCombine() {
    saved(pending("chem", JOAO, CHEMISTRY_2, OCT_14, M1));
    saved(pending("math", MARIA, MATH_2, OCT_14, M3));
    saved(
        pending("phys", ANA, PHYSICS_1, OCT_07, M1).flagged(ReviewReasonCode.NON_SCHOOL_DAY, NOW));
    saved(swap("swap", CHEMISTRY_2, OCT_07, MARIA_ON_FRIDAY, M2));
    saved(
        inStatus(pending("gone", JOAO, PHYSICS_1, OCT_01, M1), SubstitutionStatus.CANCELLED, null));

    assertThat(ids(search.search(Query.all().course("adm").build())))
        .containsExactly("phys", "gone");
    assertThat(ids(search.search(Query.all().schoolClass("c2").build())))
        .containsExactly("math", "chem", "swap");
    assertThat(ids(search.search(Query.all().subject("math").build()))).containsExactly("math");
    assertThat(ids(search.search(Query.all().type("CLASS_SWAP").build()))).containsExactly("swap");
    assertThat(ids(search.search(Query.all().review(true).build()))).containsExactly("phys");
    assertThat(ids(search.search(Query.all().statuses("PENDING_SUBSTITUTE", "CANCELLED").build())))
        .containsExactly("math", "chem", "phys", "gone");
    assertThat(
            ids(
                search.search(
                    Query.all().teacher("joao").statuses("CANCELLED").course("adm").build())))
        .containsExactly("gone");
  }

  @Test
  void overdueKeepsTheOpenOnesBeforeToday() {
    saved(pending("late", JOAO, CHEMISTRY_2, OCT_07, M1));
    saved(
        inStatus(
            pending("unanswered", ANA, PHYSICS_1, OCT_01, M1),
            SubstitutionStatus.WAITING_CONFIRMATION,
            MARIA));
    saved(
        inStatus(
            pending("covered", ANA, PHYSICS_1, OCT_07, M2), SubstitutionStatus.CONFIRMED, MARIA));
    saved(pending("today", MARIA, MATH_2, OCT_14, M3));
    saved(
        inStatus(pending("gone", JOAO, PHYSICS_1, OCT_07, M3), SubstitutionStatus.CANCELLED, null));

    assertThat(ids(search.search(Query.all().overdue(true).build())))
        .containsExactly("late", "unanswered");
  }

  @Test
  void theDateRangeIsInclusive() {
    saved(pending("before", JOAO, CHEMISTRY_2, OCT_01, M1));
    saved(pending("first", JOAO, CHEMISTRY_2, OCT_07, M1));
    saved(pending("last", JOAO, CHEMISTRY_2, OCT_14, M1));
    saved(pending("after", JOAO, CHEMISTRY_2, OCT_21, M1));

    assertThat(ids(search.search(Query.all().from("2026-10-07").to("2026-10-14").build())))
        .containsExactly("last", "first");
  }

  @Test
  void eachPageEndsWithTheCursorOfTheNext() {
    for (String id : List.of("a", "b", "c", "d", "e")) {
      saved(pending(id, JOAO, CHEMISTRY_2, OCT_14, M1));
    }

    Page first = search.search(Query.all().limit(2).build());
    Page second = search.search(Query.all().limit(2).cursor(first.nextCursor()).build());
    Page third = search.search(Query.all().limit(2).cursor(second.nextCursor()).build());

    assertThat(ids(first)).containsExactly("e", "d");
    assertThat(ids(second)).containsExactly("c", "b");
    assertThat(ids(third)).containsExactly("a");
    assertThat(third.nextCursor()).isNull();
    assertThat(search.search(Query.all().limit(5).build()).nextCursor()).isNull();
  }

  @Test
  void c17APageEndsShortWhenItsReadsRunOutAndTheNextOneGoesOn() {
    for (int i = 0; i < 600; i++) {
      saved(pending(String.format("p%03d", i), JOAO, CHEMISTRY_2, OCT_21, M1));
    }
    saved(
        inStatus(
            pending("covered", ANA, PHYSICS_1, OCT_01, M1), SubstitutionStatus.CONFIRMED, MARIA));

    Page first = search.search(Query.all().statuses("CONFIRMED").build());
    Page second =
        search.search(Query.all().statuses("CONFIRMED").cursor(first.nextCursor()).build());

    assertThat(first.items()).isEmpty();
    assertThat(first.nextCursor()).isNotNull();
    assertThat(ids(second)).containsExactly("covered");
    assertThat(second.nextCursor()).isNull();
  }

  @Test
  void theIndexedFilterIsTheMostSelectiveOne() {
    search.search(
        Query.all().type("CLASS_SWAP").review(true).course("adm").subject("math").build());
    search.search(Query.all().type("CLASS_SWAP").review(true).course("adm").build());
    search.search(Query.all().type("CLASS_SWAP").review(true).build());
    search.search(Query.all().teacher("joao").schoolClass("c2").type("CLASS_SWAP").build());
    search.search(Query.all().schoolClass("c2").subject("math").build());
    search.search(Query.all().type("CLASS_SWAP").statuses("CANCELLED").build());
    search.search(Query.all().statuses("CANCELLED").overdue(true).build());

    assertThat(indexed)
        .extracting(filter -> filter == null ? null : filter.field())
        .containsExactly(
            HistoryField.SUBJECT,
            HistoryField.COURSE,
            HistoryField.REVIEW_REQUIRED,
            HistoryField.PARTICIPANT,
            HistoryField.CLASS,
            HistoryField.TYPE,
            null);
  }

  @Test
  void aMalformedQueryAnswers400OnItsField() {
    assertInvalid(Query.all().from("14/10/2026"), "date_from", FieldErrorCode.INVALID_FORMAT);
    assertInvalid(
        Query.all().from("2026-10-14").to("2026-10-07"),
        "date_to",
        FieldErrorCode.START_NOT_BEFORE_END);
    assertInvalid(Query.all().teacher("a b"), "teacher_id", FieldErrorCode.INVALID_FORMAT);
    assertInvalid(Query.all().schoolClass("c/2"), "class_id", FieldErrorCode.INVALID_FORMAT);
    assertInvalid(Query.all().statuses("DONE"), "status", FieldErrorCode.INVALID_VALUE);
    assertInvalid(Query.all().type("SWAP"), "substitution_type", FieldErrorCode.INVALID_VALUE);
    assertInvalid(Query.all().limit(0), "limit", FieldErrorCode.INVALID_VALUE);
    assertInvalid(Query.all().limit(101), "limit", FieldErrorCode.INVALID_VALUE);
    assertInvalid(Query.all().rawLimit("ten"), "limit", FieldErrorCode.INVALID_VALUE);
    assertInvalid(Query.all().rawOverdue("yes"), "overdue", FieldErrorCode.INVALID_VALUE);
    assertInvalid(Query.all().cursor("not a cursor"), "cursor", FieldErrorCode.INVALID_VALUE);
  }

  private void assertInvalid(Query query, String field, FieldErrorCode code) {
    assertThatThrownBy(() -> search.search(query.build()))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.VALIDATION_ERROR);
              assertThat(ex.violations())
                  .extracting(FieldViolation::field, FieldViolation::code)
                  .containsExactly(tuple(field, code));
            });
  }

  private static final class Query {
    private String from;
    private String to;
    private String teacher;
    private String course;
    private String schoolClass;
    private String subject;
    private List<String> statuses = List.of();
    private String type;
    private String overdue;
    private String review;
    private String cursor;
    private String limit;
    private String leave;
    private String group;

    static Query all() {
      return new Query();
    }

    Query from(String value) {
      from = value;
      return this;
    }

    Query to(String value) {
      to = value;
      return this;
    }

    Query teacher(String value) {
      teacher = value;
      return this;
    }

    Query course(String value) {
      course = value;
      return this;
    }

    Query schoolClass(String value) {
      schoolClass = value;
      return this;
    }

    Query subject(String value) {
      subject = value;
      return this;
    }

    Query statuses(String... values) {
      statuses = List.of(values);
      return this;
    }

    Query type(String value) {
      type = value;
      return this;
    }

    Query overdue(boolean value) {
      overdue = String.valueOf(value);
      return this;
    }

    Query review(boolean value) {
      review = String.valueOf(value);
      return this;
    }

    Query rawLimit(String value) {
      limit = value;
      return this;
    }

    Query rawOverdue(String value) {
      overdue = value;
      return this;
    }

    Query cursor(String value) {
      cursor = value;
      return this;
    }

    Query limit(int value) {
      limit = String.valueOf(value);
      return this;
    }

    Query leave(String id) {
      leave = id;
      return this;
    }

    Query grouped() {
      group = "true";
      return this;
    }

    SearchQuery build() {
      return new SearchQuery(
          from,
          to,
          teacher,
          course,
          schoolClass,
          subject,
          statuses,
          type,
          overdue,
          review,
          cursor,
          limit,
          leave,
          group);
    }
  }
}
