package com.arturferreto.subdoc.notification.application.port;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface DeviceStore {

  record Device(String installationId, UserId userId, String fcmToken, String appVersion) {}

  void register(Device device, String platform, String appVersion, Instant now);

  void unregister(String installationId, UserId userId);

  Map<UserId, List<Device>> of(Collection<UserId> userIds);

  void removeStale(Device device);
}
