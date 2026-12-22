package org.github.engine.sse.api;

import io.spring.streamsource.Source;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;

import java.io.InputStream;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Public API for streaming Server-Sent Events (SSE) from Spring MVC controller handlers.
 *
 * <p>Must be invoked on an active HTTP request thread. Clients may override the delivery
 * mode per request via {@code ?mode=strict} or {@code ?mode=buffered}; otherwise the
 * configured {@code sse.default-mode} applies.
 *
 * <p>Responses include {@code X-Stream-Id}, {@code X-Sse-Mode}, and {@code X-Sse-Queue-Capacity}.
 * Use the stream ID with {@link #pause(String)}, {@link #resume(String)}, {@link #stop(String)},
 * and {@link #state(String)} to control an active stream.
 *
 * <p>Annotate controller methods with {@link StreamLog} to customize stream log names and
 * enable per-item logging.
 */
public interface SseStreamer {

    /**
     * Streams items from a {@link Source} created lazily on the producer virtual thread.
     *
     * @param opener opens the source; invoked and closed on the producer thread
     * @param mapper converts each non-null item into an SSE event; must not return {@code null}
     * @param <T>    source item type
     * @return SSE HTTP response with {@code text/event-stream} content type
     */
    <T> ResponseEntity<SseEmitter> stream(
            Callable<? extends Source<T>> opener,
            Function<? super T, SseEventBuilder> mapper
    );

    /**
     * Streams items from a {@link Source} with an optional cancellation callback for
     * blocking resources that do not respond to thread interruption (e.g., {@code Process.destroy()},
     * {@code Statement.cancel()}, or closing an underlying stream).
     *
     * <p>{@code onCancel} must be idempotent and safe to run even if {@code opener} has not returned yet.
     *
     * @param opener   opens the source; invoked and closed on the producer thread
     * @param mapper   converts each non-null item into an SSE event; must not return {@code null}
     * @param onCancel invoked when the stream stops before the source finishes
     * @param <T>      source item type
     * @return SSE HTTP response with {@code text/event-stream} content type
     */
    <T> ResponseEntity<SseEmitter> stream(
            Callable<? extends Source<T>> opener,
            Function<? super T, SseEventBuilder> mapper,
            Runnable onCancel
    );

    /**
     * Streams UTF-8 lines from an {@link InputStream} opened on the producer thread.
     * The stream is closed automatically when the SSE session ends.
     */
    ResponseEntity<SseEmitter> streamLines(
            Callable<? extends InputStream> opener,
            Function<? super String, SseEventBuilder> mapper
    );

    /**
     * Streams UTF-8 lines from an {@link InputStream} with a cancellation callback.
     */
    ResponseEntity<SseEmitter> streamLines(
            Callable<? extends InputStream> opener,
            Function<? super String, SseEventBuilder> mapper,
            Runnable onCancel
    );

    /**
     * Streams non-null elements from a Java {@link Stream} opened on the producer thread.
     * The {@link Stream} is closed automatically when the SSE session ends.
     */
    <T> ResponseEntity<SseEmitter> streamOf(
            Callable<? extends Stream<T>> opener,
            Function<? super T, SseEventBuilder> mapper
    );

    /**
     * Streams non-null elements from a Java {@link Stream} with a cancellation callback.
     */
    <T> ResponseEntity<SseEmitter> streamOf(
            Callable<? extends Stream<T>> opener,
            Function<? super T, SseEventBuilder> mapper,
            Runnable onCancel
    );

    /**
     * Pauses reading and delivery for the given active stream without closing it.
     * Heartbeats continue while paused, and buffered/remaining items are preserved in order.
     *
     * @return {@code true} if the stream is now paused (or already paused),
     * {@code false} if not found, stopped, or closed
     */
    boolean pause(String streamId);

    /**
     * Resumes a paused stream from the exact remaining queued and unread items.
     *
     * @return {@code true} if the stream is active (or already running),
     * {@code false} if not found, stopped, or closed
     */
    boolean resume(String streamId);

    /**
     * Permanently stops and closes the given active stream.
     *
     * @return {@code true} if this call initiated the stop,
     * {@code false} if not found or already stopped/closed
     */
    boolean stop(String streamId);

    /**
     * Returns the current lifecycle state of the given active stream, if still registered.
     */
    Optional<SseState> state(String streamId);

    /**
     * Returns the number of currently active SSE sessions.
     */
    int activeStreams();
}
