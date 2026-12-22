package org.github.engine.sse.internal.engine;

import io.spring.streamsource.Source;
import org.github.engine.sse.api.SseState;

import java.io.IOException;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

/**
 * Framework-free core. Two virtual threads per stream: producer (reads) and writer (sends).
 * Supports start, pause, resume (continuing from remaining items), and permanent stop.
 */
public final class SseEngine {

    private static final System.Logger LOG = System.getLogger(SseEngine.class.getName());

    private final Semaphore permits;
    private final int queueCapacity;
    private final long heartbeatMillis;
    private final Set<Session<?, ?>> active = ConcurrentHashMap.newKeySet();
    private volatile boolean accepting = true;

    public SseEngine(int maxStreams, int queueCapacity, long heartbeatMillis) {
        if (maxStreams < 1 || queueCapacity < 1 || heartbeatMillis < 1) {
            throw new IllegalArgumentException("maxStreams, queueCapacity, and heartbeatMillis must be positive");
        }
        this.permits = new Semaphore(maxStreams);
        this.queueCapacity = queueCapacity;
        this.heartbeatMillis = heartbeatMillis;
    }

    /**
     * Returns null when at capacity. A non-null session MUST be started (or aborted).
     */
    public <T, E> Session<T, E> newSession(
            Callable<? extends Source<T>> opener,
            Function<? super T, ? extends E> mapper,
            Runnable onCancel, Output<E> out
    ) {
        return newSession(opener, mapper, onCancel, out, Listener.NONE);
    }

    public <T, E> Session<T, E> newSession(
            Callable<? extends Source<T>> opener,
            Function<? super T, ? extends E> mapper,
            Runnable onCancel, Output<E> out, Listener listener
    ) {
        return newSession(opener, mapper, onCancel, out, listener, Delivery.BUFFERED);
    }

    public <T, E> Session<T, E> newSession(
            Callable<? extends Source<T>> opener,
            Function<? super T, ? extends E> mapper,
            Runnable onCancel, Output<E> out,
            Listener listener, Delivery delivery
    ) {
        Objects.requireNonNull(opener, "opener must not be null");
        Objects.requireNonNull(mapper, "mapper must not be null");
        Objects.requireNonNull(onCancel, "onCancel must not be null");
        Objects.requireNonNull(out, "out must not be null");
        Objects.requireNonNull(listener, "listener must not be null");
        Objects.requireNonNull(delivery, "delivery must not be null");
        if (!accepting || !permits.tryAcquire()) return null;
        int window = delivery == Delivery.STRICT ? 1 : queueCapacity;
        var session = new Session<T, E>(opener, mapper, onCancel, out, listener, window);
        active.add(session);
        if (!accepting) session.stop(); // shutdown() ran in between and may have missed it
        return session;
    }

    public int activeStreams() {
        return active.size();
    }

    public int bufferedQueueCapacity() {
        return queueCapacity;
    }

    public void open() {
        accepting = true;
    }

    public void shutdown() {
        accepting = false;
        active.forEach(Session::stop);
    }

    /**
     * BUFFERED: producer may run queueCapacity items ahead. STRICT: window of 1 (produce, consume, produce, consume).
     */
    public enum Delivery {BUFFERED, STRICT}

    public enum Outcome {COMPLETED, FAILED, CANCELLED}

    private enum Signal {DONE, FAILED, STOP}

    /**
     * Where frames go. Only the writer thread calls these.
     */
    public interface Output<E> {

        void data(E event) throws IOException;

        void heartbeat() throws IOException;

        void done() throws IOException;

        void failed() throws IOException;

        void close();
    }

    /**
     * Observes a stream. Must be quick and must not block.
     */
    public interface Listener {

        Listener NONE = new Listener() {
        };

        default void opened() {
        }

        default void produced(long seq) {
        }

        default void consumed(long seq) {
        }

        default void paused() {
        }

        default void resumed() {
        }

        default void closed(Outcome outcome, long produced, long consumed) {
        }
    }

    public final class Session<T, E> {

        private final int window;
        private final BlockingQueue<Object> queue;
        private final ReentrantLock lock = new ReentrantLock();
        private final Condition stateChanged = lock.newCondition();
        private final AtomicInteger running = new AtomicInteger(2);
        private final Callable<? extends Source<T>> opener;
        private final Function<? super T, ? extends E> mapper;
        private final Runnable onCancel;
        private final Output<E> out;

        /**
         * Credits: the producer takes one per item, the consumer returns it after sending.
         */
        private final Semaphore turn;
        private final Listener listener;
        private final AtomicLong produced = new AtomicLong();
        private final AtomicLong consumed = new AtomicLong();

