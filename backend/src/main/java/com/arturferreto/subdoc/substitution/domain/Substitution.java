package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public record Substitution(
    SubstitutionId id,
    Person requester,
    Person substitute,
    Person createdBy,
    UserId updatedById,
    LessonRef lesson,
    LocalDate date,
    List<TimeSlotSnapshot> timeSlots,
    Justification justification,
    SubstitutionType type,
    SubstitutionStatus status,
    UserId activityDeclaredById,
    Instant activityDeclaredAt,
    Instant createdAt,
    Instant updatedAt,
    long version,
    Cancellation cancellation,
    Reopening reopening,
    Confirmation confirmation,
    Review review,
    ClassSwap classSwap,
    List<DependentRef> dependents,
    List<SubstitutionId> reliesOnIds,
    String importJobId,
    LeaveRef leave) {

  public static final int MAX_TIME_SLOTS = 12;

  public Substitution {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(requester, "requester");
    Objects.requireNonNull(createdBy, "createdBy");
    Objects.requireNonNull(updatedById, "updatedById");
    Objects.requireNonNull(lesson, "lesson");
    Objects.requireNonNull(date, "date");
    Objects.requireNonNull(justification, "justification");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(updatedAt, "updatedAt");
    timeSlots = checkedSlots(timeSlots);
    if (type == SubstitutionType.ACTIVITY_APPLICATION && activityDeclaredById == null) {
      throw new IllegalArgumentException("ACTIVITY_APPLICATION needs the declaration (§27)");
    }
    if (type == SubstitutionType.ACTIVITY_APPLICATION && classSwap != null) {
      throw new IllegalArgumentException("Only a CLASS_SWAP has a swap side (§27)");
    }
    if (type == SubstitutionType.CLASS_SWAP && (substitute == null) != (classSwap == null)) {
      throw new IllegalArgumentException("A CLASS_SWAP has its swap side with the swap teacher");
    }
    if (classSwap != null && !classSwap.teacher().id().equals(substitute.id())) {
      throw new IllegalArgumentException("The swap teacher is the substitute (S-14)");
    }
    if (status != SubstitutionStatus.CANCELLED
        && (substitute == null) != (status == SubstitutionStatus.PENDING_SUBSTITUTE)) {
      throw new IllegalArgumentException("Without substitute if and only if PENDING_SUBSTITUTE");
    }
    if ((status == SubstitutionStatus.CANCELLED) != (cancellation != null)) {
      throw new IllegalArgumentException("CANCELLED if and only if cancelled (§74)");
    }
    if (substitute != null && substitute.id().equals(requester.id())) {
      throw new IllegalArgumentException("The requester is not the substitute (§40.1)");
    }
    dependents = List.copyOf(dependents);
    reliesOnIds = List.copyOf(reliesOnIds);
  }

  public static Substitution create(
      SubstitutionId id,
      Person requester,
      Person actor,
      LessonRef lesson,
      LocalDate date,
      List<TimeSlotSnapshot> timeSlots,
      Justification justification,
      SubstitutionType type,
      boolean declared,
      Instant now) {
    return create(
        id, requester, actor, null, lesson, date, timeSlots, justification, type, declared, now);
  }

  public static Substitution create(
      SubstitutionId id,
      Person requester,
      Person actor,
      Person substitute,
      LessonRef lesson,
      LocalDate date,
      List<TimeSlotSnapshot> timeSlots,
      Justification justification,
      SubstitutionType type,
      boolean declared,
      Instant now) {
    if (type == SubstitutionType.CLASS_SWAP) {
      throw new IllegalArgumentException("A CLASS_SWAP is created with its swap side (S-12)");
    }
    if (!declared) {
      throw DomainException.invalid(
          "has_activity_declaration",
          FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED,
          "ACTIVITY_APPLICATION requires the activity declaration (§27)");
    }
    return new Substitution(
        id,
        requester,
        substitute,
        actor,
        actor.id(),
        lesson,
        date,
        timeSlots,
        justification,
        type,
        substitute == null
            ? SubstitutionStatus.PENDING_SUBSTITUTE
            : SubstitutionStatus.WAITING_CONFIRMATION,
        actor.id(),
        now,
        now,
        now,
        1,
        null,
        null,
        null,
        null,
        null,
        List.of(),
        List.of(),
        null,
        null);
  }

  public static Substitution createSwap(
      SubstitutionId id,
      Person requester,
      Person actor,
      LessonRef lesson,
      LocalDate date,
      List<TimeSlotSnapshot> timeSlots,
      Justification justification,
      ClassSwap swap,
      Instant now) {
    List<FieldViolation> violations = SwapShapePolicy.violations(lesson, date, timeSlots, swap);
    if (!violations.isEmpty()) {
      throw SwapShapePolicy.rejected(violations);
    }
    return new Substitution(
        id,
        requester,
        swap.teacher(),
        actor,
        actor.id(),
        lesson,
        date,
        timeSlots,
        justification,
        SubstitutionType.CLASS_SWAP,
        SubstitutionStatus.WAITING_CONFIRMATION,
        null,
        null,
        now,
        now,
        1,
        null,
        null,
        null,
        null,
        swap,
        List.of(),
        List.of(),
        null,
        null);
  }

  public Substitution cancel(Person actor, boolean admin, String reason, Instant now) {
    if (status == SubstitutionStatus.CANCELLED) {
      throw invalidTransition();
    }
    requireRequesterOrAdmin(actor.id(), admin);
    if (status == SubstitutionStatus.COMPLETED && !admin) {
      throw new DomainException(
          ProblemCode.SUBSTITUTION_COMPLETED, "Only an ADMIN cancels a COMPLETED one (§37)");
    }
    String checked = Reason.of("cancellation_reason", reason);
    requireNoDependents();
    return new Substitution(
        id,
        requester,
        substitute,
        createdBy,
        actor.id(),
        lesson,
        date,
        timeSlots,
        justification,
        type,
        SubstitutionStatus.CANCELLED,
        activityDeclaredById,
        activityDeclaredAt,
        createdAt,
        now,
        version + 1,
        new Cancellation(now, actor, checked),
        reopening,
        confirmation,
        null,
        classSwap,
        dependents,
        reliesOnIds,
        importJobId,
        leave);
  }

  public Substitution reopen(Person actor, boolean admin, Instant now) {
    return reopen(actor, admin, true, now);
  }

  public Substitution reopen(Person actor, boolean admin, boolean keepSubstitute, Instant now) {
    if (status != SubstitutionStatus.CANCELLED) {
      throw invalidTransition();
    }
    requireRequesterOrAdmin(actor.id(), admin);
    Person kept = keepSubstitute ? substitute : null;
    return new Substitution(
        id,
        requester,
        kept,
        createdBy,
        actor.id(),
        lesson,
        date,
        timeSlots,
        justification,
        type,
        kept == null
            ? SubstitutionStatus.PENDING_SUBSTITUTE
            : SubstitutionStatus.WAITING_CONFIRMATION,
        activityDeclaredById,
        activityDeclaredAt,
        createdAt,
        now,
        version + 1,
        null,
        new Reopening(now, actor),
        null,
        null,
        keepSubstitute ? classSwap : null,
        dependents,
        reliesOnIds,
        importJobId,
        leave);
  }

  public Edited edit(Person actor, boolean admin, Changes changes, boolean declared, Instant now) {
    if (status == SubstitutionStatus.CANCELLED) {
      throw invalidTransition();
    }
    if (status == SubstitutionStatus.COMPLETED && !admin) {
      throw new DomainException(
          ProblemCode.SUBSTITUTION_COMPLETED, "Only an ADMIN edits a COMPLETED one (§37)");
    }
    requireRequesterOrAdmin(actor.id(), admin);
    boolean justificationChanged =
        changes.justification() != null && !changes.justification().equals(justification);
    if (justificationChanged && !requester.id().equals(actor.id())) {
      throw new DomainException(
          ProblemCode.JUSTIFICATION_OWNER_ONLY, "Only the requester changes the justification");
    }
    if (justificationChanged && status == SubstitutionStatus.COMPLETED) {
      throw invalidTransition();
    }
    SubstitutionType nextType = changes.type() == null ? type : changes.type();
    ClassSwap nextSwap;
    Person nextSubstitute;
    if (nextType == SubstitutionType.CLASS_SWAP) {
      if (changes.substitute().present() && changes.substitute().value() != null) {
        throw new IllegalArgumentException("A CLASS_SWAP takes its swap teacher from its side");
      }
      if (changes.classSwap().present()) {
        nextSwap = changes.classSwap().value();
      } else if (changes.substitute().present() || type != SubstitutionType.CLASS_SWAP) {
        nextSwap = null;
      } else {
        nextSwap = classSwap;
      }
      if (type != SubstitutionType.CLASS_SWAP && nextSwap == null) {
        throw DomainException.invalid(
            "class_swap", FieldErrorCode.REQUIRED, "A CLASS_SWAP comes with its swap side (S-12)");
      }
      nextSubstitute = nextSwap == null ? null : nextSwap.teacher();
    } else {
      if (changes.classSwap().present() && changes.classSwap().value() != null) {
        throw DomainException.invalid(
            "class_swap", FieldErrorCode.INVALID_VALUE, "Only a CLASS_SWAP has a swap side (§27)");
      }
      nextSwap = null;
      nextSubstitute = changes.substitute().present() ? changes.substitute().value() : substitute;
    }
    boolean substituteChanged = !samePerson(nextSubstitute, substitute);
    List<String> changed = new ArrayList<>();
    if (changes.lesson() != null && !changes.lesson().offeringId().equals(lesson.offeringId())) {
      changed.add("subject_offering_id");
    }
    if (changes.date() != null && !changes.date().equals(date)) {
      changed.add("substitution_date");
    }
    if (changes.timeSlots() != null && !slotIds(changes.timeSlots()).equals(slotIds(timeSlots))) {
      changed.add("time_slot_ids");
    }
    if (nextType != type) {
      changed.add("substitution_type");
    }
    if (nextSwap != null
        && classSwap != null
        && !substituteChanged
        && !nextSwap.equals(classSwap)) {
      changed.add("class_swap");
    }
    if (!changed.isEmpty() || substituteChanged) {
      requireNoDependents();
    }
    boolean onlyRemoval =
        substituteChanged && nextSubstitute == null && changed.isEmpty() && !justificationChanged;
    if (nextType == SubstitutionType.ACTIVITY_APPLICATION && !declared && !onlyRemoval) {
      throw DomainException.invalid(
          "has_activity_declaration",
          FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED,
          "The activity declaration is reconfirmed on every edit (§27)");
    }
    if (changed.isEmpty() && !justificationChanged && !substituteChanged) {
      return new Edited(this, this, changed, false, false);
    }
    LessonRef nextLesson = changed.contains("subject_offering_id") ? changes.lesson() : lesson;
    LocalDate nextDate = changes.date() == null ? date : changes.date();
    List<TimeSlotSnapshot> nextSlots =
        changed.contains("time_slot_ids") ? changes.timeSlots() : timeSlots;
    if (nextSwap != null) {
      List<FieldViolation> violations =
          SwapShapePolicy.violations(nextLesson, nextDate, nextSlots, nextSwap);
      if (!violations.isEmpty()) {
        throw SwapShapePolicy.rejected(violations);
      }
    }
    SubstitutionStatus next;
    if (nextSubstitute == null) {
      next = SubstitutionStatus.PENDING_SUBSTITUTE;
    } else if (substituteChanged
        || (!changed.isEmpty()
            && (status == SubstitutionStatus.CONFIRMED
                || status == SubstitutionStatus.COMPLETED))) {
      next = SubstitutionStatus.WAITING_CONFIRMATION;
    } else {
      next = status;
    }
    boolean activity = nextType == SubstitutionType.ACTIVITY_APPLICATION;
    Substitution after =
        new Substitution(
            id,
            requester,
            nextSubstitute,
            createdBy,
            actor.id(),
            nextLesson,
            nextDate,
            nextSlots,
            justificationChanged ? changes.justification() : justification,
            nextType,
            next,
            activity ? actor.id() : null,
            activity ? now : null,
            createdAt,
            now,
            version + 1,
            cancellation,
            reopening,
            next == SubstitutionStatus.CONFIRMED || next == SubstitutionStatus.COMPLETED
                ? confirmation
                : null,
            review,
            nextSwap,
            dependents,
            reliesOnIds,
            importJobId,
            leave);
    return new Edited(this, after, changed, justificationChanged, substituteChanged);
  }

  private static boolean samePerson(Person a, Person b) {
    return a == null ? b == null : b != null && a.id().equals(b.id());
  }

  public boolean canEdit(UserId user, boolean admin) {
    return status != SubstitutionStatus.CANCELLED
        && (admin || (requester.id().equals(user) && status != SubstitutionStatus.COMPLETED));
  }

  public boolean canChangeSubstitute(UserId user, boolean admin) {
    return canEdit(user, admin);
  }

  public boolean canRemoveSubstitute(UserId user, boolean admin) {
    return substitute != null && canEdit(user, admin);
  }

  public boolean canEditJustification(UserId user) {
    return requester.id().equals(user)
        && status != SubstitutionStatus.COMPLETED
        && status != SubstitutionStatus.CANCELLED;
  }

  private static Set<TimeSlotId> slotIds(List<TimeSlotSnapshot> slots) {
    Set<TimeSlotId> ids = new HashSet<>();
    slots.forEach(slot -> ids.add(slot.timeSlotId()));
    return ids;
  }

  public Substitution accept(Person actor, boolean admin, Instant now) {
    requireWaitingAndDesignated(actor.id(), admin);
    return new Substitution(
        id,
        requester,
        substitute,
        createdBy,
        actor.id(),
        lesson,
        date,
        timeSlots,
        justification,
        type,
        SubstitutionStatus.CONFIRMED,
        activityDeclaredById,
        activityDeclaredAt,
        createdAt,
        now,
        version + 1,
        null,
        reopening,
        new Confirmation(now, actor),
        review,
        classSwap,
        dependents,
        reliesOnIds,
        importJobId,
        leave);
  }

  public Released decline(Person actor, boolean admin, String reason, Instant now) {
    requireWaitingAndDesignated(actor.id(), admin);
    String checked = Reason.of("decline_reason", reason);
    requireNoDependents();
    return released(Release.Kind.DECLINED, actor, checked, now);
  }

  public Released withdraw(Person actor, String reason, Instant now, ZoneId zone) {
    if (status != SubstitutionStatus.CONFIRMED) {
      throw invalidTransition();
    }
    if (!substitute.id().equals(actor.id())) {
      throw new DomainException(
          ProblemCode.NOT_DESIGNATED_SUBSTITUTE, "Only the substitute withdraws (M-05)");
    }
    if (!now.isBefore(startsAt(zone))) {
      throw new DomainException(
          ProblemCode.WITHDRAWAL_DEADLINE_PASSED, "The first time slot has already started (P31)");
    }
    String checked = Reason.of("reason", reason);
    requireNoDependents();
    return released(Release.Kind.WITHDRAWN, actor, checked, now);
  }

  public Substitution withDependents(List<DependentRef> next) {
    return new Substitution(
        id,
        requester,
        substitute,
        createdBy,
        updatedById,
        lesson,
        date,
        timeSlots,
        justification,
        type,
        status,
        activityDeclaredById,
        activityDeclaredAt,
        createdAt,
        updatedAt,
        version,
        cancellation,
        reopening,
        confirmation,
        review,
        classSwap,
        next,
        reliesOnIds,
        importJobId,
        leave);
  }

  public Substitution withReliance(List<SubstitutionId> next) {
    return new Substitution(
        id,
        requester,
        substitute,
        createdBy,
        updatedById,
        lesson,
        date,
        timeSlots,
        justification,
        type,
        status,
        activityDeclaredById,
        activityDeclaredAt,
        createdAt,
        updatedAt,
        version,
        cancellation,
        reopening,
        confirmation,
        review,
        classSwap,
        dependents,
        next,
        importJobId,
        leave);
  }

  private void requireNoDependents() {
    if (!dependents.isEmpty()) {
      throw new DependentSubstitutionException(dependents);
    }
  }

  public LocalDate lastDate() {
    return classSwap == null || classSwap.date().isBefore(date) ? date : classSwap.date();
  }

  public Instant startsAt(ZoneId zone) {
    return date.atTime(range().start()).atZone(zone).toInstant();
  }

  public boolean canAnswer(UserId user, boolean admin) {
    return status == SubstitutionStatus.WAITING_CONFIRMATION
        && (admin || substitute.id().equals(user));
  }

  public boolean canWithdraw(UserId user, Instant now, ZoneId zone) {
    return status == SubstitutionStatus.CONFIRMED
        && substitute.id().equals(user)
        && now.isBefore(startsAt(zone));
  }

  public Substitution volunteer(Person actor, Instant now, ZoneId zone) {
    if (status != SubstitutionStatus.PENDING_SUBSTITUTE || type == SubstitutionType.CLASS_SWAP) {
      throw invalidTransition();
    }
    if (requester.id().equals(actor.id())) {
      throw rule(
          ProblemCode.SUBSTITUTE_NOT_ELIGIBLE,
          "substitute_teacher_id",
          "The requester is not their own substitute (§40.1)");
    }
    if (!now.isBefore(startsAt(zone))) {
      throw rule(
          ProblemCode.DATE_IN_PAST, "substitution_date", "The first time slot has already started");
    }
    return new Substitution(
        id,
        requester,
        actor,
        createdBy,
        actor.id(),
        lesson,
        date,
        timeSlots,
        justification,
        type,
        SubstitutionStatus.CONFIRMED,
        activityDeclaredById,
        activityDeclaredAt,
        createdAt,
        now,
        version + 1,
        null,
        reopening,
        new Confirmation(now, actor),
        review,
        null,
        dependents,
        reliesOnIds,
        importJobId,
        leave);
  }

  public boolean canVolunteer(UserId user, boolean admin, Instant now, ZoneId zone) {
    return status == SubstitutionStatus.PENDING_SUBSTITUTE
        && type != SubstitutionType.CLASS_SWAP
        && !admin
        && !requester.id().equals(user)
        && now.isBefore(startsAt(zone));
  }

  private void requireWaitingAndDesignated(UserId user, boolean admin) {
    if (status != SubstitutionStatus.WAITING_CONFIRMATION) {
      throw invalidTransition();
    }
    if (!admin && !substitute.id().equals(user)) {
      throw new DomainException(
          ProblemCode.NOT_DESIGNATED_SUBSTITUTE, "Only the designated substitute answers (§32)");
    }
  }

  private Released released(Release.Kind kind, Person actor, String reason, Instant now) {
    Substitution after =
        new Substitution(
            id,
            requester,
            null,
            createdBy,
            actor.id(),
            lesson,
            date,
            timeSlots,
            justification,
            type,
            SubstitutionStatus.PENDING_SUBSTITUTE,
            activityDeclaredById,
            activityDeclaredAt,
            createdAt,
            now,
            version + 1,
            null,
            reopening,
            null,
            reviewWithoutTheSubstitute(),
            null,
            dependents,
            reliesOnIds,
            importJobId,
            leave);
    Person actedBy = actor.id().equals(substitute.id()) ? null : actor;
    return new Released(after, new Release(kind, substitute, reason, now, actedBy, requester.id()));
  }

  public boolean isOpen() {
    return status == SubstitutionStatus.PENDING_SUBSTITUTE
        || status == SubstitutionStatus.WAITING_CONFIRMATION
        || status == SubstitutionStatus.CONFIRMED;
  }

  public Substitution flagged(ReviewReasonCode reason, Instant now) {
    return flagged(reason, ScheduleSide.MAIN, now);
  }

  public Substitution flagged(ReviewReasonCode reason, ScheduleSide side, Instant now) {
    if (!isOpen()) {
      throw new IllegalStateException("Only an open substitution gets the badge (row 24)");
    }
    return review != null && review.reason() == reason && review.side() == side
        ? this
        : withReview(new Review(reason, side, now));
  }

  public Substitution complete(Instant now, ZoneId zone) {
    if (status != SubstitutionStatus.CONFIRMED) {
      throw invalidTransition();
    }
    if (now.isBefore(completesAt(zone))) {
      throw new IllegalStateException("It is not over yet (§36)");
    }
    return new Substitution(
        id,
        requester,
        substitute,
        createdBy,
        updatedById,
        lesson,
        date,
        timeSlots,
        justification,
        type,
        SubstitutionStatus.COMPLETED,
        activityDeclaredById,
        activityDeclaredAt,
        createdAt,
        now,
        version + 1,
        cancellation,
        reopening,
        confirmation,
        null,
        classSwap,
        dependents,
        reliesOnIds,
        importJobId,
        leave);
  }

  public Substitution resolved() {
    return withReview(null);
  }

  public Substitution requesterDeactivated(UserId admin, Instant now) {
    requireOpen();
    return new Substitution(
        id,
        requester,
        substitute,
        createdBy,
        admin,
        lesson,
        date,
        timeSlots,
        justification,
        type,
        SubstitutionStatus.CANCELLED,
        activityDeclaredById,
        activityDeclaredAt,
        createdAt,
        now,
        version + 1,
        new Cancellation(now, null, null, true),
        reopening,
        confirmation,
        null,
        classSwap,
        dependents,
        reliesOnIds,
        importJobId,
        leave);
  }

  public Substitution substituteDeactivated(UserId admin, Instant now) {
    requireOpen();
    if (substitute == null) {
      throw new IllegalStateException("There is no substitute to remove (row 27)");
    }
    return new Substitution(
        id,
        requester,
        null,
        createdBy,
        admin,
        lesson,
        date,
        timeSlots,
        justification,
        type,
        SubstitutionStatus.PENDING_SUBSTITUTE,
        activityDeclaredById,
        activityDeclaredAt,
        createdAt,
        now,
        version + 1,
        null,
        reopening,
        null,
        reviewWithoutTheSubstitute(),
        null,
        dependents,
        reliesOnIds,
        importJobId,
        leave);
  }

  private Review reviewWithoutTheSubstitute() {
    return review != null && review.aboutTheSubstitute() ? null : review;
  }

  private void requireOpen() {
    if (!isOpen()) {
      throw new IllegalStateException("Only an open substitution cascades (rows 26 and 27)");
    }
  }

  private Substitution withReview(Review next) {
    return new Substitution(
        id,
        requester,
        substitute,
        createdBy,
        updatedById,
        lesson,
        date,
        timeSlots,
        justification,
        type,
        status,
        activityDeclaredById,
        activityDeclaredAt,
        createdAt,
        updatedAt,
        version,
        cancellation,
        reopening,
        confirmation,
        next,
        classSwap,
        dependents,
        reliesOnIds,
        importJobId,
        leave);
  }

  public boolean canCancel(UserId user, boolean admin) {
    return status != SubstitutionStatus.CANCELLED
        && (admin || (requester.id().equals(user) && status != SubstitutionStatus.COMPLETED));
  }

  public boolean canReopen(UserId user, boolean admin, LocalDate today) {
    return status == SubstitutionStatus.CANCELLED
        && (admin || requester.id().equals(user))
        && !date.isBefore(today);
  }

  private void requireRequesterOrAdmin(UserId user, boolean admin) {
    if (!admin && !requester.id().equals(user)) {
      throw new DomainException(
          ProblemCode.FORBIDDEN, "Only the requester or an ADMIN does this (§5, §6)");
    }
  }

  private static DomainException rule(ProblemCode code, String field, String message) {
    return new DomainException(
        code,
        message,
        List.of(new FieldViolation(field, FieldErrorCode.valueOf(code.name()), message)));
  }

  private DomainException invalidTransition() {
    return new DomainException(
        ProblemCode.INVALID_STATUS_TRANSITION, "Not allowed in status " + status);
  }

  public static Substitution imported(
      SubstitutionId id,
      Person requester,
      Person substitute,
      Person actor,
      LessonRef lesson,
      LocalDate date,
      List<TimeSlotSnapshot> timeSlots,
      Justification justification,
      SubstitutionType type,
      ClassSwap classSwap,
      String cancellationReason,
      String importJobId,
      Instant now) {
    boolean activity = type == SubstitutionType.ACTIVITY_APPLICATION;
    return new Substitution(
        id,
        requester,
        substitute,
        actor,
        actor.id(),
        lesson,
        date,
        timeSlots,
        justification,
        type,
        cancellationReason == null ? SubstitutionStatus.COMPLETED : SubstitutionStatus.CANCELLED,
        activity ? actor.id() : null,
        activity ? now : null,
        now,
        now,
        1,
        cancellationReason == null ? null : new Cancellation(now, actor, cancellationReason, false),
        null,
        null,
        null,
        classSwap,
        List.of(),
        List.of(),
        importJobId,
        null);
  }

  public static Substitution draft(
      SubstitutionId id,
      Person requester,
      Person substitute,
      LessonRef lesson,
      LocalDate date,
      List<TimeSlotSnapshot> timeSlots,
      Instant now) {
    return new Substitution(
        id,
        requester,
        substitute,
        requester,
        requester.id(),
        lesson,
        date,
        timeSlots,
        new Justification("draft"),
        SubstitutionType.ACTIVITY_APPLICATION,
        substitute == null
            ? SubstitutionStatus.PENDING_SUBSTITUTE
            : SubstitutionStatus.WAITING_CONFIRMATION,
        requester.id(),
        now,
        now,
        now,
        1,
        null,
        null,
        null,
        null,
        null,
        List.of(),
        List.of(),
        null,
        null);
  }

  public static Substitution draftSwap(
      SubstitutionId id,
      Person requester,
      LessonRef lesson,
      LocalDate date,
      List<TimeSlotSnapshot> timeSlots,
      ClassSwap swap,
      Instant now) {
    return new Substitution(
        id,
        requester,
        swap.teacher(),
        requester,
        requester.id(),
        lesson,
        date,
        timeSlots,
        new Justification("draft"),
        SubstitutionType.CLASS_SWAP,
        SubstitutionStatus.WAITING_CONFIRMATION,
        null,
        null,
        now,
        now,
        1,
        null,
        null,
        null,
        null,
        swap,
        List.of(),
        List.of(),
        null,
        null);
  }

  public LocalTimeRange range() {
    return rangeOf(timeSlots);
  }

  public Instant completesAt(ZoneId zone) {
    Instant main = date.atTime(range().end()).atZone(zone).toInstant();
    if (classSwap == null) {
      return main;
    }
    Instant swap = classSwap.date().atTime(classSwap.range().end()).atZone(zone).toInstant();
    return swap.isAfter(main) ? swap : main;
  }

  public List<LocalDate> weekStarts() {
    Set<LocalDate> mondays = new LinkedHashSet<>();
    mondays.add(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
    if (classSwap != null) {
      mondays.add(classSwap.date().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
    }
    return List.copyOf(mondays);
  }

  public String origin() {
    return importJobId == null ? "APP" : "IMPORT";
  }

  public Substitution inLeave(LeaveRef leave) {
    return new Substitution(
        id,
        requester,
        substitute,
        createdBy,
        updatedById,
        lesson,
        date,
        timeSlots,
        justification,
        type,
        status,
        activityDeclaredById,
        activityDeclaredAt,
        createdAt,
        updatedAt,
        version,
        cancellation,
        reopening,
        confirmation,
        review,
        classSwap,
        dependents,
        reliesOnIds,
        importJobId,
        leave);
  }

  public List<UserId> participantIds() {
    Set<UserId> ids = new LinkedHashSet<>();
    ids.add(requester.id());
    if (substitute != null) {
      ids.add(substitute.id());
    }
    return List.copyOf(ids);
  }

  public List<UserId> readerIds() {
    return participantIds();
  }

  public boolean canReadJustification(UserId user, boolean admin) {
    return admin || participantIds().contains(user);
  }

  public List<LockEntry> lockEntries() {
    boolean confirmed =
        status == SubstitutionStatus.CONFIRMED || status == SubstitutionStatus.COMPLETED;
    SubjectOfferingId taught =
        classSwap == null ? lesson.offeringId() : classSwap.lesson().offeringId();
    List<LockRole> roles =
        substitute == null
            ? List.of(LockRole.REQUESTER, LockRole.CLASS)
            : List.of(LockRole.REQUESTER, LockRole.CLASS, LockRole.SUBSTITUTE);
    List<LockEntry> entries = new ArrayList<>();
    for (LockRole role : roles) {
      for (TimeSlotSnapshot slot : timeSlots) {
        entries.add(
            entry(
                ScheduleSide.MAIN,
                role,
                role == LockRole.SUBSTITUTE ? substitute.id() : requester.id(),
                slot,
                role == LockRole.REQUESTER ? lesson.offeringId() : taught,
                confirmed));
      }
    }
    if (classSwap != null) {
      for (LockRole role : List.of(LockRole.SWAP_REQUESTER, LockRole.SWAP_ABSENT, LockRole.CLASS)) {
        for (TimeSlotSnapshot slot : classSwap.timeSlots()) {
          boolean absent = role == LockRole.SWAP_ABSENT;
          entries.add(
              entry(
                  ScheduleSide.SWAP,
                  role,
                  absent ? classSwap.teacher().id() : requester.id(),
                  slot,
                  absent ? classSwap.lesson().offeringId() : lesson.offeringId(),
                  confirmed));
        }
      }
    }
    return entries;
  }

  private LockEntry entry(
      ScheduleSide side,
      LockRole role,
      UserId teacherId,
      TimeSlotSnapshot slot,
      SubjectOfferingId offeringId,
      boolean confirmed) {
    return new LockEntry(
        id,
        side,
        role,
        teacherId,
        requester.id(),
        lesson.classId(),
        slot.range(),
        slot.timeSlotId(),
        slot.name(),
        type,
        offeringId,
        confirmed,
        null);
  }

  public LocalDate dateOf(LockEntry entry) {
    return entry.side() == ScheduleSide.SWAP ? classSwap.date() : date;
  }

  public String lockIdOf(LockEntry entry) {
    return entry.role() == LockRole.CLASS
        ? ScheduleLock.classLockId(entry.classId(), dateOf(entry))
        : ScheduleLock.teacherLockId(entry.teacherId(), dateOf(entry));
  }

  public List<ScheduleLock> emptyLocks() {
    Map<String, ScheduleLock> locks = new LinkedHashMap<>();
    for (LockEntry entry : lockEntries()) {
      locks.computeIfAbsent(
          lockIdOf(entry),
          key ->
              entry.role() == LockRole.CLASS
                  ? ScheduleLock.forClass(entry.classId(), dateOf(entry))
                  : ScheduleLock.forTeacher(entry.teacherId(), dateOf(entry)));
    }
    return List.copyOf(locks.values());
  }

  public Set<String> lockIds() {
    Set<String> ids = new LinkedHashSet<>();
    lockEntries().forEach(entry -> ids.add(lockIdOf(entry)));
    return ids;
  }

  static List<TimeSlotSnapshot> checkedSlots(List<TimeSlotSnapshot> slots) {
    List<TimeSlotSnapshot> sorted =
        slots.stream()
            .sorted(Comparator.comparing((TimeSlotSnapshot slot) -> slot.range().start()))
            .toList();
    Set<TimeSlotId> ids = new HashSet<>();
    if (sorted.isEmpty()
        || sorted.size() > MAX_TIME_SLOTS
        || !sorted.stream().allMatch(slot -> ids.add(slot.timeSlotId()))) {
      throw new IllegalArgumentException("1 to 12 time slots, without repetition (§23)");
    }
    return sorted;
  }

  static LocalTimeRange rangeOf(List<TimeSlotSnapshot> slots) {
    return new LocalTimeRange(
        slots.getFirst().range().start(),
        slots.stream().map(slot -> slot.range().end()).max(Comparator.naturalOrder()).get());
  }
}
