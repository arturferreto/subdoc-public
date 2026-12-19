package com.arturferreto.subdoc.identity.application.port;

import com.arturferreto.subdoc.identity.domain.UserId;

public interface DeviceRegistry {

  void removeAllOf(UserId userId);
}
