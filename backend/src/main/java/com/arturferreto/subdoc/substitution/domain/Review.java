package com.arturferreto.subdoc.substitution.domain;

import java.time.Instant;
import java.util.Objects;

public record Review(ReviewReasonCode reason, ScheduleSide side, Instant flaggedAt) {

  public Review {
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(flaggedAt, "flaggedAt");
  }

  public Review(ReviewReasonCode reason, Instant flaggedAt) {
    this(reason, ScheduleSide.MAIN, flaggedAt);
  }

  public boolean sticky() {
    return reason == ReviewReasonCode.PARTICIPANT_DEACTIVATED
        || reason == ReviewReasonCode.DEPENDENCY_LOST;
  }

  public boolean aboutTheSubstitute() {
    return side == ScheduleSide.SWAP
        || reason == ReviewReasonCode.REQUESTER_IS_SUBSTITUTE
        || reason == ReviewReasonCode.SUBSTITUTE_SCHEDULE_CONFLICT
        || reason == ReviewReasonCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT;
  }
}
