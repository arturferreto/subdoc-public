package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.application.port.IdentityTransaction;
import com.arturferreto.subdoc.identity.domain.TermsAcceptance;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

public class InMemoryIdentityStore implements IdentityStore {

  private final ReentrantLock lock = new ReentrantLock();
  private final AtomicInteger ids = new AtomicInteger();
  private final Map<UserId, User> users = new HashMap<>();
  private final Map<String, UserId> authorizations = new HashMap<>();
  private final List<MaintenanceTask> tasks = new ArrayList<>();
  private final List<TermsAcceptance> termsHistory = new ArrayList<>();
  private long activeAdminCount;

  public List<MaintenanceTask> tasks() {
    return List.copyOf(tasks);
  }

  public List<TermsAcceptance> termsHistory() {
    return List.copyOf(termsHistory);
  }

  public User add(User user) {
    lock.lock();
    try {
      users.put(user.id(), user);
      authorizations.put(user.email().value(), user.id());
      return user;
    } finally {
      lock.unlock();
    }
  }

  public void setActiveAdminCount(long count) {
    activeAdminCount = count;
  }

  public long activeAdminCount() {
    return activeAdminCount;
  }

  public Map<String, UserId> authorizations() {
    return Map.copyOf(authorizations);
  }

  @Override
  public Optional<User> findUser(UserId id) {
    lock.lock();
    try {
      return Optional.ofNullable(users.get(id));
    } finally {
      lock.unlock();
    }
  }

  @Override
  public List<User> findUsers() {
    lock.lock();
    try {
      return List.copyOf(users.values());
    } finally {
      lock.unlock();
    }
  }

  @Override
  public Optional<UserId> findUserIdByEmail(String email) {
    lock.lock();
    try {
      return Optional.ofNullable(authorizations.get(email));
    } finally {
      lock.unlock();
    }
  }

  @Override
  public UserId newUserId() {
    return new UserId("generated" + ids.incrementAndGet());
  }

  @Override
  public <T> T inTransaction(Function<IdentityTransaction, T> work) {
    lock.lock();
    try {
      Tx tx = new Tx();
      T result = work.apply(tx);
      for (String email : tx.authorizations.keySet()) {
        if (authorizations.containsKey(email)) {
          throw new DomainException(
              ProblemCode.EMAIL_ALREADY_AUTHORIZED, "The e-mail is already authorized");
        }
      }
      users.putAll(tx.users);
      authorizations.putAll(tx.authorizations);
      if (tx.adminCount != null) {
        activeAdminCount = tx.adminCount;
      }
      tasks.addAll(tx.tasks);
      termsHistory.addAll(tx.termsHistory);
      return result;
    } finally {
      lock.unlock();
    }
  }

  private final class Tx implements IdentityTransaction {

    private final Map<UserId, User> users = new HashMap<>();
    private final Map<String, UserId> authorizations = new HashMap<>();
    private final List<MaintenanceTask> tasks = new ArrayList<>();
    private final List<TermsAcceptance> termsHistory = new ArrayList<>();
    private Long adminCount;
    private boolean wrote;

    @Override
    public Optional<User> user(UserId id) {
      requireNoWrites();
      return Optional.ofNullable(InMemoryIdentityStore.this.users.get(id));
    }

    @Override
    public Optional<UserId> userIdByEmail(String email) {
      requireNoWrites();
      return Optional.ofNullable(InMemoryIdentityStore.this.authorizations.get(email));
    }

    @Override
    public long activeAdminCount() {
      requireNoWrites();
      return InMemoryIdentityStore.this.activeAdminCount;
    }

    @Override
    public void saveUser(User user) {
      wrote = true;
      users.put(user.id(), user);
    }

    @Override
    public void createAuthorization(String email, UserId userId, Instant createdAt) {
      wrote = true;
      authorizations.put(email, userId);
    }

    @Override
    public void saveActiveAdminCount(long count) {
      wrote = true;
      adminCount = count;
    }

    @Override
    public void addTermsAcceptance(UserId id, TermsAcceptance acceptance) {
      wrote = true;
      termsHistory.add(acceptance);
    }

    @Override
    public void add(MaintenanceTask task) {
      wrote = true;
      tasks.add(task);
    }

    private void requireNoWrites() {
      if (wrote) {
        throw new IllegalStateException("Firestore transactions require reads before writes");
      }
    }
  }
}
