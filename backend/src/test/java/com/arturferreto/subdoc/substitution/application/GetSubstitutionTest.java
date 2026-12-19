package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.GetSubstitution.SubstitutionView;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import org.junit.jupiter.api.Test;

class GetSubstitutionTest {

  private final InMemorySubstitutionStore store = new InMemorySubstitutionStore();
  private final GetSubstitution get = new GetSubstitution(store);
  private final Substitution substitution = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1);

  private SubstitutionView as(UserId user, Role role) {
    store.inTransaction(
        tx -> {
          tx.save(substitution);
          return null;
        });
    return get.get(new CurrentUser(user, role, "x@y"), "s1");
  }

  @Test
  void theRequesterAndAnyAdminReadTheJustification() {
    assertThat(as(JOAO.id(), Role.TEACHER).justification()).isEqualTo("Consulta médica");
    assertThat(as(new UserId("dir"), Role.ADMIN).justificationVisible()).isTrue();
  }

  @Test
  void anotherTeacherSeesTheDetailWithoutTheJustification() {
    SubstitutionView view = as(MARIA.id(), Role.TEACHER);

    assertThat(view.substitution().id()).isEqualTo(substitution.id());
    assertThat(view.justificationVisible()).isFalse();
    assertThat(view.justification()).isNull();
  }

  @Test
  void anUnknownOrMalformedIdIsNotFound() {
    CurrentUser joao = new CurrentUser(JOAO.id(), Role.TEACHER, "x@y");
    for (String id : new String[] {"missing", "a/b"}) {
      assertThatThrownBy(() -> get.get(joao, id))
          .isInstanceOfSatisfying(
              DomainException.class, ex -> assertThat(ex.code()).isEqualTo(ProblemCode.NOT_FOUND));
    }
  }
}
