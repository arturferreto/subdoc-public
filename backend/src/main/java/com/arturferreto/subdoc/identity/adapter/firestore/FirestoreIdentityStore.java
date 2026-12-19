package com.arturferreto.subdoc.identity.adapter.firestore;

import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.application.port.IdentityTransaction;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.identity.domain.InstitutionalEmail;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.TermsAcceptance;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.adapter.firestore.MaintenanceTaskDocuments;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.platform.firebase.FirestoreCalls;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Transaction;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
class FirestoreIdentityStore implements IdentityStore {

  static final String USERS = UserDocuments.COLLECTION;
  static final String DIRECTORY = UserDocuments.DIRECTORY;
  static final String TERMS_ACCEPTANCES = "terms_acceptances";
  static final String AUTHORIZATIONS = "user_authorizations";
  static final String ADMIN_STATS_PATH = "system/admin_stats";
  static final String ACTIVE_ADMIN_COUNT = "active_admin_count";

  private static final Logger log = LoggerFactory.getLogger(FirestoreIdentityStore.class);

  private final Firestore firestore;
  private final EmailDomainPolicy domainPolicy;

  FirestoreIdentityStore(Firestore firestore, EmailDomainPolicy domainPolicy) {
    this.firestore = firestore;
    this.domainPolicy = domainPolicy;
  }

  @Override
  public Optional<User> findUser(UserId id) {
    return Optional.of(FirestoreCalls.await(user(id).get()))
        .filter(DocumentSnapshot::exists)
        .map(this::toUser);
  }

  @Override
  public Optional<UserId> findUserIdByEmail(String email) {
    return Optional.of(FirestoreCalls.await(authorization(email).get()))
        .filter(DocumentSnapshot::exists)
        .map(Mapping::authorizedUserId);
  }

  @Override
  public List<User> findUsers() {
    return FirestoreCalls.await(firestore.collection(USERS).get()).getDocuments().stream()
        .map(this::toUser)
        .toList();
  }

  @Override
  public UserId newUserId() {
    return new UserId(firestore.collection(USERS).document().getId());
  }

  @Override
  public <T> T inTransaction(Function<IdentityTransaction, T> work) {
    try {
      return FirestoreCalls.await(
          firestore.runTransaction(tx -> work.apply(new FirestoreTransaction(tx))));
    } catch (RuntimeException e) {
      if (FirestoreCalls.alreadyExists(e)) {
        throw new DomainException(
            ProblemCode.EMAIL_ALREADY_AUTHORIZED, "The e-mail is already authorized");
      }
      throw e;
    }
  }

  private User toUser(DocumentSnapshot doc) {
    InstitutionalEmail email;
    try {
      email = domainPolicy.requireAllowed(doc.getString("email"));
    } catch (DomainException e) {
      log.error("User {} has an e-mail outside the allowed domain and is refused", doc.getId());
      throw e;
    }
    return Mapping.user(doc, email);
  }

  private DocumentReference user(UserId id) {
    return firestore.collection(USERS).document(id.value());
  }

  private DocumentReference authorization(String email) {
    return firestore.collection(AUTHORIZATIONS).document(email);
  }

  private final class FirestoreTransaction implements IdentityTransaction {

    private final Transaction tx;

    FirestoreTransaction(Transaction tx) {
      this.tx = tx;
    }

    @Override
    public Optional<User> user(UserId id) {
      return Optional.of(FirestoreCalls.await(tx.get(FirestoreIdentityStore.this.user(id))))
          .filter(DocumentSnapshot::exists)
          .map(FirestoreIdentityStore.this::toUser);
    }

    @Override
    public Optional<UserId> userIdByEmail(String email) {
      return Optional.of(FirestoreCalls.await(tx.get(authorization(email))))
          .filter(DocumentSnapshot::exists)
          .map(Mapping::authorizedUserId);
    }

    @Override
    public long activeAdminCount() {
      DocumentSnapshot stats = FirestoreCalls.await(tx.get(firestore.document(ADMIN_STATS_PATH)));
      Long count = stats.exists() ? stats.getLong(ACTIVE_ADMIN_COUNT) : null;
      return count == null ? 0 : count;
    }

    @Override
    public void saveUser(User user) {
      tx.set(FirestoreIdentityStore.this.user(user.id()), Mapping.userFields(user));
      tx.set(firestore.collection(DIRECTORY).document(user.id().value()), Mapping.directory(user));
    }

