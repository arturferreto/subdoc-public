package com.arturferreto.subdoc.notification.adapter.config;

import com.arturferreto.subdoc.notification.application.ManageDevices;
import com.arturferreto.subdoc.notification.application.MarkAllNotificationsRead;
import com.arturferreto.subdoc.notification.application.NotificationDispatcher;
import com.arturferreto.subdoc.notification.application.port.DeviceStore;
import com.arturferreto.subdoc.notification.application.port.NotificationStore;
import com.arturferreto.subdoc.notification.application.port.PushSender;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class NotificationConfig {

  @Bean
  NotificationDispatcher notificationDispatcher(
      DeviceStore devices, PushSender sender, NotificationStore store, Clock clock) {
    return new NotificationDispatcher(devices, sender, store, clock);
  }

  @Bean
  MarkAllNotificationsRead markAllNotificationsRead(NotificationStore store, Clock clock) {
    return new MarkAllNotificationsRead(store, clock);
  }

  @Bean
  ManageDevices manageDevices(DeviceStore devices, Clock clock) {
    return new ManageDevices(devices, clock);
  }
}
