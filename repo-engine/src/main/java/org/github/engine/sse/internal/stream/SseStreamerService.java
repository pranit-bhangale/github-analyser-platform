package org.github.engine.sse.internal.stream;

import io.spring.streamsource.Source;
import jakarta.servlet.http.HttpServletRequest;
import org.github.engine.sse.api.SseState;
import org.github.engine.sse.api.SseStreamer;
import org.github.engine.sse.api.StreamLog;
import org.github.engine.sse.internal.config.SseProperties;
import org.github.engine.sse.internal.engine.SseEngine;
import org.github.engine.sse.internal.source.Sources;
import org.github.engine.sse.logging.StreamLogger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.SmartLifecycle;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Default {@link SseStreamer} implementation backed by {@link SseEngine}.
 */
@Component
@EnableConfigurationProperties(SseProperties.class)
public class SseStreamerService implements SseStreamer, SmartLifecycle {

    private final SseEngine engine;
    private final long timeoutMillis;
    private final SseEngine.Delivery defaultMode;
    private final ConcurrentHashMap<String, SseEngine.Session<?, ?>> sessions = new ConcurrentHashMap<>();
    private volatile boolean running;

    public SseStreamerService(SseProperties p) {
        this.engine = new SseEngine(p.maxConnection(), p.queueCapacity(), p.heartbeatInterval());
        this.timeoutMillis = p.maxDuration().toMillis();
        this.defaultMode = p.defaultMode();
    }

    @Override
    public <T> ResponseEntity<SseEmitter> stream(
            Callable<? extends Source<T>> opener,
            Function<? super T, SseEventBuilder> mapper
    ) {
        return stream(opener, mapper, () -> {
        });
    }

    /**
     * onCancel: for sources that ignore interrupts (Process.destroy, Statement.cancel, close a stream).
     */
    @Override
    public <T> ResponseEntity<SseEmitter> stream(
            Callable<? extends Source<T>> opener,
            Function<? super T, SseEventBuilder> mapper,
            Runnable onCancel
    ) {
        Objects.requireNonNull(opener, "opener must not be null");
        Objects.requireNonNull(mapper, "mapper must not be null");
        Objects.requireNonNull(onCancel, "onCancel must not be null");

        var request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
        var delivery = delivery(request);
        var streamId = UUID.randomUUID().toString();
        var logger = logger(streamId, request, delivery);
        var listener = new SseEngine.Listener() {
            @Override
            public void opened() {
                logger.opened();
            }

            @Override
            public void produced(long seq) {
                logger.produced(seq);
            }

            @Override
            public void consumed(long seq) {
                logger.consumed(seq);
            }

            @Override
            public void paused() {
                logger.paused();
            }

            @Override
            public void resumed() {
                logger.resumed();
            }

            @Override
            public void closed(SseEngine.Outcome outcome, long produced, long consumed) {
                sessions.remove(streamId);
                logger.closed(outcome, produced, consumed);
            }
        };

        var emitter = new SseEmitter(timeoutMillis);
        var session = engine.newSession(opener, mapper, onCancel, new EmitterOutput(emitter), listener, delivery);
        if (session == null) {
            LoggerFactory.getLogger("sse.stream").warn("rejected {} {}: activeStreams={}",
                    request.getMethod(), request.getRequestURI(), engine.activeStreams());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Too many streams");
        }
        sessions.put(streamId, session);
        boolean started = false;
        try {
            emitter.onCompletion(session::stop);
            emitter.onError(ex -> session.stop());
            emitter.onTimeout(() -> {
                session.stop();
                safeComplete(emitter);
            });
            session.start();
            started = true;
        } finally {
            if (!started) {
                sessions.remove(streamId);
                session.abort();
            }
        }
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .cacheControl(CacheControl.noCache())
                .header("X-Stream-Id", streamId)
                .header("X-Sse-Mode", delivery.name())
                .header("X-Sse-Queue-Capacity", String.valueOf(session.queueCapacity()))
                .header("X-Accel-Buffering", "no") // stop nginx buffering
                .body(emitter);
    }

