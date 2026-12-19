package com.arturferreto.subdoc.platform.health;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.locks.ReentrantLock;

final class CachedDatabaseProbe implements DatabaseProbe {

  private final DatabaseProbe delegate;
  private final Clock clock;
  private final Duration ttl;
  private final ReentrantLock lock = new ReentrantLock();

  private boolean lastResult;
  private Instant expiresAt = Instant.MIN;

  CachedDatabaseProbe(DatabaseProbe delegate, Clock clock, Duration ttl) {
    this.delegate = delegate;
    this.clock = clock;
    this.ttl = ttl;
  }

  @Override
  public boolean isAvailable() {
    lock.lock();
    try {
      Instant now = clock.instant();
      if (now.isBefore(expiresAt)) {
        return lastResult;
      }
      lastResult = delegate.isAvailable();
      expiresAt = clock.instant().plus(ttl);
      return lastResult;
    } finally {
      lock.unlock();
    }
  }
}
