package com.arturferreto.subdoc.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class UserIdTest {

  @Test
  void acceptsFirestoreAutoIds() {
    assertThat(new UserId("aZ09_-x7GkQ2bLmN3pR8").value()).isEqualTo("aZ09_-x7GkQ2bLmN3pR8");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"a/b", "..", "a b", "ação"})
  void refusesIdsThatCouldEscapeTheCollection(String value) {
    assertThatThrownBy(() -> new UserId(value)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void refusesIdsLongerThan64Characters() {
    assertThatThrownBy(() -> new UserId("a".repeat(65)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new UserId("a".repeat(64)).value()).hasSize(64);
  }
}
