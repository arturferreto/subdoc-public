package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import java.util.List;
import java.util.function.Predicate;

final class Commands {

  private Commands() {}

  static SubstitutionId id(String value) {
    return SubstitutionId.parse(value).orElseThrow(Commands::notFound);
  }

  static DomainException notFound() {
    return new DomainException(ProblemCode.NOT_FOUND, "The substitution does not exist");
  }

  static Person person(SubstitutionStore store, CurrentUser actor) {
    String name = store.teacherNames(List.of(actor.id())).get(actor.id());
    if (name == null) {
      throw new IllegalStateException("The current user has no directory entry");
    }
    return new Person(actor.id(), name);
  }

  static boolean alreadyDone(
      Substitution current, long expected, Predicate<Substitution> doneByActor) {
    if (current.version() == expected) {
      return false;
    }
    if (current.version() == expected + 1 && doneByActor.test(current)) {
      return true;
    }
    throw new DomainException(
        ProblemCode.VERSION_MISMATCH, "The substitution changed since it was read");
  }
}
