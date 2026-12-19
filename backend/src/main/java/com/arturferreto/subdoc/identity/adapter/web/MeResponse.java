package com.arturferreto.subdoc.identity.adapter.web;

import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.TermsAcceptance;
import com.arturferreto.subdoc.identity.domain.User;

public record MeResponse(
    String id,
    String name,
    String email,
    Role role,
    boolean isActive,
    String photoUrl,
    boolean canSubstitute,
    boolean hasSchedule,
    TermsAcceptance termsAcceptance) {

  static MeResponse of(User user) {
    return new MeResponse(
        user.id().value(),
        user.name(),
        user.email().value(),
        user.role(),
        user.active(),
        user.photoUrl(),
        user.canSubstitute(),
        user.hasSchedule(),
        user.termsAcceptance());
  }
}
