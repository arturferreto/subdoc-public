package com.arturferreto.subdoc.identity.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record User(
    UserId id,
    String name,
    InstitutionalEmail email,
    Role role,
    boolean active,
    String firebaseUid,
    String photoUrl,
    UserId createdById,
    Instant createdAt,
    Instant updatedAt,
    UserId updatedById,
    Instant lastLoginAt,
    long version,
    long activeScheduleCount,
    TermsAcceptance termsAcceptance) {

  static final int NAME_MAX_LENGTH = 120;

  public User {
    Objects.requireNonNull(id, "id");
    name = requireName(name);
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(role, "role");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(updatedAt, "updatedAt");
  }

  public static User create(
      UserId id,
      String name,
      InstitutionalEmail email,
      Role role,
      boolean active,
      UserId createdById,
      Instant now) {
    return new User(
        id,
        name,
        email,
        role,
        active,
        null,
        null,
        createdById,
        now,
        now,
        createdById,
        null,
        1,
        0,
        null);
  }

  public boolean hasSchedule() {
    return Eligibility.hasSchedule(activeScheduleCount);
  }

  public boolean canSubstitute() {
    return Eligibility.canSubstitute(active, role, activeScheduleCount);
  }

  public boolean isActiveAdmin() {
    return active && role == Role.ADMIN;
  }

  public User login(String uid, String googlePhotoUrl, Instant now) {
    Objects.requireNonNull(uid, "uid");
    requireActive();
    if (firebaseUid != null && !firebaseUid.equals(uid)) {
      throw new DomainException(
          ProblemCode.ACCOUNT_LINK_CONFLICT,
          "The user is already linked to another Firebase account");
    }
    String photo = googlePhotoUrl != null ? googlePhotoUrl : photoUrl;
    return new User(
        id,
        name,
        email,
        role,
        active,
        uid,
        photo,
        createdById,
        createdAt,
        updatedAt,
        updatedById,
        now,
        version,
        activeScheduleCount,
        termsAcceptance);
  }

  public CurrentUser authorize(String uid, String tokenEmail) {
    requireActive();
    if (firebaseUid == null || !firebaseUid.equals(uid)) {
      throw new DomainException(
          ProblemCode.UNAUTHENTICATED, "The token belongs to an account that is not linked");
    }
    if (!email.value().equals(tokenEmail)) {
      throw new DomainException(
          ProblemCode.ACCOUNT_LINK_CONFLICT, "The linked account now has another e-mail");
    }
    return new CurrentUser(id, role, email.value());
  }

  public User edit(
      Optional<String> newName,
      Optional<Role> newRole,
      Optional<Boolean> newActive,
      UserId by,
      Instant now) {
    String editedName = newName.map(User::requireName).orElse(name);
    Role editedRole = newRole.orElse(role);
    boolean editedActive = newActive.orElse(active);
    if (editedName.equals(name) && editedRole == role && editedActive == active) {
      return this;
    }
    return new User(
        id,
        editedName,
        email,
        editedRole,
        editedActive,
        firebaseUid,
        photoUrl,
        createdById,
        createdAt,
        now,
        by,
        lastLoginAt,
        version + 1,
        activeScheduleCount,
        termsAcceptance);
  }

  public User unlink(UserId by, Instant now) {
    return new User(
        id,
        name,
        email,
        role,
        active,
        null,
        photoUrl,
        createdById,
        createdAt,
        now,
        by,
        lastLoginAt,
        version + 1,
        activeScheduleCount,
        termsAcceptance);
  }

  public User withActive(boolean newActive, UserId by, Instant now) {
    return new User(
        id,
        name,
        email,
        role,
        newActive,
        firebaseUid,
        photoUrl,
        createdById,
        createdAt,
        now,
        by,
        lastLoginAt,
        version + 1,
        activeScheduleCount,
        termsAcceptance);
  }

  public User withRole(Role newRole, UserId by, Instant now) {
    return new User(
        id,
        name,
        email,
        Objects.requireNonNull(newRole, "newRole"),
        active,
        firebaseUid,
        photoUrl,
        createdById,
        createdAt,
        now,
        by,
        lastLoginAt,
        version + 1,
        activeScheduleCount,
        termsAcceptance);
  }

  public User withActiveScheduleCount(long count) {
    return new User(
        id,
        name,
        email,
        role,
        active,
        firebaseUid,
        photoUrl,
        createdById,
        createdAt,
        updatedAt,
        updatedById,
        lastLoginAt,
        version,
        count,
        termsAcceptance);
  }

  public User acceptTerms(String termsVersion, Instant now) {
    TermsAcceptance accepted = TermsAcceptance.of(termsVersion, now);
    if (termsAcceptance != null && termsAcceptance.version().equals(accepted.version())) {
      return this;
    }
    return new User(
        id,
        name,
        email,
        role,
        active,
        firebaseUid,
        photoUrl,
        createdById,
        createdAt,
        updatedAt,
        updatedById,
        lastLoginAt,
        version,
        activeScheduleCount,
        accepted);
  }

  private void requireActive() {
    if (!active) {
      throw new DomainException(ProblemCode.USER_INACTIVE, "The user is inactive");
    }
  }

  public static String requireName(String name) {
    String stripped = name == null ? "" : name.strip();
    int length = stripped.codePointCount(0, stripped.length());
    if (length == 0) {
      throw DomainException.invalid("name", FieldErrorCode.REQUIRED, "The name is required");
    }
    if (length > NAME_MAX_LENGTH) {
      throw DomainException.invalid(
          "name", FieldErrorCode.MAX_LENGTH, "The name must have at most 120 characters");
    }
    return stripped;
  }
}
