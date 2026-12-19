package com.arturferreto.subdoc.notification.application;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.notification.application.port.DeviceStore;
import com.arturferreto.subdoc.notification.application.port.DeviceStore.Device;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class ManageDevices {

  private static final Pattern INSTALLATION_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");
  private static final int MAX_TOKEN = 4096;
  private static final int MAX_APP_VERSION = 32;
  private static final List<String> PLATFORMS = List.of("ANDROID", "IOS");

  private final DeviceStore devices;
  private final Clock clock;

  public ManageDevices(DeviceStore devices, Clock clock) {
    this.devices = devices;
    this.clock = clock;
  }

  public void register(
      CurrentUser user,
      String installationId,
      String fcmToken,
      String platform,
      String appVersion) {
    List<FieldViolation> violations = new ArrayList<>();
    if (!INSTALLATION_ID.matcher(installationId).matches()) {
      violations.add(
          new FieldViolation(
              "installation_id", FieldErrorCode.INVALID_FORMAT, "installation_id is malformed"));
    }
    if (fcmToken == null || fcmToken.isBlank()) {
      violations.add(
          new FieldViolation("fcm_token", FieldErrorCode.REQUIRED, "fcm_token is required"));
    } else if (fcmToken.length() > MAX_TOKEN) {
      violations.add(
          new FieldViolation("fcm_token", FieldErrorCode.MAX_LENGTH, "At most 4096 characters"));
    }
    if (platform == null) {
      violations.add(
          new FieldViolation("platform", FieldErrorCode.REQUIRED, "platform is required"));
    } else if (!PLATFORMS.contains(platform)) {
      violations.add(
          new FieldViolation("platform", FieldErrorCode.INVALID_VALUE, "ANDROID or IOS"));
    }
    if (appVersion != null && appVersion.length() > MAX_APP_VERSION) {
      violations.add(
          new FieldViolation("app_version", FieldErrorCode.MAX_LENGTH, "At most 32 characters"));
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    devices.register(
        new Device(installationId, user.id(), fcmToken, appVersion),
        platform,
        appVersion,
        clock.instant());
  }

  public void unregister(CurrentUser user, String installationId) {
    if (INSTALLATION_ID.matcher(installationId).matches()) {
      devices.unregister(installationId, user.id());
    }
  }
}
