package org.github.engine.sse.internal.engine;

import org.github.engine.sse.api.SseState;
import org.github.engine.sse.internal.source.Sources;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SseEngineTest {

    @Test
    void validatesConstructorArguments() {
        assertThatThrownBy(() -> new SseEngine(0, 1, 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SseEngine(1, 0, 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SseEngine(1, 1, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void strictUsesCapacityOneAndBufferedUsesConfiguredCapacity() {
        var engine = new SseEngine(2, 256, 5_000);
        var out = new RecordingOutput<String>();

        var strict = engine.newSession(
                () -> Sources.of(Stream.<String>empty()), s -> s, () -> {}, out,
                SseEngine.Listener.NONE, SseEngine.Delivery.STRICT
        );
        var buffered = engine.newSession(
                () -> Sources.of(Stream.<String>empty()), s -> s, () -> {}, out,
                SseEngine.Listener.NONE, SseEngine.Delivery.BUFFERED
        );

        assertThat(strict).isNotNull();
        assertThat(buffered).isNotNull();
        assertThat(strict.queueCapacity()).isEqualTo(1);
        assertThat(buffered.queueCapacity()).isEqualTo(256);

        strict.abort();
        buffered.abort();
    }

    @Test
    void strictModePreventsProducerFromRunningAheadWhileWriterIsBlocked() throws Exception {
        var engine = new SseEngine(1, 256, 5_000);
        var producedCount = new AtomicInteger();
        var firstDataEntered = new CountDownLatch(1);
        var releaseFirstData = new CountDownLatch(1);
        var closedLatch = new CountDownLatch(1);
        var out = new RecordingOutput<String>() {
            @Override
            public void data(String event) {
                super.data(event);
                if (event.equals("item-1")) {
                    firstDataEntered.countDown();
                    await(releaseFirstData);
                }
            }
        };

        var session = engine.newSession(
                () -> Sources.of(IntStream.rangeClosed(1, 5).mapToObj(i -> {
                    producedCount.incrementAndGet();
                    return "item-" + i;
                })),
                s -> s,
                () -> {},
                out,
                closedListener(closedLatch),
                SseEngine.Delivery.STRICT
        );

        assertThat(session).isNotNull();
        session.start();

        assertThat(firstDataEntered.await(5, TimeUnit.SECONDS)).isTrue();
        Thread.sleep(60);
        assertThat(producedCount.get()).isEqualTo(1);

        releaseFirstData.countDown();
        assertThat(closedLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(out.events).containsExactly("item-1", "item-2", "item-3", "item-4", "item-5");
    }

    @Test
    void bufferedModeAllowsProducerToRunAheadUpTo256() throws Exception {
        var engine = new SseEngine(1, 256, 5_000);
        var producedCount = new AtomicInteger();
        var firstDataEntered = new CountDownLatch(1);
        var releaseFirstData = new CountDownLatch(1);
        var bufferedEnough = new CountDownLatch(1);
        var closedLatch = new CountDownLatch(1);
        var out = new RecordingOutput<String>() {
            @Override
            public void data(String event) {
                super.data(event);
                if (event.equals("item-1")) {
                    firstDataEntered.countDown();
                    await(releaseFirstData);
                }
            }
        };

        var session = engine.newSession(
                () -> Sources.of(IntStream.rangeClosed(1, 300).mapToObj(i -> {
                    int n = producedCount.incrementAndGet();
                    if (n == 256) {
                        bufferedEnough.countDown();
                    }
                    return "item-" + i;
                })),
                s -> s,
                () -> {},
                out,
                closedListener(closedLatch),
                SseEngine.Delivery.BUFFERED
        );

        assertThat(session).isNotNull();
        session.start();

        assertThat(firstDataEntered.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(bufferedEnough.await(5, TimeUnit.SECONDS)).isTrue();
        Thread.sleep(60);
        assertThat(producedCount.get()).isEqualTo(256);

        releaseFirstData.countDown();
        assertThat(closedLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(out.events).hasSize(300);
        assertThat(out.events.getFirst()).isEqualTo("item-1");
        assertThat(out.events.getLast()).isEqualTo("item-300");
    }

    @Test
    void pauseAndResumeContinueFromRemainingItemsInStrictAndBufferedModes() throws Exception {
        for (var mode : SseEngine.Delivery.values()) {
            var engine = new SseEngine(1, 256, 30);
            var pauseAt = new CountDownLatch(1);
            var pausedEvents = new AtomicInteger();
            var resumedEvents = new AtomicInteger();
            var closedLatch = new CountDownLatch(1);
            var hbWhilePaused = new CountDownLatch(1);
            var isPaused = new AtomicBoolean();
            var outcomeRef = new AtomicReference<SseEngine.Outcome>();

            var ref = new AtomicReference<SseEngine.Session<String, String>>();
            var out = new RecordingOutput<String>() {
                @Override
                public void data(String event) {
                    super.data(event);
                    if (event.equals("item-5")) {
                        isPaused.set(true);
                        assertThat(ref.get().pause()).isTrue();
                        pauseAt.countDown();
                    }
                }

                @Override
                public void heartbeat() {
                    super.heartbeat();
                    if (isPaused.get()) {
                        hbWhilePaused.countDown();
                    }
                }
            };

            var session = engine.newSession(
                    () -> Sources.of(IntStream.rangeClosed(1, 20).mapToObj(i -> "item-" + i)),
                    s -> s,
                    () -> {},
                    out,
                    new SseEngine.Listener() {
                        @Override
                        public void paused() {
                            pausedEvents.incrementAndGet();
                        }

                        @Override
                        public void resumed() {
                            resumedEvents.incrementAndGet();
                        }

                        @Override
                        public void closed(SseEngine.Outcome outcome, long produced, long consumed) {
                            outcomeRef.set(outcome);
                            closedLatch.countDown();
                        }
                    },
                    mode
            );
            assertThat(session).isNotNull();
            ref.set(session);
            session.start();

            assertThat(pauseAt.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(session.state()).isEqualTo(SseState.PAUSED);
            assertThat(session.pause()).isTrue(); // idempotent

            // Heartbeats continue while paused, and no further items are delivered.
            assertThat(hbWhilePaused.await(5, TimeUnit.SECONDS)).isTrue();
            int countWhilePaused = out.events.size();
            Thread.sleep(60);
            assertThat(out.events).hasSize(countWhilePaused);

            isPaused.set(false);
            assertThat(session.resume()).isTrue();
            assertThat(session.resume()).isTrue(); // idempotent
            assertThat(closedLatch.await(5, TimeUnit.SECONDS)).isTrue();

            var expected = IntStream.rangeClosed(1, 20).mapToObj(i -> "item-" + i).toList();
            assertThat(out.events).containsExactlyElementsOf(expected);
            assertThat(out.done.get()).isTrue();
            assertThat(outcomeRef.get()).isEqualTo(SseEngine.Outcome.COMPLETED);
            assertThat(pausedEvents.get()).isEqualTo(1);
            assertThat(resumedEvents.get()).isEqualTo(1);
            assertThat(session.state()).isEqualTo(SseState.CLOSED);
            assertThat(session.pause()).isFalse();
            assertThat(session.resume()).isFalse();
            assertThat(session.stop()).isFalse();
            assertThat(engine.activeStreams()).isZero();
        }
    }

    @Test
    void pauseBeforeStartWaitsForResume() throws Exception {
        var engine = new SseEngine(1, 256, 30);
        var out = new RecordingOutput<String>();
        var closedLatch = new CountDownLatch(1);
        var hbSeen = new CountDownLatch(1);

        var session = engine.newSession(
                () -> Sources.of(Stream.of("a", "b", "c")),
                s -> s,
                () -> {},
                new RecordingOutput<>() {
                    @Override
                    public void data(String event) {
                        out.data(event);
                    }

                    @Override
                    public void heartbeat() {
                        out.heartbeat();
                        hbSeen.countDown();
                    }

                    @Override
                    public void done() {
                        out.done();
                    }

                    @Override
                    public void failed() {
                        out.failed();
                    }

                    @Override
                    public void close() {
                        out.close();
                    }
                },
                closedListener(closedLatch),
                SseEngine.Delivery.BUFFERED
        );

        assertThat(session).isNotNull();
        assertThat(session.pause()).isTrue();
        assertThat(session.state()).isEqualTo(SseState.PAUSED);

        session.start();
        assertThat(hbSeen.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(out.events).isEmpty();
        assertThat(out.done.get()).isFalse();

        assertThat(session.resume()).isTrue();
        assertThat(closedLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(out.events).containsExactly("a", "b", "c");
        assertThat(out.done.get()).isTrue();
    }

    @Test
    void stopWhilePausedUnblocksThreadsAndReleasesPermit() throws Exception {
        var engine = new SseEngine(1, 256, 5_000);
        var out = new RecordingOutput<String>();
        var closedLatch = new CountDownLatch(1);
        var outcomeRef = new AtomicReference<SseEngine.Outcome>();

        var session = engine.newSession(
                () -> Sources.of(Stream.generate(() -> "x")),
                s -> s,
                () -> {},
                out,
                new SseEngine.Listener() {
                    @Override
                    public void closed(SseEngine.Outcome outcome, long produced, long consumed) {
                        outcomeRef.set(outcome);
                        closedLatch.countDown();
                    }
                },
                SseEngine.Delivery.BUFFERED
        );

        assertThat(session).isNotNull();
        assertThat(session.pause()).isTrue();
        session.start();
        Thread.sleep(40);

        assertThat(session.stop()).isTrue();
        assertThat(session.stop()).isFalse(); // idempotent
        assertThat(session.resume()).isFalse();
        assertThat(session.pause()).isFalse();

        assertThat(closedLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(outcomeRef.get()).isEqualTo(SseEngine.Outcome.CANCELLED);
        assertThat(out.closed.get()).isTrue();
        assertThat(engine.activeStreams()).isZero();
    }

    @Test
    void emitsFailedWhenSourceThrowsOrMapperReturnsNull() throws Exception {
        var engine = new SseEngine(2, 2, 5_000);
        var out = new RecordingOutput<String>();
        var closedLatch = new CountDownLatch(1);
        var outcomeRef = new AtomicReference<SseEngine.Outcome>();

        var session = engine.newSession(
                () -> Sources.of(Stream.of("ok")),
                s -> null,
                () -> {},
                out,
                new SseEngine.Listener() {
                    @Override
                    public void closed(SseEngine.Outcome outcome, long produced, long consumed) {
                        outcomeRef.set(outcome);
                        closedLatch.countDown();
                    }
                },
                SseEngine.Delivery.BUFFERED
        );

        assertThat(session).isNotNull();
        session.start();

        assertThat(closedLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(out.failed.get()).isTrue();
        assertThat(out.done.get()).isFalse();
        assertThat(out.closed.get()).isTrue();
        assertThat(outcomeRef.get()).isEqualTo(SseEngine.Outcome.FAILED);
    }

    @Test
    void closesOutputOnClientDisconnect() throws Exception {
        var engine = new SseEngine(1, 2, 5_000);
        var closed = new AtomicBoolean();
        var cancelled = new CountDownLatch(1);
        var doneLatch = new CountDownLatch(1);
        var outcomeRef = new AtomicReference<SseEngine.Outcome>();

        var session = engine.newSession(
                () -> Sources.of(Stream.generate(() -> "x")),
                s -> s,
                cancelled::countDown,
                new SseEngine.Output<>() {
                    @Override
                    public void data(String event) throws IOException {
                        throw new IOException("client gone");
                    }

                    @Override
                    public void heartbeat() {
                    }

                    @Override
                    public void done() {
                    }

                    @Override
                    public void failed() {
                    }

                    @Override
                    public void close() {
                        closed.set(true);
                    }
                },
                new SseEngine.Listener() {
                    @Override
                    public void closed(SseEngine.Outcome outcome, long produced, long consumed) {
                        outcomeRef.set(outcome);
                        doneLatch.countDown();
                    }
                },
                SseEngine.Delivery.BUFFERED
        );

        assertThat(session).isNotNull();
        session.start();

        assertThat(doneLatch.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(closed.get()).isTrue();
        assertThat(outcomeRef.get()).isEqualTo(SseEngine.Outcome.CANCELLED);
        assertThat(engine.activeStreams()).isZero();
    }

    @Test
    void abortReleasesPermitWhenStartIsNeverCalled() {
        var engine = new SseEngine(1, 1, 5_000);
        var out = new RecordingOutput<String>();

        var first = engine.newSession(() -> Sources.of(Stream.<String>empty()), s -> s, () -> {}, out);
        assertThat(first).isNotNull();
        assertThat(engine.activeStreams()).isEqualTo(1);
        assertThat(engine.newSession(() -> Sources.of(Stream.<String>empty()), s -> s, () -> {}, out)).isNull();

        first.abort();
        first.abort(); // idempotent

        assertThat(engine.activeStreams()).isZero();
        assertThatThrownBy(first::start).isInstanceOf(IllegalStateException.class);

        var second = engine.newSession(() -> Sources.of(Stream.<String>empty()), s -> s, () -> {}, out);
        assertThat(second).isNotNull();
        second.abort();
    }

    private static SseEngine.Listener closedListener(CountDownLatch latch) {
        return new SseEngine.Listener() {
            @Override
            public void closed(SseEngine.Outcome outcome, long produced, long consumed) {
                latch.countDown();
            }
        };
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private static class RecordingOutput<E> implements SseEngine.Output<E> {
        final List<E> events = new CopyOnWriteArrayList<>();
        final AtomicInteger heartbeats = new AtomicInteger();
        final AtomicBoolean done = new AtomicBoolean();
        final AtomicBoolean failed = new AtomicBoolean();
        final AtomicBoolean closed = new AtomicBoolean();

        @Override
        public void data(E event) {
            events.add(event);
        }

        @Override
        public void heartbeat() {
            heartbeats.incrementAndGet();
        }

        @Override
        public void done() {
            done.set(true);
        }

        @Override
        public void failed() {
            failed.set(true);
        }

        @Override
        public void close() {
            closed.set(true);
        }
    }
}
