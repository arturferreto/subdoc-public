package com.arturferreto.subdoc.notification.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public record Delivery(
    PushStatus pushStatus, int attempts, Instant nextAttemptAt, String lastErrorCode) {

  public enum PushStatus {
    PENDING,
    SENT,
    FAILED,
    SKIPPED
  }

  public static final int MAX_ATTEMPTS = 5;

  static final Duration FIRST_RESEND = Duration.ofMinutes(1);

  static final Duration BACKOFF = Duration.ofMinutes(15);

  public Delivery {
    Objects.requireNonNull(pushStatus, "pushStatus");
  }

  public static Delivery pending(Instant createdAt) {
    return new Delivery(PushStatus.PENDING, 0, createdAt.plus(FIRST_RESEND), null);
  }

  public Delivery sent() {
    return new Delivery(PushStatus.SENT, attempts + 1, null, null);
  }

  public Delivery skipped() {
    return new Delivery(PushStatus.SKIPPED, attempts, null, null);
  }

  public Delivery failed(String errorCode, Instant now) {
    int failures = attempts + 1;
    return failures >= MAX_ATTEMPTS
        ? new Delivery(PushStatus.FAILED, failures, null, errorCode)
        : new Delivery(
            PushStatus.PENDING,
            failures,
            now.plus(BACKOFF.multipliedBy(1L << (failures - 1))),
            errorCode);
  }
}
