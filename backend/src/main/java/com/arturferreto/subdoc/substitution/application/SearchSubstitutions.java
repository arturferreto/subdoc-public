package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.HistoryField;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.HistoryFilter;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.HistoryPosition;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

public class SearchSubstitutions {

  static final int DEFAULT_LIMIT = 20;
  static final int MAX_LIMIT = 100;
  static final int BATCH = 100;
  static final int MAX_READS = 500;

  private static final Set<SubstitutionStatus> OVERDUE =
      EnumSet.of(SubstitutionStatus.PENDING_SUBSTITUTE, SubstitutionStatus.WAITING_CONFIRMATION);

  public record SearchQuery(
      String dateFrom,
      String dateTo,
      String teacherId,
      String courseId,
      String classId,
      String subjectId,
      List<String> statuses,
      String substitutionType,
      String overdue,
      String reviewRequired,
      String cursor,
      String limit,
      String leaveId,
      String groupLeaves) {}

  public record Page(
      List<SubstitutionSummary> items, String nextCursor, Map<String, LeaveCounts> leaves) {

    Page(List<SubstitutionSummary> items, String nextCursor) {
      this(items, nextCursor, Map.of());
    }
  }

  public record LeaveCounts(int lessonCount, Map<SubstitutionStatus, Integer> byStatus) {}

  private record LeaveGroup(List<SubstitutionSummary> lessons, LeaveCounts counts) {}

  private static final Comparator<SubstitutionSummary> NEWEST_FIRST =
      Comparator.comparing(SubstitutionSummary::date)
          .thenComparing(s -> s.range().start(), Comparator.<LocalTime>naturalOrder())
          .thenComparing(s -> s.id().value())
          .reversed();

  private final SubstitutionStore store;
  private final Clock clock;

  public SearchSubstitutions(SubstitutionStore store, Clock clock) {
    this.store = store;
    this.clock = clock;
  }

  private record Plan(
      HistoryFilter indexed,
      LocalDate from,
      LocalDate to,
      Predicate<SubstitutionSummary> matches,
      boolean groupLeaves) {}

  public Page search(SearchQuery query) {
    List<FieldViolation> violations = new ArrayList<>();
    Optional<Plan> plan = plan(query, violations);
    int limit = limit(query.limit(), violations);
    HistoryPosition after = query.cursor() == null ? null : decode(query.cursor(), violations);
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    if (plan.isEmpty()) {
      return new Page(List.of(), null);
    }
    List<SubstitutionSummary> items = new ArrayList<>();
    Map<String, LeaveGroup> groups = new HashMap<>();
    HistoryPosition position = after;
    int reads = 0;
    while (true) {
      List<SubstitutionSummary> batch =
          store.history(plan.get().indexed(), plan.get().from(), plan.get().to(), position, BATCH);
      for (int i = 0; i < batch.size(); i++) {
        SubstitutionSummary item = batch.get(i);
        reads++;
        position = HistoryPosition.of(item);
        if (plan.get().matches().test(item)) {
          if (plan.get().groupLeaves() && item.leave() != null) {
            LeaveGroup group = groups.get(item.leave().id());
            if (group == null) {
              group = group(item.leave().id(), plan.get());
              groups.put(item.leave().id(), group);
              reads += group.counts().lessonCount();
            }
            if (group.lessons().getFirst().id().equals(item.id())) {
              items.addAll(group.lessons());
            }
          } else {
            items.add(item);
          }
        }
        if (items.size() >= limit || reads >= MAX_READS) {
          boolean end = batch.size() < BATCH && i == batch.size() - 1;
          return page(items, end ? null : encode(position), groups);
        }
      }
      if (batch.size() < BATCH) {
        return page(items, null, groups);
      }
    }
  }

