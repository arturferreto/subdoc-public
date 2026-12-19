package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Delivery;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy.Notice;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OutboxTest {

  private static final Teacher ANA =
      new Teacher(new UserId("ana"), "Ana Lima", Role.TEACHER, true, 1);
  private static final Teacher OFF =
      new Teacher(new UserId("off"), "Otto Fora", Role.TEACHER, false, 0);
  private static final UserId DORA = new UserId("dora");
  private static final UserId EVA = new UserId("eva");

  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(
          id -> List.of(ANA, OFF).stream().filter(t -> t.id().equals(id)).findFirst());

  @BeforeEach
  void admins() {
    store.member(new Member(DORA, "Dora Diretora", null, null, Role.ADMIN, 0));
    store.member(new Member(EVA, "Eva Gestora", null, null, Role.ADMIN, 0));
  }

  private List<Notification> of(UserId actor, Notice... notices) {
    return store.inTransaction(tx -> Outbox.of(tx, actor, List.of(notices), CLOCK));
  }

  private static Notice notice(UserId to, NotificationType type) {
    return new Notice(to, new SubstitutionId("s1"), type, "Título", "Mensagem");
  }

  private static List<String> rows(List<Notification> notifications) {
    return notifications.stream().map(n -> n.userId().value() + " " + n.type()).toList();
  }

  @Test
  void everyAdminIsEveryActiveAdminButTheActor() {
    assertThat(rows(of(DORA, notice(null, NotificationType.ADMIN_PENDING_SUBSTITUTE))))
        .containsExactly("eva ADMIN_PENDING_SUBSTITUTE");
  }

  @Test
  void anAdminNamedPersonallyGetsThatNoticeOnly() {
    assertThat(
            rows(
                of(
                    ANA.id(),
                    notice(DORA, NotificationType.SUBSTITUTE_REQUESTED),
                    notice(null, NotificationType.ADMIN_NEW_SUBSTITUTION))))
        .containsExactly("dora SUBSTITUTE_REQUESTED", "eva ADMIN_NEW_SUBSTITUTION");
  }

  @Test
  void anInactiveOrUnknownPersonGetsNothing() {
    assertThat(
            rows(
                of(
                    DORA,
                    notice(OFF.id(), NotificationType.SUBSTITUTE_REMOVED),
                    notice(new UserId("ghost"), NotificationType.SUBSTITUTE_REMOVED),
                    notice(ANA.id(), NotificationType.SUBSTITUTE_REMOVED))))
        .containsExactly("ana SUBSTITUTE_REMOVED");
  }

  @Test
  void itExpiresInTwelveMonthsAndWaitsForItsPush() {
    Notification notification =
        of(DORA, notice(ANA.id(), NotificationType.SUBSTITUTE_REMOVED)).getFirst();

    assertThat(notification.substitutionId()).isEqualTo("s1");
    assertThat(notification.createdAt()).isEqualTo(NOW);
    assertThat(notification.expiresAt()).isEqualTo(Instant.parse("2027-10-14T13:00:00Z"));
    assertThat(notification.delivery())
        .isEqualTo(new Delivery(Delivery.PushStatus.PENDING, 0, NOW.plusSeconds(60), null));
    assertThat(notification.id()).isNotBlank();
  }
}
