package com.arturferreto.subdoc.notification.adapter.fcm;

import com.arturferreto.subdoc.notification.application.port.PushSender;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.google.api.core.ApiFuture;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.SendResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

class FcmPushSender implements PushSender {

  static final String CHANNEL = "substitutions";

  static final String SUBSTITUTE_NEEDED_CHANNEL = "substitute-needed";

  private static final int MAX_MESSAGES = 500;

  private final FirebaseMessaging messaging;

  FcmPushSender(FirebaseMessaging messaging) {
    this.messaging = messaging;
  }

  @Override
  public List<Result> send(List<Push> pushes, Duration timeout) {
    long deadline = System.nanoTime() + timeout.toNanos();
    List<Result> results = new ArrayList<>();
    for (int i = 0; i < pushes.size(); i += MAX_MESSAGES) {
      List<Message> messages =
          pushes.subList(i, Math.min(i + MAX_MESSAGES, pushes.size())).stream()
              .map(FcmPushSender::message)
              .toList();
      waitFor(messaging.sendEachAsync(messages), deadline).getResponses().stream()
          .map(FcmPushSender::result)
          .forEach(results::add);
    }
    return results;
  }

  static Message message(Push push) {
    return Message.builder()
        .setToken(push.token())
        .setNotification(
            com.google.firebase.messaging.Notification.builder()
                .setTitle(push.title())
                .setBody(push.body())
                .build())
        .putAllData(push.data())
        .setAndroidConfig(
            AndroidConfig.builder()
                .setPriority(AndroidConfig.Priority.HIGH)
                .setNotification(
                    AndroidNotification.builder()
                        .setChannelId(
                            NotificationType.SUBSTITUTE_NEEDED
                                    .name()
                                    .equals(push.data().get("type"))
                                ? SUBSTITUTE_NEEDED_CHANNEL
                                : CHANNEL)
                        .build())
                .build())
        .build();
  }

  static Result result(SendResponse response) {
    if (response.isSuccessful()) {
      return new Result(Outcome.SENT, null);
    }
    FirebaseMessagingException e = response.getException();
    MessagingErrorCode code = e.getMessagingErrorCode();
    if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.SENDER_ID_MISMATCH) {
      return new Result(Outcome.INVALID_TOKEN, code.name());
    }
    return new Result(
        Outcome.FAILED, code != null ? code.name() : String.valueOf(e.getErrorCode()));
  }

  private static BatchResponse waitFor(ApiFuture<BatchResponse> future, long deadline) {
    try {
      return future.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while sending push", e);
    } catch (ExecutionException | TimeoutException e) {
      future.cancel(true);
      throw new IllegalStateException("FCM did not answer in time", e);
    }
  }
}
