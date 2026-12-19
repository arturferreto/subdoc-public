package com.arturferreto.subdoc.notification.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AppVersionTest {

  @Test
  void comparesNumericallyAndRefusesWhatItCannotRead() {
    assertThat(AppVersion.atLeast("1.1.0", "1.1.0")).isTrue();
    assertThat(AppVersion.atLeast("1.10.0", "1.9.0")).isTrue();
    assertThat(AppVersion.atLeast("2.0.0", "1.1.0")).isTrue();
    assertThat(AppVersion.atLeast("1.1.0-rc.1", "1.1.0")).isTrue();
    assertThat(AppVersion.atLeast("1.0.9", "1.1.0")).isFalse();
    assertThat(AppVersion.atLeast("1.0.0", "1.1.0")).isFalse();
    assertThat(AppVersion.atLeast(null, "1.1.0")).isFalse();
    assertThat(AppVersion.atLeast("", "1.1.0")).isFalse();
    assertThat(AppVersion.atLeast("1.1", "1.1.0")).isFalse();
    assertThat(AppVersion.atLeast("x.y.z", "1.1.0")).isFalse();
  }
}
