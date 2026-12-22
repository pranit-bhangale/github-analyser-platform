package org.github.engine.source.internal.sync;

import lombok.Builder;
import org.github.engine.source.api.RepoSummary;
import org.github.engine.source.model.RepoStreamEvent;
import org.github.engine.source.model.RepoSyncState;
import org.github.engine.source.model.RepoSyncStatusResponse;

import java.time.Instant;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe per-user sync state machine and live subscriber registry.
 *
 * <p>All terminal transitions emit {@code sync-summary} and the end sentinel while holding
 * {@link #lock} before clearing {@link #running}, making subscribe-then-snapshot strictly race-free.
 */
final class RepoSyncStatusTracker {

    private final ReentrantLock lock = new ReentrantLock();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicLong eventSeq = new AtomicLong();
    private final CopyOnWriteArrayList<RepoEventSubscription> subscribers = new CopyOnWriteArrayList<>();
    private final int subscriberQueueCapacity;

    private volatile RepoSyncStatusResponse status = RepoSyncStatusResponse.idle();

    RepoSyncStatusTracker(final int subscriberQueueCapacity) {
        this.subscriberQueueCapacity = subscriberQueueCapacity;
    }

    RepoSyncStatusResponse currentStatus() {
        return status;
    }

    boolean isRunning() {
        return running.get();
    }

    boolean tryStart(final Instant startedAt) {
        lock.lock();
        try {
            if (!running.compareAndSet(false, true)) {
                return false;
            }
            final RepoSyncStatusResponse runningStatus = RepoSyncStatusResponse.builder()
                    .state(RepoSyncState.RUNNING)
                    .startedAt(startedAt)
                    .build();
            this.status = runningStatus;
            broadcastLocked(formatNamed("sync-status", runningStatus));
            return true;
        } finally {
            lock.unlock();
        }
    }

    void publishRepo(final RepoSummary repo) {
        lock.lock();
        try {
            broadcastLocked(RepoSyncEventFormatter.repoEvent(repo));
        } finally {
            lock.unlock();
        }
    }

    void updateProgress(final RepoSyncStatusResponse progress) {
        lock.lock();
        try {
            this.status = progress;
            broadcastLocked(formatNamed("sync-status", progress));
        } finally {
            lock.unlock();
        }
    }

    void complete(final RepoSyncStatusResponse terminalStatus) {
        lock.lock();
        try {
            this.status = terminalStatus;
            broadcastLocked(formatNamed("sync-summary", terminalStatus));
            for (final RepoEventSubscription subscriber : subscribers) {
                subscriber.deliverEndSentinel();
            }
            running.set(false);
        } finally {
            lock.unlock();
        }
    }

    SubscriptionSnapshot subscribeIfRunning() {
        final RepoEventSubscription subscription = new RepoEventSubscription(subscriberQueueCapacity);
        lock.lock();
        try {
            final boolean live = running.get();
            if (live) {
                subscribers.add(subscription);
            }
            return SubscriptionSnapshot.builder()
                    .live(live)
                    .initialStatus(status)
                    .subscription(live ? subscription : null)
                    .build();
        } finally {
            lock.unlock();
        }
    }

    void unsubscribe(final RepoEventSubscription subscription) {
        if (subscription == null) {
            return;
        }
        subscribers.remove(subscription);
        subscription.clear();
    }

    RepoStreamEvent formatNamed(final String name, final Object payload) {
        return RepoSyncEventFormatter.namedEvent(String.valueOf(eventSeq.incrementAndGet()), name, payload);
    }

    private void broadcastLocked(final RepoStreamEvent event) {
        for (final RepoEventSubscription subscriber : subscribers) {
            subscriber.deliver(event);
        }
    }

    @Builder
    record SubscriptionSnapshot(
            boolean live,
            RepoSyncStatusResponse initialStatus,
            RepoEventSubscription subscription
    ) {
    }
}
