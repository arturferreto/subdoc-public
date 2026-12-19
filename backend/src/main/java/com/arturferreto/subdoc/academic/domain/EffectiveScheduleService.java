package com.arturferreto.subdoc.academic.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class EffectiveScheduleService {

  public record EffectiveDaySchedule(LocalDate date, List<TeachingSchedule> lessons) {

    public EffectiveDaySchedule {
      lessons = List.copyOf(lessons);
    }
  }

  public EffectiveDaySchedule dayOf(
      LocalDate date, Collection<TeachingSchedule> lessons, Collection<CalendarEvent> events) {
    Optional<DayOfWeek> lessonsWeekday = lessonsWeekday(date, events);
    if (lessonsWeekday.isEmpty()) {
      return new EffectiveDaySchedule(date, List.of());
    }
    DayOfWeek weekday = lessonsWeekday.get();
    return new EffectiveDaySchedule(
        date,
        lessons.stream()
            .filter(TeachingSchedule::active)
            .filter(lesson -> lesson.weekday() == weekday)
            .filter(lesson -> lesson.validOn(date))
            .sorted(Comparator.comparing(lesson -> lesson.range().start()))
            .toList());
  }

  public Optional<DayOfWeek> lessonsWeekday(LocalDate date, Collection<CalendarEvent> events) {
    List<CalendarEvent> today =
        events.stream().filter(CalendarEvent::active).filter(e -> e.covers(date)).toList();
    if (today.stream().anyMatch(CalendarEvent::removesLessons)) {
      return Optional.empty();
    }
    return Optional.of(
        today.stream()
            .filter(e -> e.type() == CalendarEventType.SCHOOL_SATURDAY)
            .map(CalendarEvent::followsWeekday)
            .findFirst()
            .orElse(date.getDayOfWeek()));
  }

  public boolean isSchoolDay(LocalDate date, Collection<CalendarEvent> events) {
    List<CalendarEvent> today =
        events.stream().filter(CalendarEvent::active).filter(e -> e.covers(date)).toList();
    if (today.stream().anyMatch(CalendarEvent::removesLessons)) {
      return false;
    }
    return switch (date.getDayOfWeek()) {
      case SATURDAY -> today.stream().anyMatch(e -> e.type() == CalendarEventType.SCHOOL_SATURDAY);
      case SUNDAY -> false;
      default -> true;
    };
  }

  public List<List<TeachingSchedule>> occurrences(
      EffectiveDaySchedule day, Collection<TimeSlot> timeSlots) {
    Map<TimeSlotId, TimeSlot> byId = new HashMap<>();
    timeSlots.forEach(slot -> byId.put(slot.id(), slot));
    List<List<TeachingSchedule>> groups = new ArrayList<>();
    for (TeachingSchedule lesson : day.lessons()) {
      List<TeachingSchedule> last = groups.isEmpty() ? null : groups.getLast();
      if (last != null && adjacent(last.getLast(), lesson, byId, timeSlots)) {
        last.add(lesson);
      } else {
        groups.add(new ArrayList<>(List.of(lesson)));
      }
    }
    return groups.stream().map(List::copyOf).toList();
  }

  private static boolean adjacent(
      TeachingSchedule previous,
      TeachingSchedule next,
      Map<TimeSlotId, TimeSlot> byId,
      Collection<TimeSlot> timeSlots) {
    TimeSlot first = byId.get(previous.timeSlotId());
    TimeSlot second = byId.get(next.timeSlotId());
    if (!previous.subjectOfferingId().equals(next.subjectOfferingId())
        || first == null
        || second == null
        || first.shift() != second.shift()) {
      return false;
    }
    return timeSlots.stream()
        .filter(TimeSlot::active)
        .filter(slot -> slot.shift() == first.shift())
        .filter(slot -> !slot.id().equals(first.id()) && !slot.id().equals(second.id()))
        .noneMatch(
            slot ->
                !slot.range().start().isBefore(previous.range().end())
                    && !slot.range().end().isAfter(next.range().start()));
  }
}