    @Override
    public void createAuthorization(String email, UserId userId, Instant createdAt) {
      tx.create(
          authorization(email),
          Map.of("user_id", userId.value(), "created_at", Mapping.timestamp(createdAt)));
    }

    @Override
    public void saveActiveAdminCount(long count) {
      tx.set(firestore.document(ADMIN_STATS_PATH), Map.of(ACTIVE_ADMIN_COUNT, count));
    }

    @Override
    public void addTermsAcceptance(UserId id, TermsAcceptance acceptance) {
      tx.set(
          FirestoreIdentityStore.this.user(id).collection(TERMS_ACCEPTANCES).document(),
          Mapping.termsAcceptance(acceptance));
    }

    @Override
    public void add(MaintenanceTask task) {
      tx.set(
          firestore.collection(MaintenanceTaskDocuments.MAINTENANCE_TASKS).document(task.id()),
          MaintenanceTaskDocuments.fields(task));
    }
  }

  static final class Mapping {

    private Mapping() {}

    static User user(DocumentSnapshot doc, InstitutionalEmail email) {
      return new User(
          new UserId(doc.getId()),
          doc.getString("name"),
          email,
          Role.valueOf(doc.getString("role")),
          Boolean.TRUE.equals(doc.getBoolean(UserDocuments.IS_ACTIVE)),
          doc.getString("firebase_uid"),
          doc.getString("photo_url"),
          userId(doc.getString("created_by_id")),
          instant(doc.getTimestamp("created_at")),
          instant(doc.getTimestamp("updated_at")),
          userId(doc.getString("updated_by_id")),
          instant(doc.getTimestamp("last_login_at")),
          number(doc.getLong("version")),
          number(doc.getLong(UserDocuments.ACTIVE_SCHEDULE_COUNT)),
          termsAcceptance(doc));
    }

    static UserId authorizedUserId(DocumentSnapshot doc) {
      return new UserId(doc.getString("user_id"));
    }

    static Map<String, Object> userFields(User user) {
      Map<String, Object> fields = new HashMap<>();
      fields.put("name", user.name());
      fields.put("email", user.email().value());
      fields.put("role", user.role().name());
      fields.put(UserDocuments.IS_ACTIVE, user.active());
      fields.put("firebase_uid", user.firebaseUid());
      fields.put("photo_url", user.photoUrl());
      fields.put("created_by_id", value(user.createdById()));
      fields.put("created_at", timestamp(user.createdAt()));
      fields.put("updated_at", timestamp(user.updatedAt()));
      fields.put("updated_by_id", value(user.updatedById()));
      fields.put("last_login_at", timestamp(user.lastLoginAt()));
      fields.put("version", user.version());
      fields.put(UserDocuments.ACTIVE_SCHEDULE_COUNT, user.activeScheduleCount());
      fields.put(
          "terms_acceptance",
          user.termsAcceptance() == null ? null : termsAcceptance(user.termsAcceptance()));
      return fields;
    }

    static Map<String, Object> directory(User user) {
      Map<String, Object> fields = new HashMap<>();
      fields.put("name", user.name());
      fields.put("email", user.email().value());
      fields.put("photo_url", user.photoUrl());
      fields.put(UserDocuments.IS_ACTIVE, user.active());
      fields.put(UserDocuments.CAN_SUBSTITUTE, user.canSubstitute());
      fields.put(UserDocuments.HAS_SCHEDULE, user.hasSchedule());
      return fields;
    }

    static Map<String, Object> termsAcceptance(TermsAcceptance acceptance) {
      return Map.of(
          "version", acceptance.version(), "accepted_at", timestamp(acceptance.acceptedAt()));
    }

    private static TermsAcceptance termsAcceptance(DocumentSnapshot doc) {
      String version = doc.getString("terms_acceptance.version");
      return version == null
          ? null
          : new TermsAcceptance(version, instant(doc.getTimestamp("terms_acceptance.accepted_at")));
    }

    static Timestamp timestamp(Instant instant) {
      return FirestoreCalls.timestamp(instant);
    }

    private static Instant instant(Timestamp timestamp) {
      return FirestoreCalls.instant(timestamp);
    }

    private static UserId userId(String value) {
      return value == null ? null : new UserId(value);
    }

    private static String value(UserId id) {
      return id == null ? null : id.value();
    }

    private static long number(Long value) {
      return value == null ? 0 : value;
    }
  }
}