        private boolean started;
        private boolean paused;
        private boolean stopped;
        private SseState state = SseState.READY;

        private Thread producer;
        private volatile Outcome outcome = Outcome.CANCELLED;

        private Session(
                Callable<? extends Source<T>> opener,
                Function<? super T, ? extends E> mapper,
                Runnable onCancel, Output<E> out,
                Listener listener, int window
        ) {
            this.window = window;
            this.listener = listener;
            this.queue = new ArrayBlockingQueue<>(window);
            this.turn = new Semaphore(window);
            this.opener = opener;
            this.mapper = mapper;
            this.onCancel = onCancel;
            this.out = out;
        }

        public int queueCapacity() {
            return window;
        }

        public SseState state() {
            lock.lock();
            try {
                return state;
            } finally {
                lock.unlock();
            }
        }

        /**
         * Starts the producer and writer virtual threads. If {@link #pause()} was called prior to
         * start, the session starts paused and waits for {@link #resume()} before emitting items.
         */
        public void start() {
            lock.lock();
            try {
                if (started || state == SseState.CLOSED) {
                    throw new IllegalStateException("Session already started or closed");
                }
                started = true;
                if (!stopped) {
                    state = paused ? SseState.PAUSED : SseState.RUNNING;
                }
            } finally {
                lock.unlock();
            }
            safely(listener::opened);
            producer = Thread.ofVirtual().name("sse-producer").start(this::produce);
            Thread.ofVirtual().name("sse-writer").start(this::write);
        }

        /**
         * Pauses reading and writing without closing the source or dropping buffered/remaining items.
         * While paused, the writer continues sending heartbeats to keep the connection alive.
         *
         * @return {@code true} if the session is now paused (or was already paused),
         * {@code false} if it is already stopped or closed
         */
        public boolean pause() {
            boolean changed = false;
            lock.lock();
            try {
                if (stopped || state == SseState.CLOSED) {
                    return false;
                }
                if (!paused) {
                    paused = true;
                    state = SseState.PAUSED;
                    changed = true;
                    stateChanged.signalAll();
                }
            } finally {
                lock.unlock();
            }
            if (changed) {
                safely(listener::paused);
            }
            return true;
        }

        private void safely(Runnable call) {
            try {
                call.run();
            } catch (RuntimeException ex) {
                LOG.log(System.Logger.Level.WARNING, "Stream listener failed", ex);
            }
        }

        /**
         * Resumes a paused session from the exact remaining queued and unread items.
         *
         * @return {@code true} if the session is active (or was already unpaused),
         * {@code false} if it is already stopped or closed
         */
        public boolean resume() {
            boolean changed = false;
            lock.lock();
            try {
                if (stopped || state == SseState.CLOSED) {
                    return false;
                }
                if (paused) {
                    paused = false;
                    state = started ? SseState.RUNNING : SseState.READY;
                    changed = true;
                    stateChanged.signalAll();
                }
            } finally {
                lock.unlock();
            }
            if (changed) {
                safely(listener::resumed);
            }
            return true;
        }

        /**
         * Releases the session slot if {@link #start()} was never called.
         * Safe to call after {@link #start()} (becomes a no-op).
         */
        public void abort() {
            boolean shouldRelease = false;
            lock.lock();
            try {
                if (!started && state != SseState.CLOSED) {
                    started = true;
                    stopped = true;
                    paused = false;
                    state = SseState.CLOSED;
                    shouldRelease = true;
                    stateChanged.signalAll();
                }
            } finally {
                lock.unlock();
            }
            if (shouldRelease) {
                queue.clear();
                active.remove(this);
                permits.release();
            }
        }

        /**
         * Permanently stops the session. Safe from any thread, any number of times.
         *
         * @return {@code true} if this call initiated the stop, {@code false} if already stopped/closed
         */
        public boolean stop() {
            lock.lock();
            try {
                if (stopped || state == SseState.CLOSED) {
                    return false;
                }
                stopped = true;
                paused = false;
                state = SseState.STOPPED;
                stateChanged.signalAll();
            } finally {
                lock.unlock();
            }
            queue.clear();
            if (!queue.offer(Signal.STOP)) {
                LOG.log(System.Logger.Level.DEBUG, "Queue refilled; writer will see the stopped flag");
            }
            return true;
        }

        private boolean isStopped() {
            lock.lock();
            try {
                return stopped;
            } finally {
                lock.unlock();
            }
        }

        private boolean shouldHoldForPause() {
            lock.lock();
            try {
                return paused && !stopped;
            } finally {
                lock.unlock();
            }
        }

        private boolean awaitProducerRunnable() throws InterruptedException {
            lock.lock();
            try {
                while (paused && !stopped) {
                    stateChanged.await();
                }
                return !stopped;
            } finally {
                lock.unlock();
            }
        }

