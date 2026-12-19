package com.arturferreto.subdoc.importing.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class CsvFile {

  public static final int MAX_LINES = 5_000;

  public static final int MAX_CELL = 2_000;

  public record Line(int number, Map<String, String> cells) {}

  private CsvFile() {}

  public static List<Line> read(byte[] content, List<String> columns) {
    String text;
    try {
      text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
    } catch (CharacterCodingException e) {
      throw invalid(FieldErrorCode.INVALID_FORMAT, "file.encoding");
    }
    if (text.startsWith("\uFEFF")) {
      text = text.substring(1);
    }
    int firstBreak = text.indexOf('\n');
    String headerLine = firstBreak < 0 ? text : text.substring(0, firstBreak);
    char delimiter = headerLine.contains(",") && !headerLine.contains(";") ? ',' : ';';
    List<List<String>> records = records(text, delimiter);
    if (records.isEmpty() || blank(records.get(0))) {
      throw invalid(FieldErrorCode.REQUIRED, "file.empty");
    }
    List<String> header = new ArrayList<>();
    records.get(0).forEach(cell -> header.add(cell.strip().toLowerCase(Locale.ROOT)));
    while (header.getLast().isEmpty()) {
      header.removeLast();
    }
    if (header.size() != columns.size() || !new HashSet<>(header).containsAll(columns)) {
      throw invalid(FieldErrorCode.INVALID_VALUE, "file.header");
    }
    List<Line> lines = new ArrayList<>();
    for (int i = 1; i < records.size(); i++) {
      List<String> record = records.get(i);
      if (blank(record)) {
        continue;
      }
      if (!blank(record.subList(Math.min(header.size(), record.size()), record.size()))) {
        throw invalid(FieldErrorCode.INVALID_FORMAT, "file.extra-cells", String.valueOf(i + 1));
      }
      if (lines.size() == MAX_LINES) {
        throw invalid(FieldErrorCode.MAX_LENGTH, "file.too-many-lines");
      }
      Map<String, String> cells = new LinkedHashMap<>();
      for (String column : columns) {
        int at = header.indexOf(column);
        String cell = at < record.size() ? cut(record.get(at).strip()) : "";
        cells.put(column, cell.isEmpty() ? null : cell);
      }
      lines.add(new Line(i + 1, cells));
    }
    if (lines.isEmpty()) {
      throw invalid(FieldErrorCode.REQUIRED, "file.empty");
    }
    return lines;
  }

  private static List<List<String>> records(String text, char delimiter) {
    List<List<String>> records = new ArrayList<>();
    List<String> record = new ArrayList<>();
    StringBuilder cell = new StringBuilder();
    boolean quoted = false;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (quoted) {
        if (c != '"') {
          cell.append(c);
        } else if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
          cell.append('"');
          i++;
        } else {
          quoted = false;
        }
      } else if (c == '"' && cell.isEmpty()) {
        quoted = true;
      } else if (c == delimiter) {
        record.add(cell.toString());
        cell.setLength(0);
      } else if (c == '\n' || c == '\r') {
        if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
          i++;
        }
        record.add(cell.toString());
        cell.setLength(0);
        records.add(record);
        record = new ArrayList<>();
      } else {
        cell.append(c);
      }
    }
    if (quoted) {
      throw invalid(FieldErrorCode.INVALID_FORMAT, "file.format");
    }
    if (!cell.isEmpty() || !record.isEmpty()) {
      record.add(cell.toString());
      records.add(record);
    }
    return records;
  }

  private static String cut(String cell) {
    if (cell.length() <= MAX_CELL) {
      return cell;
    }
    int end = MAX_CELL + 1;
    return cell.substring(0, Character.isHighSurrogate(cell.charAt(end - 1)) ? end + 1 : end);
  }

  private static boolean blank(List<String> record) {
    return record.stream().allMatch(String::isBlank);
  }

  private static DomainException invalid(FieldErrorCode code, String key, String... args) {
    return DomainException.invalid("file", code, ImportTexts.text(key, args));
  }
}
