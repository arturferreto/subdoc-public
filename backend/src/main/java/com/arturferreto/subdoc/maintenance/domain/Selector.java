package com.arturferreto.subdoc.maintenance.domain;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

public record Selector(Map<Field, Set<String>> criteria, LocalDate from, LocalDate to) {

  public enum Field {
    PARTICIPANT,
    REQUESTER,
    COURSE,
    CLASS,
    SUBJECT,
    OFFERING,
    TIME_SLOT,
    WEEKDAY
  }

  public Selector {
    criteria = Map.copyOf(criteria);
  }

  public static Selector where(Field field, String value) {
    return new Selector(Map.of(field, Set.of(value)), null, null);
  }

  public static Selector between(LocalDate from, LocalDate to) {
    return new Selector(Map.of(), from, to);
  }

  public Selector and(Field field, String value) {
    Map<Field, Set<String>> narrowed = new EnumMap<>(Field.class);
    narrowed.putAll(criteria);
    narrowed.put(field, Set.of(value));
    return new Selector(narrowed, from, to);
  }

  public Selector within(LocalDate start, LocalDate end) {
    return new Selector(criteria, start, end);
  }
}
