package com.arturferreto.subdoc.achievement.domain;

import static com.arturferreto.subdoc.achievement.domain.AchievementProgress.capped;

import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.Shift;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.substitution.domain.LessonRef;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import com.arturferreto.subdoc.substitution.domain.TimeSlotSnapshot;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public final class AchievementRules {

  static final int COLLEAGUES = 5;
  static final int COURSES = 3;
  static final long PLANNER_DAYS = 7;
  static final Duration QUICK = Duration.ofHours(1);

  private static final Set<SubstitutionEventType> ASKS =
      EnumSet.of(
          SubstitutionEventType.CREATED,
          SubstitutionEventType.SUBSTITUTE_CHANGED,
          SubstitutionEventType.RECONFIRMATION_REQUIRED,
          SubstitutionEventType.REOPENED);

  public record Reached(Instant at, UnlockingLesson lesson) {}

  public record Tally(
      int totalPeriods,
      int colleagues,
      int courses,
      Set<Shift> shifts,
      Map<AchievementCode, Reached> reached) {

    public AchievementProgress progress(AchievementCode code) {
      for (AchievementLevel level : AchievementLevel.values()) {
        if (level.code() == code) {
          return capped(totalPeriods, level.minPeriods());
        }
      }
      return switch (code) {
        case SUPPORT_NETWORK -> capped(colleagues, COLLEAGUES);
        case MULTI_COURSE -> capped(courses, COURSES);
        case ALL_SHIFTS -> capped(shifts.size(), Shift.values().length);
        default -> null;
      };
    }
  }

  private record Taken(
      UserId colleague,
      LocalDate date,
      List<TimeSlotSnapshot> slots,
      LocalTimeRange range,
      LessonRef lesson) {}

  private AchievementRules() {}

  public static Tally tally(
      UserId person,
      Collection<Substitution> substitutions,
      Function<Substitution, List<SubstitutionEvent>> events,
      ZoneId zone) {
    List<Substitution> completed =
        substitutions.stream()
            .filter(s -> s.status() == SubstitutionStatus.COMPLETED && s.importJobId() == null)
            .sorted(
                Comparator.comparing((Substitution s) -> s.completesAt(zone))
                    .thenComparing(s -> s.id().value()))
            .toList();
    Map<AchievementCode, Reached> reached = new EnumMap<>(AchievementCode.class);
    int periods = 0;
    Set<UserId> colleagues = new HashSet<>();
    Set<CourseId> courses = new HashSet<>();
    Set<Shift> shifts = EnumSet.noneOf(Shift.class);
    for (Substitution s : completed) {
      Instant at = s.completesAt(zone);
      boolean substitute = s.substitute() != null && s.substitute().id().equals(person);
      boolean requester = s.requester().id().equals(person);
      if (requester && planned(s, zone)) {
        reach(reached, AchievementCode.PLANNER, at, lesson(s, s.date(), s.range(), s.lesson()));
      }
      Taken taken = null;
      if (substitute) {
        taken = new Taken(s.requester().id(), s.date(), s.timeSlots(), s.range(), s.lesson());
      } else if (requester && s.classSwap() != null) {
        taken =
            new Taken(
                s.classSwap().teacher().id(),
                s.classSwap().date(),
                s.classSwap().timeSlots(),
                s.classSwap().range(),
                s.classSwap().lesson());
      }
      if (taken == null) {
        continue;
      }
      UnlockingLesson lesson = lesson(s, taken.date(), taken.range(), taken.lesson());
      reach(reached, AchievementCode.FIRST_SUBSTITUTION, at, lesson);
      if (s.type() == SubstitutionType.CLASS_SWAP) {
        reach(reached, AchievementCode.FIRST_SWAP, at, lesson);
      }
      periods += taken.slots().size();
      for (AchievementLevel level : AchievementLevel.values()) {
        if (periods >= level.minPeriods()) {
          reach(reached, level.code(), at, lesson);
        }
      }
      colleagues.add(taken.colleague());
      if (colleagues.size() >= COLLEAGUES) {
        reach(reached, AchievementCode.SUPPORT_NETWORK, at, lesson);
      }
      courses.add(taken.lesson().courseId());
      if (courses.size() >= COURSES) {
        reach(reached, AchievementCode.MULTI_COURSE, at, lesson);
      }
      taken.slots().forEach(slot -> shifts.add(slot.shift()));
      if (shifts.size() == Shift.values().length) {
        reach(reached, AchievementCode.ALL_SHIFTS, at, lesson);
      }
      if (taken.date().getDayOfWeek() == DayOfWeek.SATURDAY) {
        reach(reached, AchievementCode.SATURDAY_CLASS, at, lesson);
      }
      if (substitute) {
        accepted(person, s.date(), events.apply(s), zone, at, lesson, reached);
      }
    }
    return new Tally(
        periods,
        colleagues.size(),
        courses.size(),
        Collections.unmodifiableSet(shifts),
        Collections.unmodifiableMap(reached));
  }

  private static boolean planned(Substitution s, ZoneId zone) {
    return s.createdBy().id().equals(s.requester().id())
        && ChronoUnit.DAYS.between(s.createdAt().atZone(zone).toLocalDate(), s.date())
            >= PLANNER_DAYS;
  }

  private static void accepted(
      UserId person,
      LocalDate date,
      List<SubstitutionEvent> events,
      ZoneId zone,
      Instant at,
      UnlockingLesson lesson,
      Map<AchievementCode, Reached> reached) {
    Instant asked = null;
    for (SubstitutionEvent event :
        events.stream().sorted(Comparator.comparing(SubstitutionEvent::createdAt)).toList()) {
      if (ASKS.contains(event.type())) {
        asked = event.createdAt();
      }
      if (event.type() == SubstitutionEventType.SUBSTITUTE_CHANGED
          && person.value().equals(event.metadata().get("substitute_id"))
          && "PENDING_SUBSTITUTE".equals(event.metadata().get("from_status"))) {
        reach(reached, AchievementCode.LIFESAVER, at, lesson);
      }
      if (event.type() == SubstitutionEventType.SUBSTITUTE_VOLUNTEERED
          && person.value().equals(event.metadata().get("substitute_id"))) {
        reach(reached, AchievementCode.LIFESAVER, at, lesson);
        if (event.createdAt().atZone(zone).toLocalDate().equals(date)) {
          reach(reached, AchievementCode.LAST_MINUTE, at, lesson);
        }
      }
      if (event.type() != SubstitutionEventType.SUBSTITUTE_ACCEPTED) {
        continue;
      }
      boolean themself = person.equals(event.userId()) && event.actingForId() == null;
      if ((themself || person.equals(event.actingForId()))
          && event.createdAt().atZone(zone).toLocalDate().equals(date)) {
        reach(reached, AchievementCode.LAST_MINUTE, at, lesson);
      }
      if (themself
          && asked != null
          && Duration.between(asked, event.createdAt()).compareTo(QUICK) < 0) {
        reach(reached, AchievementCode.QUICK_RESPONSE, at, lesson);
      }
    }
  }

  private static UnlockingLesson lesson(
      Substitution s, LocalDate date, LocalTimeRange range, LessonRef lesson) {
    return new UnlockingLesson(s.id(), date, range, lesson.subjectName(), lesson.className());
  }

  private static void reach(
      Map<AchievementCode, Reached> reached,
      AchievementCode code,
      Instant at,
      UnlockingLesson lesson) {
    reached.putIfAbsent(code, new Reached(at, lesson));
  }
}
