package com.arturferreto.subdoc.importing.domain;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;

public final class ImportTexts {

  private static final Locale PT_BR = Locale.of("pt", "BR");
  private static final ResourceBundle BUNDLE =
      ResourceBundle.getBundle("i18n.messages", Locale.ROOT);

  private ImportTexts() {}

  public static String text(String key, String... args) {
    return new MessageFormat(BUNDLE.getString("import." + key), PT_BR).format(args);
  }

  public static String error(String code) {
    return text(
        BUNDLE.containsKey("import.error." + code) ? "error." + code : "error.INVALID_VALUE");
  }
}
