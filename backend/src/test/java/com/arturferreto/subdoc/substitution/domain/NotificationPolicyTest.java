package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.NotificationTexts;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy.Notice;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class NotificationPolicyTest {

  private static final Person CID = new Person(new UserId("cid"), "Cid Moura");
  private static final String JUSTIFICATION = "Consulta médica";
  private static final String REASON = "Tenho reunião no mesmo horário";

  private final List<Notice> seen = new ArrayList<>();

  private static Substitution waiting(Person createdBy) {
    return Substitution.create(
        new SubstitutionId("s1"),
        JOAO,
        createdBy,
        MARIA,
        CHEMISTRY_2,
        WEDNESDAY,
        List.of(M1),
        Justification.of(JUSTIFICATION),
        SubstitutionType.ACTIVITY_APPLICATION,
        true,
        NOW);
  }

  private static Substitution pendingOne(Person createdBy) {
    return Substitution.create(
        new SubstitutionId("s1"),
        JOAO,
        createdBy,
        null,
        CHEMISTRY_2,
        WEDNESDAY,
        List.of(M1),
        Justification.of(JUSTIFICATION),
        SubstitutionType.ACTIVITY_APPLICATION,
        true,
        NOW);
  }

  private List<String> rows(List<Notice> notices) {
    seen.addAll(notices);
    return notices.stream()
        .map(n -> (n.to() == null ? "ADMINS" : n.to().value()) + " " + n.type())
        .toList();
  }

  @AfterEach
  void neverTheJustificationNorAReason() {
    assertThat(seen)
        .allSatisfy(
            n -> {
              assertThat(n.substitutionId()).isEqualTo(new SubstitutionId("s1"));
              assertThat(n.title() + n.message()).doesNotContain(JUSTIFICATION, REASON);
            });
  }

  @Test
  void everyTextKeyThePolicyAsksForIsInTheBundle() throws Exception {
    String source =
        Files.readString(
            Path.of(
                "src/main/java/com/arturferreto/subdoc/substitution/domain/NotificationPolicy.java"));
    Set<String> keys = new TreeSet<>();
    Matcher constant = Pattern.compile("\"([A-Z][A-Z_]*(\\.[a-z-]+)?)\"").matcher(source);
    while (constant.find()) {
      keys.add(constant.group(1));
    }
    Matcher direct = Pattern.compile("text\\(\\s*\"([^\"]+)\"").matcher(source);
    while (direct.find()) {
      String key = direct.group(1);
      if (key.endsWith(".")) {
        Arrays.stream(DayOfWeek.values()).forEach(day -> keys.add(key + day));
      } else {
        keys.add(key);
      }
    }

    assertThat(keys).contains("lesson", "lesson.swap", "about", "see-reason", "day.SATURDAY");
    assertThat(keys).hasSizeGreaterThan(30);
    assertThat(keys)
        .allSatisfy(
            key ->
                assertThatCode(() -> NotificationTexts.text(key))
                    .as(key)
                    .doesNotThrowAnyException());
  }

  @Test
  void rows1And2CreatedWithASubstitute() {
    assertThat(rows(NotificationPolicy.created(waiting(JOAO))))
        .containsExactly("maria SUBSTITUTE_REQUESTED", "ADMINS ADMIN_NEW_SUBSTITUTION");
  }

  @Test
  void row3CreatedByAnAdminTellsTheRequesterBeforeTheAdmins() {
    assertThat(rows(NotificationPolicy.created(waiting(ADMIN))))
        .containsExactly(
            "maria SUBSTITUTE_REQUESTED",
            "joao SUBSTITUTION_CREATED_FOR_YOU",
            "ADMINS ADMIN_NEW_SUBSTITUTION");
  }

  @Test
  void rows4And5CreatedWithoutASubstituteTellTheAdminsOnlyOnce() {
    assertThat(rows(NotificationPolicy.created(pendingOne(JOAO))))
        .containsExactly("ADMINS ADMIN_PENDING_SUBSTITUTE");
    assertThat(rows(NotificationPolicy.created(pendingOne(ADMIN))))
        .containsExactly("joao SUBSTITUTION_CREATED_FOR_YOU", "ADMINS ADMIN_PENDING_SUBSTITUTE");
  }

  @Test
  void row6ASubstituteSetByTheRequester() {
    Edited edited =
        pendingOne(JOAO)
            .edit(JOAO, false, new Changes(null, null, null, null, Patch.of(MARIA)), true, NOW);

    assertThat(rows(NotificationPolicy.edited(edited, JOAO)))
        .containsExactly("maria SUBSTITUTE_REQUESTED");
  }

  @Test
  void rows6To8TheSubstituteChangedByAnAdmin() {
    Edited edited =
        waiting(JOAO)
            .edit(ADMIN, true, new Changes(null, null, null, null, Patch.of(CID)), true, NOW);

    List<Notice> notices = NotificationPolicy.edited(edited, ADMIN);

    assertThat(rows(notices))
        .containsExactly(
            "cid SUBSTITUTE_REQUESTED", "maria SUBSTITUTE_REMOVED", "joao SUBSTITUTION_UPDATED");
    assertThat(notices.get(1).title()).isEqualTo("Você saiu da substituição");
  }

  @Test
  void rows9To11TheSubstituteRemoved() {
    Changes remove = new Changes(null, null, null, null, Patch.of(null));

    assertThat(
            rows(
                NotificationPolicy.edited(
                    waiting(JOAO).edit(JOAO, false, remove, true, NOW), JOAO)))
        .containsExactly("maria SUBSTITUTE_REMOVED", "ADMINS ADMIN_PENDING_SUBSTITUTE");
    assertThat(
            rows(
                NotificationPolicy.edited(
                    waiting(JOAO).edit(ADMIN, true, remove, true, NOW), ADMIN)))
        .containsExactly(
            "maria SUBSTITUTE_REMOVED",
            "joao SUBSTITUTE_REMOVED",
            "ADMINS ADMIN_PENDING_SUBSTITUTE");
  }

  @Test
  void rows19And20AnEditWithoutANewAcceptance() {
    Changes slots = new Changes(null, null, List.of(M2), null);

    assertThat(
            rows(
                NotificationPolicy.edited(waiting(JOAO).edit(JOAO, false, slots, true, NOW), JOAO)))
        .containsExactly("maria SUBSTITUTION_UPDATED");
    assertThat(
            rows(
                NotificationPolicy.edited(
                    pendingOne(JOAO).edit(ADMIN, true, slots, true, NOW), ADMIN)))
        .containsExactly("joao SUBSTITUTION_UPDATED");
  }

  @Test
  void rows21And22AnEditThatNeedsANewAcceptance() {
    Substitution confirmed = inStatus(waiting(JOAO), SubstitutionStatus.CONFIRMED, MARIA);
    Edited edited =
        confirmed.edit(ADMIN, true, new Changes(null, null, List.of(M2), null), true, NOW);

    List<Notice> notices = NotificationPolicy.edited(edited, ADMIN);

    assertThat(rows(notices))
        .containsExactly("maria SUBSTITUTION_UPDATED", "joao SUBSTITUTION_UPDATED");
    assertThat(notices.getFirst().title())
        .isEqualTo("Ana Admin alterou a substituição: confirme novamente");
    assertThat(notices.getLast().title()).isEqualTo("Ana Admin alterou a substituição");
  }

  @Test
  void row33TheJustificationAloneTellsNobody() {
    Edited edited =
        waiting(JOAO)
            .edit(JOAO, false, new Changes(null, null, null, Justification.of("Exame")), true, NOW);

    assertThat(NotificationPolicy.edited(edited, JOAO)).isEmpty();
  }

  @Test
  void rows12And13TheAcceptance() {
    assertThat(rows(NotificationPolicy.accepted(waiting(JOAO).accept(MARIA, false, NOW))))
        .containsExactly("joao SUBSTITUTE_ACCEPTED");
    List<Notice> onBehalf = NotificationPolicy.accepted(waiting(JOAO).accept(ADMIN, true, NOW));
    assertThat(rows(onBehalf))
        .containsExactly("joao SUBSTITUTE_ACCEPTED", "maria ACTED_ON_YOUR_BEHALF");
    assertThat(onBehalf.getFirst().title()).isEqualTo("Ana Admin aceitou em nome de Maria Souza");
    assertThat(onBehalf.getLast().title()).isEqualTo("Ana Admin aceitou em seu nome");
  }

  @Test
  void rows14To16TheDecline() {
    Substitution waiting = waiting(JOAO);

    List<Notice> declined =
        NotificationPolicy.released(waiting, waiting.decline(MARIA, false, REASON, NOW));
    assertThat(rows(declined))
        .containsExactly("joao SUBSTITUTE_DECLINED", "ADMINS ADMIN_PENDING_SUBSTITUTE");
    assertThat(declined.getFirst().title()).isEqualTo("Maria Souza recusou");
    assertThat(declined.getFirst().message())
        .isEqualTo("Qua, 14/10 · 08:20–09:10 · Química · 2º Ano · Toque para ver o motivo");
    assertThat(
            rows(NotificationPolicy.released(waiting, waiting.decline(ADMIN, true, REASON, NOW))))
        .containsExactly(
            "joao SUBSTITUTE_DECLINED",
            "maria ACTED_ON_YOUR_BEHALF",
            "ADMINS ADMIN_PENDING_SUBSTITUTE");
  }

  @Test
  void rows17And18TheWithdrawal() {
    Substitution confirmed = inStatus(waiting(JOAO), SubstitutionStatus.CONFIRMED, MARIA);
    Instant early = Instant.parse("2026-10-14T10:00:00Z");

    List<Notice> notices =
        NotificationPolicy.released(confirmed, confirmed.withdraw(MARIA, REASON, early, CAMPUS));

    assertThat(rows(notices))
        .containsExactly("joao SUBSTITUTE_WITHDRAWN", "ADMINS SUBSTITUTE_WITHDRAWN");
    assertThat(notices.getLast().message())
        .isEqualTo("João Silva · Qua, 14/10 · 08:20–09:10 · Química · 2º Ano");
  }

  @Test
  void rows23And24TheCancellation() {
    Substitution waiting = waiting(JOAO);
    assertThat(
            rows(NotificationPolicy.cancelled(waiting, waiting.cancel(ADMIN, true, REASON, NOW))))
        .containsExactly("joao SUBSTITUTION_CANCELLED", "maria SUBSTITUTION_CANCELLED");

    Substitution pending = pendingOne(JOAO);
    assertThat(
            rows(NotificationPolicy.cancelled(pending, pending.cancel(JOAO, false, REASON, NOW))))
        .containsExactly("joao SUBSTITUTION_CANCELLED", "ADMINS SUBSTITUTION_CANCELLED");
  }

  @Test
  void rows25To27TheReopening() {
    Substitution cancelled = waiting(JOAO).cancel(JOAO, false, REASON, NOW);

    assertThat(
            rows(NotificationPolicy.reopened(cancelled, cancelled.reopen(JOAO, false, true, NOW))))
        .containsExactly("maria SUBSTITUTE_REQUESTED");
    assertThat(
            rows(NotificationPolicy.reopened(cancelled, cancelled.reopen(ADMIN, true, true, NOW))))
        .containsExactly("maria SUBSTITUTE_REQUESTED", "joao SUBSTITUTION_REOPENED");
    assertThat(
            rows(NotificationPolicy.reopened(cancelled, cancelled.reopen(JOAO, false, false, NOW))))
        .containsExactly("ADMINS ADMIN_PENDING_SUBSTITUTE");
    assertThat(
            rows(NotificationPolicy.reopened(cancelled, cancelled.reopen(ADMIN, true, false, NOW))))
        .containsExactly("joao SUBSTITUTION_REOPENED", "ADMINS ADMIN_PENDING_SUBSTITUTE");
  }

  @Test
  void row28TheReviewTellsTheSubstituteToo() {
    Substitution flagged =
        waiting(JOAO).flagged(ReviewReasonCode.SUBSTITUTE_SCHEDULE_CONFLICT, NOW);

    assertThat(rows(NotificationPolicy.reviewRequired(flagged)))
        .containsExactly("joao REVIEW_REQUIRED", "maria REVIEW_REQUIRED", "ADMINS REVIEW_REQUIRED");
  }

  @Test
  void rows29To31TheDeactivationCascade() {
    Substitution waiting = waiting(JOAO);

    assertThat(
            rows(
                NotificationPolicy.userDeactivated(
                    waiting, waiting.requesterDeactivated(ADMIN.id(), NOW))))
        .containsExactly("maria SUBSTITUTION_AUTO_CANCELLED");
    Substitution pending = pendingOne(JOAO);
    assertThat(
            NotificationPolicy.userDeactivated(
                pending, pending.requesterDeactivated(ADMIN.id(), NOW)))
        .isEmpty();
    List<Notice> left =
        NotificationPolicy.userDeactivated(waiting, waiting.substituteDeactivated(ADMIN.id(), NOW));
    assertThat(rows(left))
        .containsExactly("joao SUBSTITUTE_REMOVED", "ADMINS ADMIN_PENDING_SUBSTITUTE");
    assertThat(left.getFirst().title()).isEqualTo("Maria Souza deixou a substituição");
  }

  @Test
  void row32TheReminderOfTheDayAndOfEachDayOfASwap() {
    Substitution confirmed = inStatus(waiting(JOAO), SubstitutionStatus.CONFIRMED, MARIA);

    List<Notice> notices = NotificationPolicy.reminder(confirmed, WEDNESDAY);

    assertThat(rows(notices)).containsExactly("joao DAILY_REMINDER", "maria DAILY_REMINDER");
    assertThat(notices.getFirst().title())
        .isEqualTo("Lembrete: Maria Souza substitui você hoje às 08:20");
    assertThat(notices.getLast().title()).isEqualTo("Lembrete: hoje você substitui às 08:20");
    assertThat(notices.getLast().message())
        .isEqualTo("João Silva · Qua, 14/10 · 08:20–09:10 · Química · 2º Ano");

    Substitution swap =
        inStatus(
            swap(
                "s1",
                CHEMISTRY_2,
                WEDNESDAY,
                new ClassSwap(MARIA, MATH_2, FRIDAY, List.of(M3)),
                M1),
            SubstitutionStatus.CONFIRMED,
            MARIA);
    assertThat(rows(NotificationPolicy.reminder(swap, WEDNESDAY)))
        .containsExactly("joao DAILY_REMINDER", "maria DAILY_REMINDER");
    assertThat(NotificationPolicy.reminder(swap, WEDNESDAY))
        .extracting(Notice::title)
        .containsOnly("Lembrete: troca de aula hoje às 08:20");
    assertThat(NotificationPolicy.reminder(swap, FRIDAY))
        .extracting(Notice::title)
        .containsOnly("Lembrete: troca de aula hoje às 10:20");
  }

  @Test
  void theTextsNameTheRequesterForTheOthersAndTheSwapShowsBothDays() {
    List<Notice> notices = NotificationPolicy.created(waiting(JOAO));
    seen.addAll(notices);
    assertThat(notices.getFirst().title()).isEqualTo("Indicação para substituir");
    assertThat(notices.getFirst().message())
        .isEqualTo("João Silva · Qua, 14/10 · 08:20–09:10 · Química · 2º Ano");

    Substitution swap =
        swap("s1", CHEMISTRY_2, WEDNESDAY, new ClassSwap(MARIA, MATH_2, FRIDAY, List.of(M3)), M1);
    List<Notice> swapped = NotificationPolicy.created(swap);
    seen.addAll(swapped);
    assertThat(swapped.getFirst().title()).isEqualTo("Pedido de troca de aula");
    assertThat(swapped.getFirst().message())
        .isEqualTo("João Silva · Qua, 14/10 ↔ Sex, 16/10 · 2º Ano");
    assertThat(NotificationPolicy.accepted(swap.accept(MARIA, false, NOW)).getFirst().title())
        .isEqualTo("Maria Souza aceitou a troca");
  }

  @Test
  void aCreationByAnAdminNamesTheAdmin() {
    List<Notice> notices =
        NotificationPolicy.created(pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1));
    seen.addAll(notices);
    assertThat(notices)
        .extracting(Notice::type)
        .doesNotContain(NotificationType.SUBSTITUTION_CREATED_FOR_YOU);

    List<Notice> forJoao = NotificationPolicy.created(pendingOne(ADMIN));
    seen.addAll(forJoao);
    assertThat(forJoao.getFirst().title())
        .isEqualTo("Ana Admin registrou uma substituição em seu nome");
    assertThat(forJoao.getFirst().message())
        .isEqualTo("Qua, 14/10 · 08:20–09:10 · Química · 2º Ano");
  }
}
