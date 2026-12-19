package com.arturferreto.subdoc.platform.health;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class CachedDatabaseProbeTest {

  private final MutableClock clock = new MutableClock(Instant.parse("2026-10-13T15:00:00Z"));
  private final AtomicInteger reads = new AtomicInteger();
  private final AtomicBoolean up = new AtomicBoolean(true);
  private final DatabaseProbe delegate =
      () -> {
        reads.incrementAndGet();
        return up.get();
      };

  @Test
  void reusesTheResultWithinTheTtl() {
    CachedDatabaseProbe probe = new CachedDatabaseProbe(delegate, clock, Duration.ofSeconds(15));

    assertThat(probe.isAvailable()).isTrue();
    up.set(false);
    clock.advance(Duration.ofSeconds(14));

    assertThat(probe.isAvailable()).isTrue();
    assertThat(reads).hasValue(1);
  }

  @Test
  void probesAgainOnceTheTtlExpires() {
    CachedDatabaseProbe probe = new CachedDatabaseProbe(delegate, clock, Duration.ofSeconds(15));
    probe.isAvailable();
    up.set(false);
    clock.advance(Duration.ofSeconds(15));

    assertThat(probe.isAvailable()).isFalse();
    assertThat(reads).hasValue(2);
  }

  @Test
  void zeroTtlAlwaysProbes() {
    CachedDatabaseProbe probe = new CachedDatabaseProbe(delegate, clock, Duration.ZERO);

    probe.isAvailable();
    probe.isAvailable();

    assertThat(reads).hasValue(2);
  }

  private static final class MutableClock extends Clock {

    private Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneId.of("America/Sao_Paulo");
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
