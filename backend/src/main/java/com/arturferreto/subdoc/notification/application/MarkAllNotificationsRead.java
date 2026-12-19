package com.arturferreto.subdoc.notification.application;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.notification.application.port.NotificationStore;
import java.time.Clock;

public class MarkAllNotificationsRead {

  private final NotificationStore store;
  private final Clock clock;

  public MarkAllNotificationsRead(NotificationStore store, Clock clock) {
    this.store = store;
    this.clock = clock;
  }

  public void markAllRead(CurrentUser user) {
    store.markAllRead(user.id(), clock.instant());
  }
}