  private LeaveGroup group(String leaveId, Plan plan) {
    List<SubstitutionSummary> all = store.findLeaveLessons(leaveId);
    Map<SubstitutionStatus, Integer> byStatus = new EnumMap<>(SubstitutionStatus.class);
    for (SubstitutionStatus status : SubstitutionStatus.values()) {
      byStatus.put(status, (int) all.stream().filter(s -> s.status() == status).count());
    }
    List<SubstitutionSummary> kept =
        all.stream()
            .filter(plan.matches())
            .filter(s -> plan.from() == null || !s.date().isBefore(plan.from()))
            .filter(s -> plan.to() == null || !s.date().isAfter(plan.to()))
            .sorted(NEWEST_FIRST)
            .toList();
    return new LeaveGroup(kept, new LeaveCounts(all.size(), byStatus));
  }

  private static Page page(
      List<SubstitutionSummary> items, String cursor, Map<String, LeaveGroup> groups) {
    Map<String, LeaveCounts> leaves = new HashMap<>();
    items.stream()
        .filter(item -> item.leave() != null && groups.containsKey(item.leave().id()))
        .forEach(item -> leaves.put(item.leave().id(), groups.get(item.leave().id()).counts()));
    return new Page(items, cursor, leaves);
  }

  List<SubstitutionSummary> all(SearchQuery query) {
    List<FieldViolation> violations = new ArrayList<>();
    Optional<Plan> plan = plan(query, violations);
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    List<SubstitutionSummary> items = new ArrayList<>();
    HistoryPosition position = null;
    while (plan.isPresent()) {
      List<SubstitutionSummary> batch =
          store.history(plan.get().indexed(), plan.get().from(), plan.get().to(), position, BATCH);
      batch.stream().filter(plan.get().matches()).forEach(items::add);
      if (batch.size() < BATCH) {
        break;
      }
      position = HistoryPosition.of(batch.getLast());
    }
    return items;
  }

  private Optional<Plan> plan(SearchQuery query, List<FieldViolation> violations) {
    LocalDate from = date("date_from", query.dateFrom(), violations);
    LocalDate to = date("date_to", query.dateTo(), violations);
    if (from != null && to != null && to.isBefore(from)) {
      violations.add(
          new FieldViolation(
              "date_to", FieldErrorCode.START_NOT_BEFORE_END, "date_to comes before date_from"));
    }
    Optional<UserId> teacher = id("teacher_id", query.teacherId(), UserId::parse, violations);
    Optional<CourseId> course = id("course_id", query.courseId(), CourseId::parse, violations);
    Optional<ClassId> schoolClass = id("class_id", query.classId(), ClassId::parse, violations);
    Optional<SubjectId> subject = id("subject_id", query.subjectId(), SubjectId::parse, violations);
    Set<SubstitutionStatus> statuses = EnumSet.noneOf(SubstitutionStatus.class);
    for (String status : query.statuses() == null ? List.<String>of() : query.statuses()) {
      enumOf(SubstitutionStatus.class, "status", status, violations).ifPresent(statuses::add);
    }
    Optional<SubstitutionType> type =
        query.substitutionType() == null
            ? Optional.empty()
            : enumOf(
                SubstitutionType.class, "substitution_type", query.substitutionType(), violations);
    boolean overdue = flag("overdue", query.overdue(), violations);
    boolean review = flag("review_required", query.reviewRequired(), violations);
    Optional<String> leave =
        id("leave_id", query.leaveId(), SearchSubstitutions::leaveId, violations);
    boolean group = flag("group_leaves", query.groupLeaves(), violations);
    if (!violations.isEmpty()) {
      return Optional.empty();
    }
    LocalDate upTo = to;
    if (overdue) {
      LocalDate yesterday = LocalDate.now(clock).minusDays(1);
      upTo = upTo == null || upTo.isAfter(yesterday) ? yesterday : upTo;
      if (from != null && upTo.isBefore(from)) {
        return Optional.empty();
      }
    }
    HistoryFilter indexed =
        leave
            .map(id -> new HistoryFilter(HistoryField.LEAVE, id))
            .or(() -> teacher.map(id -> new HistoryFilter(HistoryField.PARTICIPANT, id.value())))
            .or(() -> schoolClass.map(id -> new HistoryFilter(HistoryField.CLASS, id.value())))
            .or(() -> subject.map(id -> new HistoryFilter(HistoryField.SUBJECT, id.value())))
            .or(() -> course.map(id -> new HistoryFilter(HistoryField.COURSE, id.value())))
            .or(
                () ->
                    review
                        ? Optional.of(new HistoryFilter(HistoryField.REVIEW_REQUIRED, "true"))
                        : Optional.empty())
            .or(() -> type.map(value -> new HistoryFilter(HistoryField.TYPE, value.name())))
            .orElse(null);
    Predicate<SubstitutionSummary> matches =
        item ->
            teacher.map(item.participantIds()::contains).orElse(true)
                && schoolClass.map(item.classId()::equals).orElse(true)
                && subject.map(item.subjectId()::equals).orElse(true)
                && course.map(item.courseId()::equals).orElse(true)
                && (!review || item.reviewRequired())
                && type.map(item.type()::equals).orElse(true)
                && (statuses.isEmpty() || statuses.contains(item.status()))
                && (!overdue || OVERDUE.contains(item.status()))
                && leave
                    .map(id -> item.leave() != null && item.leave().id().equals(id))
                    .orElse(true);
    return Optional.of(new Plan(indexed, from, upTo, matches, group));
  }

