package com.arturferreto.subdoc.notification.domain;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;

public final class NotificationTexts {

  private static final Locale PT_BR = Locale.of("pt", "BR");
  private static final ResourceBundle BUNDLE =
      ResourceBundle.getBundle("i18n.notifications", Locale.ROOT);

  private NotificationTexts() {}

  public static String text(String key, String... args) {
    return new MessageFormat(BUNDLE.getString(key), PT_BR).format(args);
  }
}
