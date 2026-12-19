package com.arturferreto.subdoc.substitution.adapter.web;

import static java.util.stream.Collectors.joining;

import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.ExportRow;
import com.arturferreto.subdoc.substitution.domain.Cancellation;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.context.MessageSource;

final class SubstitutionsCsv {

  private static final Locale PT_BR = Locale.of("pt", "BR");
  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final DateTimeFormatter DATE_TIME =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

  private static final List<String> COLUMNS =
      List.of(
          "requester",
          "substitute",
          "course",
          "class",
          "subject",
          "substitution_date",
          "time_slots",
          "substitution_type",
          "status",
          "justification",
          "created_at",
          "updated_at",
          "confirmed_by",
          "cancelled_by",
          "cancellation_reason",
          "review_required",
          "origin",
          "swap_teacher",
          "swap_subject",
          "swap_date",
          "swap_time_slots");

  private SubstitutionsCsv() {}

  static String of(List<ExportRow> rows, MessageSource messages, ZoneId zone) {
    StringBuilder csv = new StringBuilder("\uFEFF");
    line(csv, COLUMNS.stream().map(column -> text(messages, "export.column." + column)).toList());
    rows.forEach(row -> line(csv, cells(row, messages, zone)));
    return csv.toString();
  }

  static String cell(String value) {
    String safe =
        !value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
    return safe.contains(";") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")
        ? "\"" + safe.replace("\"", "\"\"") + "\""
        : safe;
  }

  private static List<String> cells(ExportRow row, MessageSource messages, ZoneId zone) {
    Substitution s = row.substitution();
    ClassSwap swap = s.classSwap();
    Cancellation cancellation = s.cancellation();
    return List.of(
        s.requester().name(),
        s.substitute() == null ? "" : s.substitute().name(),
        s.lesson().courseName(),
        s.lesson().className(),
        s.lesson().subjectName(),
        DATE.format(s.date()),
        slots(s.timeSlots()),
        text(messages, "export.type." + s.type()),
        text(messages, "export.status." + s.status()),
        s.justification().value(),
        DATE_TIME.format(s.createdAt().atZone(zone)),
        DATE_TIME.format(s.updatedAt().atZone(zone)),
        s.confirmation() == null ? "" : s.confirmation().by().name(),
        cancellation == null || cancellation.by() == null ? "" : cancellation.by().name(),
        cancellation == null
            ? ""
            : cancellation.requesterDeactivated()
                ? text(messages, "export.cancellation.REQUESTER_DEACTIVATED")
                : cancellation.reason(),
        text(messages, s.review() == null ? "export.no" : "export.yes"),
        text(messages, "export.origin." + row.origin()),
        swap == null ? "" : swap.teacher().name(),
        swap == null ? "" : swap.lesson().subjectName(),
        swap == null ? "" : DATE.format(swap.date()),
        swap == null ? "" : slots(swap.timeSlots()));
  }

  private static String slots(List<TimeSlotSnapshot> slots) {
    return slots.stream()
        .map(slot -> slot.range().start() + "–" + slot.range().end())
        .collect(joining(", "));
  }

  private static void line(StringBuilder csv, List<String> cells) {
    csv.append(cells.stream().map(SubstitutionsCsv::cell).collect(joining(";"))).append("\r\n");
  }

  private static String text(MessageSource messages, String key) {
    return messages.getMessage(key, null, PT_BR);
  }
}
