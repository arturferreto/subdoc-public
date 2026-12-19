package com.arturferreto.subdoc.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.application.port.DeviceStore;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ManageDevicesTest {

  private static final Instant NOW = Instant.parse("2026-10-14T13:00:00Z");
  private static final CurrentUser ANA = new CurrentUser(new UserId("ana"), Role.TEACHER, "a@x");

  private final List<String> calls = new ArrayList<>();

  private final ManageDevices devices =
      new ManageDevices(
          new DeviceStore() {
            @Override
            public void register(Device device, String platform, String appVersion, Instant now) {
              calls.add("register " + device + " " + platform + " " + appVersion + " " + now);
            }

            @Override
            public void unregister(String installationId, UserId userId) {
              calls.add("unregister " + installationId + " " + userId.value());
            }

            @Override
            public Map<UserId, List<Device>> of(Collection<UserId> userIds) {
              return Map.of();
            }

            @Override
            public void removeStale(Device device) {}
          },
          Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void theCurrentUserRegistersAndRemovesTheirDevice() {
    devices.register(ANA, "inst-1", "token", "ANDROID", "1.0.0");
    devices.unregister(ANA, "inst-1");

    assertThat(calls)
        .containsExactly(
            "register Device[installationId=inst-1, userId=ana, fcmToken=token, appVersion=1.0.0] ANDROID 1.0.0 "
                + NOW,
            "unregister inst-1 ana");
  }

  @Test
  void eachMalformedFieldHasItsCodeAndNothingIsWritten() {
    assertThatThrownBy(() -> devices.register(ANA, "a/b", " ", "WINDOWS", "x".repeat(33)))
        .isInstanceOfSatisfying(
            DomainException.class,
            e ->
                assertThat(e.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(
                        tuple("installation_id", FieldErrorCode.INVALID_FORMAT),
                        tuple("fcm_token", FieldErrorCode.REQUIRED),
                        tuple("platform", FieldErrorCode.INVALID_VALUE),
                        tuple("app_version", FieldErrorCode.MAX_LENGTH)));
    assertThatThrownBy(() -> devices.register(ANA, "inst-1", "t".repeat(4097), null, null))
        .isInstanceOfSatisfying(
            DomainException.class,
            e ->
                assertThat(e.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(
                        tuple("fcm_token", FieldErrorCode.MAX_LENGTH),
                        tuple("platform", FieldErrorCode.REQUIRED)));
    devices.unregister(ANA, "a/b");
    assertThat(calls).isEmpty();
  }
}
