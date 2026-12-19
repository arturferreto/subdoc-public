package com.arturferreto.subdoc.notification.application.port;

import java.time.Duration;
import java.util.List;
import java.util.Map;

public interface PushSender {

  record Push(String token, String title, String body, Map<String, String> data) {}

  enum Outcome {
    SENT,
    INVALID_TOKEN,
    FAILED
  }

  record Result(Outcome outcome, String errorCode) {}

  List<Result> send(List<Push> pushes, Duration timeout);
}
