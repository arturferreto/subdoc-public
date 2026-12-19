package com.arturferreto.subdoc.identity.adapter.web;

import com.arturferreto.subdoc.identity.adapter.web.UserRequests.CreateUserRequest;
import com.arturferreto.subdoc.identity.application.CreateUser;
import com.arturferreto.subdoc.identity.application.CreateUser.NewUser;
import com.arturferreto.subdoc.identity.application.GetDeactivationImpact;
import com.arturferreto.subdoc.identity.application.ResetUserAccess;
import com.arturferreto.subdoc.identity.application.UpdateUser;
import com.arturferreto.subdoc.identity.application.port.DeactivationCascade.Impact;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.platform.web.IfMatch;
import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@PreAuthorize("hasRole('ADMIN')")
class UsersController {

  static final String MERGE_PATCH_JSON = "application/merge-patch+json";

  private final CreateUser createUser;
  private final UpdateUser updateUser;
  private final ResetUserAccess resetUserAccess;
  private final GetDeactivationImpact getDeactivationImpact;

  UsersController(
      CreateUser createUser,
      UpdateUser updateUser,
      ResetUserAccess resetUserAccess,
      GetDeactivationImpact getDeactivationImpact) {
    this.createUser = createUser;
    this.updateUser = updateUser;
    this.resetUserAccess = resetUserAccess;
    this.getDeactivationImpact = getDeactivationImpact;
  }

  @PostMapping("/v1/users")
  ResponseEntity<UserResponse> create(
      @AuthenticationPrincipal CurrentUser actor, @RequestBody CreateUserRequest body) {
    User user =
        createUser.create(
            actor, new NewUser(body.name(), body.email(), body.role(), body.isActive()));
    return ResponseEntity.created(URI.create("/v1/users/" + user.id().value()))
        .body(UserResponse.of(user));
  }

  @PatchMapping(path = "/v1/users/{userId}", consumes = MERGE_PATCH_JSON)
  ResponseEntity<UserResponse> update(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String userId,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JsonNode body) {
    long version = IfMatch.expectedVersion(ifMatch);
    User user =
        updateUser.update(actor, UserRequests.userId(userId), version, UserRequests.patch(body));
    return ResponseEntity.ok(UserResponse.of(user));
  }

  @GetMapping("/v1/users/{userId}/deactivation-impact")
  ResponseEntity<Impact> deactivationImpact(@PathVariable String userId) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(getDeactivationImpact.impactOf(UserRequests.userId(userId)));
  }

  @PostMapping("/v1/users/{userId}/reset-access")
  ResponseEntity<Void> resetAccess(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String userId,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
    long version = IfMatch.expectedVersion(ifMatch);
    resetUserAccess.reset(actor, UserRequests.userId(userId), version);
    return ResponseEntity.noContent().build();
  }
}