    @Override
    public ResponseEntity<SseEmitter> streamLines(
            Callable<? extends InputStream> opener,
            Function<? super String, SseEventBuilder> mapper
    ) {
        return streamLines(opener, mapper, () -> {
        });
    }

    @Override
    public ResponseEntity<SseEmitter> streamLines(
            Callable<? extends InputStream> opener,
            Function<? super String, SseEventBuilder> mapper,
            Runnable onCancel
    ) {
        Objects.requireNonNull(opener, "opener must not be null");
        return stream(() -> Sources.lines(Objects.requireNonNull(opener.call(), "InputStream must not be null")),
                mapper, onCancel);
    }

    @Override
    public <T> ResponseEntity<SseEmitter> streamOf(
            Callable<? extends Stream<T>> opener,
            Function<? super T, SseEventBuilder> mapper
    ) {
        return streamOf(opener, mapper, () -> {
        });
    }

    @Override
    public <T> ResponseEntity<SseEmitter> streamOf(
            Callable<? extends Stream<T>> opener,
            Function<? super T, SseEventBuilder> mapper,
            Runnable onCancel
    ) {
        Objects.requireNonNull(opener, "opener must not be null");
        return stream(() -> Sources.of(Objects.requireNonNull(opener.call(), "Stream must not be null")),
                mapper, onCancel);
    }

    @Override
    public boolean pause(String streamId) {
        Objects.requireNonNull(streamId, "streamId must not be null");
        var session = sessions.get(streamId);
        return session != null && session.pause();
    }

    @Override
    public boolean resume(String streamId) {
        Objects.requireNonNull(streamId, "streamId must not be null");
        var session = sessions.get(streamId);
        return session != null && session.resume();
    }

    @Override
    public boolean stop(String streamId) {
        Objects.requireNonNull(streamId, "streamId must not be null");
        var session = sessions.get(streamId);
        return session != null && session.stop();
    }

    @Override
    public Optional<SseState> state(String streamId) {
        Objects.requireNonNull(streamId, "streamId must not be null");
        var session = sessions.get(streamId);
        return session != null ? Optional.of(session.state()) : Optional.empty();
    }

    @Override
    public int activeStreams() {
        return engine.activeStreams();
    }

    /**
     * The client chooses per request: ?mode=strict or ?mode=buffered. Without it, sse.default-mode applies.
     */
    private SseEngine.Delivery delivery(HttpServletRequest request) {
        String mode = request.getParameter("mode");
        if (mode == null) return defaultMode;
        if (mode.equalsIgnoreCase("buffered")) return SseEngine.Delivery.BUFFERED;
        if (mode.equalsIgnoreCase("strict")) return SseEngine.Delivery.STRICT;
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "mode must be buffered or strict");
    }

    /**
     * Every stream gets lifecycle logs; @StreamLog adds a name and optional per-item lines.
     */
    private static StreamLogger logger(String streamId, HttpServletRequest request, SseEngine.Delivery delivery) {
        StreamLog config = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE)
                instanceof HandlerMethod handler ? handler.getMethodAnnotation(StreamLog.class) : null;
        String name = config != null ? config.value() : request.getMethod() + " " + request.getRequestURI();
        return new StreamLogger(streamId, name, delivery, config != null && config.items());
    }

    private static void safeComplete(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (IllegalStateException ignored) {
            // Already completed by the servlet container.
        }
    }

    // Default phase stops before the web server, so open streams don't stall graceful shutdown.
    @Override
    public void start() {
        engine.open();
        running = true;
    }

    @Override
    public void stop() {
        engine.shutdown();
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private record EmitterOutput(SseEmitter emitter) implements SseEngine.Output<SseEventBuilder> {
        public void data(SseEventBuilder event) throws IOException {
            emitter.send(event);
        }

        public void heartbeat() throws IOException {
            emitter.send(SseEmitter.event().comment("hb"));
        }

        public void done() throws IOException {
            emitter.send(SseEmitter.event().name("done").data(""));
        }

        public void failed() throws IOException {
            // no exception details to the client
            emitter.send(SseEmitter.event().name("stream-error").data("stream failed"));
        }

        public void close() {
            safeComplete(emitter);
        }
    }
}
