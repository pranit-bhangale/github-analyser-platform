package org.github.engine.source.internal.sync;

import lombok.extern.slf4j.Slf4j;
import org.github.engine.source.model.RepoStreamEvent;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Bounded queue backing a single live SSE subscriber.
 *
 * <p>Slow consumers never stall sync producers: when full, the oldest queued event is evicted
 * before retrying insertion and dropped events are counted explicitly.
 */
@Slf4j
final class RepoEventSubscription {

    private final BlockingQueue<RepoStreamEvent> queue;
    private final AtomicLong droppedCount = new AtomicLong();

    RepoEventSubscription(final int capacity) {
        this.queue = new ArrayBlockingQueue<>(capacity);
    }

    boolean deliver(final RepoStreamEvent event) {
        if (queue.offer(event)) return true;
        final RepoStreamEvent evicted = queue.poll();
        if (evicted != null) {
            final long totalDropped = droppedCount.incrementAndGet();
            log.debug("Evicted oldest queued SSE event for slow subscriber (droppedCount={})", totalDropped);
        }
        final boolean accepted = queue.offer(event);
        if (!accepted) {
            final long totalDropped = droppedCount.incrementAndGet();
            log.debug("Dropped incoming SSE event because subscriber queue remained full (droppedCount={})", totalDropped);
        }
        return accepted;
    }

    void deliverEndSentinel() {
        while (!queue.offer(RepoStreamEvent.END_OF_SYNC)) {
            final RepoStreamEvent evicted = queue.poll();
            if (evicted == null) break;
            droppedCount.incrementAndGet();
        }
    }

    RepoStreamEvent poll(final long timeoutMillis) throws InterruptedException {
        return queue.poll(timeoutMillis, TimeUnit.MILLISECONDS);
    }

    boolean isEmpty() {
        return queue.isEmpty();
    }

    long droppedCount() {
        return droppedCount.get();
    }

    void clear() {
        queue.clear();
    }
}
