package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

public class CancelSubstitution {

  private final SubstitutionStore store;
  private final Clock clock;

  public CancelSubstitution(SubstitutionStore store, Clock clock) {
    this.store = store;
    this.clock = clock;
  }

  public Substitution cancel(CurrentUser actor, String id, long expectedVersion, String reason) {
    return cancel(actor, id, expectedVersion, reason, true);
  }

  Substitution cancel(
      CurrentUser actor, String id, long expectedVersion, String reason, boolean notify) {
    SubstitutionId substitutionId = Commands.id(id);
    Person actorPerson = Commands.person(store, actor);
    Instant now = clock.instant();
    return store.inTransaction(
        tx -> {
          Substitution current =
              DependencyIndex.live(
                  tx.substitution(substitutionId).orElseThrow(Commands::notFound),
                  tx::substitution);
          if (Commands.alreadyDone(current, expectedVersion, s -> cancelledBy(s, actor))) {
            return current;
          }
          Substitution cancelled = current.cancel(actorPerson, actor.isAdmin(), reason, now);
          List<ScheduleLock> locks =
              current.emptyLocks().stream()
                  .map(tx::scheduleLock)
                  .map(lock -> lock.releasing(substitutionId))
                  .toList();
          DependencyIndex.Writes index = DependencyIndex.of(tx, current, cancelled, locks);
          List<Notification> notifications =
              notify
                  ? Outbox.of(
                      tx, actor.id(), NotificationPolicy.cancelled(current, index.after()), clock)
                  : List.<Notification>of();
          tx.save(index.after());
          index.swaps().forEach(tx::save);
          tx.add(SubstitutionEvent.cancelled(current, index.after()));
          locks.forEach(tx::save);
          notifications.forEach(tx::add);
          return index.after();
        });
  }

  private static boolean cancelledBy(Substitution s, CurrentUser actor) {
    return s.status() == SubstitutionStatus.CANCELLED
        && s.cancellation().by() != null
        && s.cancellation().by().id().equals(actor.id());
  }
}