  private static Optional<String> leaveId(String value) {
    return value.matches("[A-Za-z0-9_-]{1,64}") ? Optional.of(value) : Optional.empty();
  }

  private static LocalDate date(String field, String value, List<FieldViolation> violations) {
    if (value == null) {
      return null;
    }
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException e) {
      violations.add(
          new FieldViolation(field, FieldErrorCode.INVALID_FORMAT, field + " must be YYYY-MM-DD"));
      return null;
    }
  }

  private static int limit(String value, List<FieldViolation> violations) {
    try {
      int limit = value == null ? DEFAULT_LIMIT : Integer.parseInt(value);
      if (limit >= 1 && limit <= MAX_LIMIT) {
        return limit;
      }
    } catch (NumberFormatException e) {
    }
    violations.add(
        new FieldViolation("limit", FieldErrorCode.INVALID_VALUE, "From 1 to " + MAX_LIMIT));
    return DEFAULT_LIMIT;
  }

  private static boolean flag(String field, String value, List<FieldViolation> violations) {
    if (value == null || value.equals("false")) {
      return false;
    }
    if (!value.equals("true")) {
      violations.add(new FieldViolation(field, FieldErrorCode.INVALID_VALUE, "true or false"));
    }
    return true;
  }

  private static <T> Optional<T> id(
      String field,
      String value,
      Function<String, Optional<T>> parse,
      List<FieldViolation> violations) {
    if (value == null) {
      return Optional.empty();
    }
    Optional<T> id = parse.apply(value);
    if (id.isEmpty()) {
      violations.add(
          new FieldViolation(field, FieldErrorCode.INVALID_FORMAT, field + " is malformed"));
    }
    return id;
  }

  private static <E extends Enum<E>> Optional<E> enumOf(
      Class<E> type, String field, String value, List<FieldViolation> violations) {
    try {
      return Optional.of(Enum.valueOf(type, value));
    } catch (IllegalArgumentException e) {
      violations.add(new FieldViolation(field, FieldErrorCode.INVALID_VALUE, "Unknown " + field));
      return Optional.empty();
    }
  }

  private static String encode(HistoryPosition position) {
    String raw = position.date() + "|" + position.startTime() + "|" + position.id().value();
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }

  private static HistoryPosition decode(String cursor, List<FieldViolation> violations) {
    try {
      String[] parts =
          new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|");
      if (parts.length == 3) {
        return new HistoryPosition(
            LocalDate.parse(parts[0]),
            LocalTime.parse(parts[1]),
            SubstitutionId.parse(parts[2]).orElseThrow());
      }
    } catch (RuntimeException e) {
    }
    violations.add(
        new FieldViolation("cursor", FieldErrorCode.INVALID_VALUE, "Use the next_cursor given"));
    return null;
  }
}
