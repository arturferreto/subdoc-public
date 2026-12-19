package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.identity.application.CreateUser;
import com.arturferreto.subdoc.identity.application.CreateUser.NewUser;
import com.arturferreto.subdoc.identity.application.UpdateUser;
import com.arturferreto.subdoc.identity.application.UpdateUser.UserPatch;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.ActiveAdminCount;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.identity.domain.InstitutionalEmail;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.importing.domain.ImportRow.CellError;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

public final class UsersImporter implements Importer {

  private final IdentityStore store;
  private final EmailDomainPolicy domainPolicy;
  private final CreateUser createUser;
  private final UpdateUser updateUser;
  private final Clock clock;

  public UsersImporter(
      IdentityStore store,
      EmailDomainPolicy domainPolicy,
      CreateUser createUser,
      UpdateUser updateUser,
      Clock clock) {
    this.store = store;
    this.domainPolicy = domainPolicy;
    this.createUser = createUser;
    this.updateUser = updateUser;
    this.clock = clock;
  }

  @Override
  public ImportType type() {
    return ImportType.USERS;
  }

  @Override
  public List<String> columns() {
    return List.of("name", "email", "role");
  }

  @Override
  public List<String> example() {
    return List.of("Maria Souza", "maria.souza@escola.example", "TEACHER");
  }

  @Override
  public List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines) {
    Instant now = clock.instant();
    List<User> users = store.findUsers();
    Map<String, User> byEmail = new HashMap<>();
    users.forEach(user -> byEmail.put(user.email().value(), user));
    long admins = users.stream().filter(User::isActiveAdmin).count();
    Set<String> seen = new HashSet<>();
    List<RowPlan> plans = new ArrayList<>();
    for (Map<String, String> line : lines) {
      List<CellError> errors = new ArrayList<>();
      String name = attempt(errors, () -> User.requireName(line.get("name")));
      InstitutionalEmail email =
          attempt(errors, () -> domainPolicy.requireRegistrable(line.get("email")));
      Role role = attempt(errors, () -> role(line.get("role")));
      if (!errors.isEmpty()) {
        plans.add(RowPlan.invalid(errors));
        continue;
      }
      String key = email.value();
      if (!seen.add(key)) {
        plans.add(RowPlan.duplicate("email"));
        continue;
      }
      User before = byEmail.get(key);
      User after =
          before == null
              ? User.create(store.newUserId(), name, email, role, true, actor.id(), now)
              : before.edit(
                  Optional.of(name), Optional.of(role), Optional.empty(), actor.id(), now);
      try {
        admins = ActiveAdminCount.next(admins, before, after);
      } catch (DomainException e) {
        plans.add(RowPlan.invalid(RowPlan.errors(e, "role")));
        continue;
      }
      if (before == null) {
        plans.add(
            RowPlan.create(
                key, () -> createUser.create(actor, new NewUser(name, key, role, true))));
      } else if (after.equals(before)) {
        plans.add(RowPlan.skip(key));
      } else {
        UserPatch patch = new UserPatch(Optional.of(name), Optional.of(role), Optional.empty());
        plans.add(
            RowPlan.update(
                key, () -> updateUser.update(actor, before.id(), before.version(), patch)));
      }
    }
    return plans;
  }

  private static Role role(String value) {
    if (value == null) {
      throw DomainException.invalid("role", FieldErrorCode.REQUIRED, "The role is required");
    }
    try {
      return Role.valueOf(value.toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw DomainException.invalid("role", FieldErrorCode.INVALID_VALUE, "TEACHER or ADMIN");
    }
  }

  private static <T> T attempt(List<CellError> errors, Supplier<T> check) {
    try {
      return check.get();
    } catch (DomainException e) {
      errors.addAll(RowPlan.errors(e, "email"));
      return null;
    }
  }
}
