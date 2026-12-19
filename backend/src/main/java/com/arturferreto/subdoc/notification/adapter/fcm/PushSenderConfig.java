package com.arturferreto.subdoc.notification.adapter.fcm;

import com.arturferreto.subdoc.notification.application.port.PushSender;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class PushSenderConfig {

  @Bean
  PushSender pushSender(FirebaseApp firebaseApp, @Value("${app.push.sender}") String sender) {
    return switch (sender) {
      case "fcm" -> new FcmPushSender(FirebaseMessaging.getInstance(firebaseApp));
      case "log" -> new LoggingPushSender();
      default -> throw new IllegalStateException("app.push.sender must be fcm or log: " + sender);
    };
  }
}
