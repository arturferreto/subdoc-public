package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicTransaction;
import com.arturferreto.subdoc.academic.domain.UniqueKey;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.ToLongFunction;

final class Records {

  private Records() {}

  static <T> T require(
      Optional<T> record, ToLongFunction<T> version, long expectedVersion, String what) {
    T found =
        record.orElseThrow(
            () -> new DomainException(ProblemCode.NOT_FOUND, "The " + what + " does not exist"));
    if (version.applyAsLong(found) != expectedVersion) {
      throw new DomainException(
          ProblemCode.VERSION_MISMATCH, "The " + what + " changed since it was read");
    }
    return found;
  }

  static <I> I reference(String value, String field, Function<String, Optional<I>> parse) {
    if (value == null) {
      throw DomainException.invalid(field, FieldErrorCode.REQUIRED, field + " is required");
    }
    return parse
        .apply(value)
        .orElseThrow(
            () ->
                DomainException.invalid(
                    field, FieldErrorCode.INVALID_FORMAT, field + " is malformed"));
  }

  static DomainException missingReference(String field) {
    return DomainException.invalid(
        field, FieldErrorCode.INVALID_VALUE, "The record of " + field + " does not exist");
  }

  static void requireFree(AcademicTransaction tx, UniqueKey key, String what) {
    if (tx.uniqueKeyOwner(key).isPresent()) {
      throw duplicate(what);
    }
  }

  enum KeyChange {
    NONE,
    MOVE,
    DROP_OLD
  }

  static KeyChange keyChange(
      AcademicTransaction tx, UniqueKey before, UniqueKey after, String ownerId, String what) {
    if (after.equals(before)) {
      return KeyChange.NONE;
    }
    Optional<String> owner = tx.uniqueKeyOwner(after);
    if (owner.isEmpty()) {
      return KeyChange.MOVE;
    }
    if (owner.get().equals(ownerId)) {
      return KeyChange.DROP_OLD;
    }
    throw duplicate(what);
  }

  static void apply(
      AcademicTransaction tx, KeyChange change, UniqueKey before, UniqueKey after, String ownerId) {
    switch (change) {
      case NONE -> {}
      case MOVE -> {
        tx.createUniqueKey(after, ownerId);
        tx.deleteUniqueKey(before);
      }
      case DROP_OLD -> tx.deleteUniqueKey(before);
    }
  }

  private static DomainException duplicate(String what) {
    return new DomainException(
        ProblemCode.DUPLICATE_RESOURCE, "Another " + what + " already has this key");
  }
}
