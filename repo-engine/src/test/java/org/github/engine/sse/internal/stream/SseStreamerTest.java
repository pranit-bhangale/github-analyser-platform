package org.github.engine.sse.internal.stream;

import org.github.engine.sse.api.SseState;
import org.github.engine.sse.api.SseStreamer;
import org.github.engine.sse.internal.config.SseProperties;
import org.github.engine.sse.internal.engine.SseEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SseStreamerTest {

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void setsExpectedHeadersForStrictModeWithCapacityOne() {
        SseStreamer service = new SseStreamerService(new SseProperties(
                10, 256, 5_000, Duration.ofMinutes(1), SseEngine.Delivery.BUFFERED
        ));
        bindRequest("/api/v1/stream", "strict");

        var response = service.streamOf(
                () -> Stream.of("hello"),
                item -> SseEmitter.event().data(item)
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.TEXT_EVENT_STREAM);
        assertThat(response.getHeaders().getFirst("X-Stream-Id")).isNotBlank();
        assertThat(response.getHeaders().getFirst("X-Sse-Mode")).isEqualTo("STRICT");
        assertThat(response.getHeaders().getFirst("X-Sse-Queue-Capacity")).isEqualTo("1");
        assertThat(response.getHeaders().getFirst("X-Accel-Buffering")).isEqualTo("no");
        assertThat(response.getHeaders().getCacheControl()).contains("no-cache");
        assertThat(response.getBody()).isNotNull();
    }

    @Test
    void streamLinesUsesBufferedModeWithCapacity256ByDefault() {
        SseStreamer service = new SseStreamerService(new SseProperties(
                10, 256, 5_000, Duration.ofMinutes(1), SseEngine.Delivery.BUFFERED
        ));
        bindRequest("/api/v1/lines", null);

        var response = service.streamLines(
                () -> new ByteArrayInputStream("a\nb".getBytes(StandardCharsets.UTF_8)),
                line -> SseEmitter.event().data(line)
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getFirst("X-Stream-Id")).isNotBlank();
        assertThat(response.getHeaders().getFirst("X-Sse-Mode")).isEqualTo("BUFFERED");
        assertThat(response.getHeaders().getFirst("X-Sse-Queue-Capacity")).isEqualTo("256");
    }

    @Test
    void supportsPauseResumeStopAndCleansUpRegistry() throws Exception {
        SseStreamer service = new SseStreamerService(new SseProperties(
                10, 256, 50, Duration.ofMinutes(1), SseEngine.Delivery.BUFFERED
        ));
        bindRequest("/api/v1/stream", "buffered");

        var gate = new CountDownLatch(1);
        var response = service.streamOf(
                () -> Stream.generate(() -> {
                    try {
                        gate.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return "tick";
                }),
                item -> SseEmitter.event().data(item)
        );

        String streamId = response.getHeaders().getFirst("X-Stream-Id");
        assertThat(streamId).isNotBlank();
        assertThat(service.state(streamId)).contains(SseState.RUNNING);

        assertThat(service.pause(streamId)).isTrue();
        assertThat(service.state(streamId)).contains(SseState.PAUSED);

        assertThat(service.resume(streamId)).isTrue();
        assertThat(service.state(streamId)).contains(SseState.RUNNING);

        assertThat(service.stop(streamId)).isTrue();
        gate.countDown();

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (service.state(streamId).isPresent() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }

        assertThat(service.state(streamId)).isEmpty();
        assertThat(service.activeStreams()).isZero();
        assertThat(service.pause("missing-id")).isFalse();
        assertThat(service.resume("missing-id")).isFalse();
        assertThat(service.stop("missing-id")).isFalse();
        assertThat(service.state("missing-id")).isEmpty();
    }

    @Test
    void rejectsInvalidModeWithBadRequest() {
        SseStreamer service = new SseStreamerService(new SseProperties(
                10, 256, 5_000, Duration.ofMinutes(1), SseEngine.Delivery.BUFFERED
        ));
        bindRequest("/api/v1/stream", "invalid");

        assertThatThrownBy(() -> service.streamOf(
                Stream::empty,
                item -> SseEmitter.event().data(item)
        )).isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsWhenAtMaxCapacityWithServiceUnavailable() {
        var streamer = new SseStreamerService(new SseProperties(
                1, 1, 5_000, Duration.ofMinutes(1), SseEngine.Delivery.STRICT
        ));
        streamer.stop(); // reject new sessions immediately

        bindRequest("/api/v1/stream", null);
        assertThatThrownBy(() -> streamer.streamOf(
                Stream::empty,
                item -> SseEmitter.event().data(item)
        )).isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    private void bindRequest(String uri, String mode) {
        var req = new MockHttpServletRequest("GET", uri);
        if (mode != null) {
            req.setParameter("mode", mode);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
    }
}
