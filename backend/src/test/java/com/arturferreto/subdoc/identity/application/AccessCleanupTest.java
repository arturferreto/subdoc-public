package com.arturferreto.subdoc.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.arturferreto.subdoc.identity.application.port.IdentityProviderAdmin;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AccessCleanupTest {

  private static final UserId ANA = new UserId("ana");

  private final List<UserId> removed = new ArrayList<>();

  @Test
  void aFailedRevocationStillRemovesTheDevices() {
    AccessCleanup cleanup = new AccessCleanup(failingAuth(), removed::add);

    assertThatCode(() -> cleanup.revokeAndRemoveDevices(ANA, "uid-ana")).doesNotThrowAnyException();

    assertThat(removed).containsExactly(ANA);
  }

  @Test
  void aFailedDeviceRemovalStillRevokesAndDoesNotThrow() {
    RecordingIdentityProviderAdmin auth = new RecordingIdentityProviderAdmin();
    AccessCleanup cleanup =
        new AccessCleanup(
            auth,
            userId -> {
              throw new IllegalStateException("Firestore is down");
            });

    assertThatCode(() -> cleanup.revokeAndRemoveDevices(ANA, "uid-ana")).doesNotThrowAnyException();

    assertThat(auth.revoked).containsExactly("uid-ana");
  }

  @Test
  void aUserWhoNeverLoggedInHasNoSessionToRevoke() {
    RecordingIdentityProviderAdmin auth = new RecordingIdentityProviderAdmin();

    new AccessCleanup(auth, removed::add).revokeAndRemoveDevices(ANA, null);

    assertThat(auth.revoked).isEmpty();
    assertThat(removed).containsExactly(ANA);
  }

  private static IdentityProviderAdmin failingAuth() {
    return new RecordingIdentityProviderAdmin() {
      @Override
      public void revokeSessions(String uid) {
        throw new IllegalStateException("Auth is down");
      }
    };
  }
}
