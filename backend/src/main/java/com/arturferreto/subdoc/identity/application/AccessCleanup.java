package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.DeviceRegistry;
import com.arturferreto.subdoc.identity.application.port.IdentityProviderAdmin;
import com.arturferreto.subdoc.identity.domain.UserId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class AccessCleanup {

  private static final Logger log = LoggerFactory.getLogger(AccessCleanup.class);

  private final IdentityProviderAdmin providerAdmin;
  private final DeviceRegistry devices;

  AccessCleanup(IdentityProviderAdmin providerAdmin, DeviceRegistry devices) {
    this.providerAdmin = providerAdmin;
    this.devices = devices;
  }

  void revokeAndRemoveDevices(UserId userId, String firebaseUid) {
    if (firebaseUid != null) {
      try {
        providerAdmin.revokeSessions(firebaseUid);
      } catch (RuntimeException e) {
        log.error("Could not revoke the sessions of user {}", userId, e);
      }
    }
    try {
      devices.removeAllOf(userId);
    } catch (RuntimeException e) {
      log.error("Could not remove the devices of user {}", userId, e);
    }
  }
}
