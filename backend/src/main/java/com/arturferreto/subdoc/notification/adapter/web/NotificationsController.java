package com.arturferreto.subdoc.notification.adapter.web;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.notification.application.ManageDevices;
import com.arturferreto.subdoc.notification.application.MarkAllNotificationsRead;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class NotificationsController {

  record DeviceRequest(String fcmToken, String platform, String appVersion) {}

  private final ManageDevices devices;
  private final MarkAllNotificationsRead markAllRead;

  NotificationsController(ManageDevices devices, MarkAllNotificationsRead markAllRead) {
    this.devices = devices;
    this.markAllRead = markAllRead;
  }

  @PutMapping("/v1/me/devices/{installation_id}")
  ResponseEntity<Void> registerDevice(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable("installation_id") String installationId,
      @RequestBody DeviceRequest body) {
    devices.register(user, installationId, body.fcmToken(), body.platform(), body.appVersion());
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/v1/me/devices/{installation_id}")
  ResponseEntity<Void> unregisterDevice(
      @AuthenticationPrincipal CurrentUser user,
      @PathVariable("installation_id") String installationId) {
    devices.unregister(user, installationId);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/v1/notifications/read-all")
  ResponseEntity<Void> readAll(@AuthenticationPrincipal CurrentUser user) {
    markAllRead.markAllRead(user);
    return ResponseEntity.noContent().build();
  }
}