        private boolean awaitWriterRunnable() throws InterruptedException, IOException {
            while (true) {
                long waitNanos = TimeUnit.MILLISECONDS.toNanos(heartbeatMillis);
                boolean shouldHeartbeat = false;
                lock.lock();
                try {
                    if (stopped) {
                        return false;
                    }
                    if (!paused) {
                        return true;
                    }
                    while (paused && !stopped) {
                        waitNanos = stateChanged.awaitNanos(waitNanos);
                        if (waitNanos <= 0) {
                            shouldHeartbeat = true;
                            break;
                        }
                    }
                    if (stopped) {
                        return false;
                    }
                    if (!paused) {
                        return true;
                    }
                } finally {
                    lock.unlock();
                }
                out.heartbeat();
            }
        }

        private void produce() {
            try {
                if (isStopped()) return;
                // Opened and closed on this thread, so a source is never left behind.
                try (Source<T> source = opener.call()) {
                    while (awaitProducerRunnable()) {
                        turn.acquire(); // wait for the consumer before reading more
                        if (!awaitProducerRunnable() || !source.receiveNext()) break;
                        E event = Objects.requireNonNull(mapper.apply(source.next()));
                        if (isStopped()) break;
                        long seq = produced.incrementAndGet();
                        safely(() -> listener.produced(seq)); // log before handing over
                        queue.put(event);
                    }
                    // after a cancel nobody is reading, so never block on a last signal
                    if (!isStopped()) queue.put(Signal.DONE);
                }
            } catch (Throwable ex) {
                if (!isStopped()) {
                    LOG.log(System.Logger.Level.WARNING, "SSE source failed", ex);
                    // also covers an interrupt we did not cause, which would otherwise hang the stream
                    try {
                        queue.put(Signal.FAILED);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
            } finally {
                release();
            }
        }

        @SuppressWarnings("unchecked")
        private void write() {
            boolean sourceFinished = false;
            Object pending = null;
            try {
                while (awaitWriterRunnable()) {
                    Object next;
                    if (pending != null) {
                        next = pending;
                        pending = null;
                    } else {
                        next = queue.poll(heartbeatMillis, TimeUnit.MILLISECONDS);
                    }
                    if (next == null) {
                        if (isStopped()) break;
                        out.heartbeat(); // also how a dead idle client is detected
                    } else if (next == Signal.STOP) {
                        break;
                    } else {
                        // Hold item/terminal signal if paused during poll; deliver in exact order on resume.
                        if (shouldHoldForPause()) {
                            pending = next;
                            continue;
                        }
                        if (isStopped()) break;
                        if (next == Signal.DONE || next == Signal.FAILED) {
                            sourceFinished = true;
                            outcome = next == Signal.DONE ? Outcome.COMPLETED : Outcome.FAILED;
                            if (next == Signal.DONE) out.done();
                            else out.failed();
                            break;
                        }
                        out.data((E) next);
                        long seq = consumed.incrementAndGet();
                        safely(() -> listener.consumed(seq));
                        turn.release(); // only now may the producer continue
                    }
                }
            } catch (IOException | IllegalStateException disconnected) {
                LOG.log(System.Logger.Level.DEBUG, "SSE client gone", disconnected);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException ex) {
                LOG.log(System.Logger.Level.WARNING, "SSE write failed", ex);
            } finally {
                pending = null;
                markStopped();
                queue.clear();
                try {
                    out.close();
                } catch (RuntimeException ex) {
                    LOG.log(System.Logger.Level.DEBUG, "SSE close failed", ex);
                }
                if (!sourceFinished && producer.isAlive()) {
                    producer.interrupt();
                    try {
                        onCancel.run();
                    } catch (RuntimeException ex) {
                        LOG.log(System.Logger.Level.WARNING, "onCancel failed", ex);
                    }
                }
                release();
            }
        }

        private void markStopped() {
            lock.lock();
            try {
                stopped = true;
                paused = false;
                if (state != SseState.CLOSED) {
                    state = SseState.STOPPED;
                }
                stateChanged.signalAll();
            } finally {
                lock.unlock();
            }
        }

        /**
         * The slot is freed only when BOTH threads have exited, so threads stay bounded.
         */
        private void release() {
            if (running.decrementAndGet() == 0) {
                lock.lock();
                try {
                    state = SseState.CLOSED;
                    stopped = true;
                    paused = false;
                    stateChanged.signalAll();
                } finally {
                    lock.unlock();
                }
                active.remove(this);
                permits.release();
                safely(() -> listener.closed(outcome, produced.get(), consumed.get()));
            }
        }
    }
}
