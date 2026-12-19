package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.shared.domain.Texts;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;

public record UniqueKey(String kind, String value) {

  public UniqueKey {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(value, "value");
  }

  public static UniqueKey courseAcronym(String acronym) {
    return new UniqueKey("course_acronym", normalize(acronym));
  }

  public static UniqueKey subjectName(String name) {
    return new UniqueKey("subject_name", normalize(name));
  }

  public static UniqueKey className(CourseId courseId, String name, int year) {
    return new UniqueKey("class_name", courseId.value() + "|" + year + "|" + normalize(name));
  }

  public static UniqueKey timeSlot(Shift shift, LocalTimeRange range) {
    return new UniqueKey("time_slot", shift.name() + "|" + range.start() + "|" + range.end());
  }

  static String normalize(String text) {
    String composed = Normalizer.normalize(text, Normalizer.Form.NFC);
    return Texts.collapse(composed).toLowerCase(Locale.ROOT);
  }
}
