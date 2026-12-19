package com.arturferreto.subdoc.notification.adapter.fcm;

import com.arturferreto.subdoc.notification.application.port.PushSender;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

class LoggingPushSender implements PushSender {

  private static final Logger log = LoggerFactory.getLogger(LoggingPushSender.class);

  @Override
  public List<Result> send(List<Push> pushes, Duration timeout) {
    pushes.forEach(
        push -> log.info("Push not sent (no FCM locally): {} {}", push.title(), push.data()));
    return pushes.stream().map(push -> new Result(Outcome.SENT, null)).toList();
  }
}
