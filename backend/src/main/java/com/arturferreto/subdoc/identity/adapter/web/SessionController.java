package com.arturferreto.subdoc.identity.adapter.web;

import com.arturferreto.subdoc.identity.application.AcceptTerms;
import com.arturferreto.subdoc.identity.application.GetMe;
import com.arturferreto.subdoc.identity.application.StartSession;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.VerifiedIdentity;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SessionController {

  record TermsAcceptanceRequest(String version) {}

  private final StartSession startSession;
  private final GetMe getMe;
  private final AcceptTerms acceptTerms;

  SessionController(StartSession startSession, GetMe getMe, AcceptTerms acceptTerms) {
    this.startSession = startSession;
    this.getMe = getMe;
    this.acceptTerms = acceptTerms;
  }

  @PostMapping("/v1/session")
  ResponseEntity<MeResponse> startSession(@AuthenticationPrincipal VerifiedIdentity identity) {
    return ok(MeResponse.of(startSession.start(identity)));
  }

  @GetMapping("/v1/me")
  ResponseEntity<MeResponse> me(@AuthenticationPrincipal CurrentUser currentUser) {
    return ok(MeResponse.of(getMe.get(currentUser)));
  }

  @PostMapping("/v1/me/terms-acceptance")
  ResponseEntity<MeResponse> acceptTerms(
      @AuthenticationPrincipal CurrentUser currentUser, @RequestBody TermsAcceptanceRequest body) {
    return ok(MeResponse.of(acceptTerms.accept(currentUser, body.version())));
  }

  private static ResponseEntity<MeResponse> ok(MeResponse body) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }
}
