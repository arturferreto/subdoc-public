package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AllowedActionsFixturesTest {

  private static final Path FIXTURES =
      Path.of("..", "contracts", "fixtures", "allowed-actions.json");

  private record Case(
      Substitution substitution, UserId me, boolean admin, LocalDate today, Instant now) {}

  private static final Map<String, Function<Case, Boolean>> ACTIONS =
      Map.ofEntries(
          Map.entry("ACCEPT", c -> c.substitution().canAnswer(c.me(), c.admin())),
          Map.entry("DECLINE", c -> c.substitution().canAnswer(c.me(), c.admin())),
          Map.entry("WITHDRAW", c -> c.substitution().canWithdraw(c.me(), c.now(), CAMPUS)),
          Map.entry(
              "VOLUNTEER", c -> c.substitution().canVolunteer(c.me(), c.admin(), c.now(), CAMPUS)),
          Map.entry("CANCEL", c -> c.substitution().canCancel(c.me(), c.admin())),
          Map.entry("REOPEN", c -> c.substitution().canReopen(c.me(), c.admin(), c.today())),
          Map.entry(
              "VIEW_JUSTIFICATION", c -> c.substitution().canReadJustification(c.me(), c.admin())),
          Map.entry("EDIT", c -> c.substitution().canEdit(c.me(), c.admin())),
          Map.entry("EDIT_JUSTIFICATION", c -> c.substitution().canEditJustification(c.me())),
          Map.entry(
              "CHANGE_SUBSTITUTE", c -> c.substitution().canChangeSubstitute(c.me(), c.admin())),
          Map.entry(
              "REMOVE_SUBSTITUTE", c -> c.substitution().canRemoveSubstitute(c.me(), c.admin())));

  @Test
  void theDomainAgreesWithEveryCase() {
    JsonNode cases = JsonMapper.builder().build().readTree(FIXTURES.toFile()).get("cases");

    assertThat(cases.size()).isPositive();
    for (JsonNode fixture : cases) {
      JsonNode s = fixture.get("substitution");
      Person requester = new Person(new UserId(s.get("requester_id").asString()), "Requester");
      JsonNode substituteId = s.get("substitute_teacher_id");
      Person substitute =
          substituteId.isNull() ? null : new Person(new UserId(substituteId.asString()), "Sub");
      LocalDate date = LocalDate.parse(s.get("substitution_date").asString());
      Substitution created =
          s.has("substitution_type") && s.get("substitution_type").asString().equals("CLASS_SWAP")
              ? Substitution.createSwap(
                  new SubstitutionId("s1"),
                  requester,
                  requester,
                  CHEMISTRY_2,
                  date,
                  List.of(M1),
                  Justification.of("Congresso"),
                  new ClassSwap(
                      substitute == null ? new Person(new UserId("bia"), "Sub") : substitute,
                      MATH_2,
                      LocalDate.parse(s.get("swap_date").asString()),
                      List.of(M3)),
                  NOW)
              : pending("s1", requester, CHEMISTRY_2, date, M1);
      Substitution substitution =
          inStatus(created, SubstitutionStatus.valueOf(s.get("status").asString()), substitute);
      assertThat(substitution.participantIds().stream().map(UserId::value).toList())
          .as(fixture.get("name").asString() + ": participant_ids")
          .containsExactlyElementsOf(
              s.get("participant_ids").valueStream().map(JsonNode::asString).toList());
      Case c =
          new Case(
              substitution,
              new UserId(fixture.get("me").get("id").asString()),
              fixture.get("me").get("role").asString().equals("ADMIN"),
              LocalDate.parse(fixture.get("today").asString()),
              fixture.has("now")
                  ? OffsetDateTime.parse(fixture.get("now").asString()).toInstant()
                  : LocalDate.parse(fixture.get("today").asString())
                      .atStartOfDay(CAMPUS)
                      .toInstant());
      fixture
          .get("expected")
          .properties()
          .forEach(
              expected ->
                  assertThat(ACTIONS.get(expected.getKey()).apply(c))
                      .as(fixture.get("name").asString() + ": " + expected.getKey())
                      .isEqualTo(expected.getValue().asBoolean()));
    }
  }
}
