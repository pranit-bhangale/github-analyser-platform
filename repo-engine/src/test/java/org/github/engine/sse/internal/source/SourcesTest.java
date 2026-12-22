package org.github.engine.sse.internal.source;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SourcesTest {

    @Test
    void linesReadsUtf8AndClosesInputStream() throws Exception {
        var closed = new AtomicBoolean();
        var data = "line1\nline2\r\nline3".getBytes(StandardCharsets.UTF_8);
        var in = new ByteArrayInputStream(data) {
            @Override
            public void close() throws IOException {
                closed.set(true);
                super.close();
            }
        };

        List<String> items = new ArrayList<>();
        try (var source = Sources.lines(in)) {
            while (source.receiveNext()) {
                items.add(source.next());
            }
        }

        assertThat(items).containsExactly("line1", "line2", "line3");
        assertThat(closed.get()).isTrue();
    }

    @Test
    void linesPropagatesIoExceptionWithoutWrapping() {
        var failing = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("boom");
            }
        };

        try (var source = Sources.lines(failing)) {
            assertThatThrownBy(source::receiveNext)
                    .isInstanceOf(IOException.class)
                    .hasMessage("boom");
        }
    }

    @Test
    void ofStreamsElementsAndClosesStream() throws Exception {
        var closed = new AtomicBoolean();
        Stream<String> stream = Stream.of("one", "two").onClose(() -> closed.set(true));

        List<String> items = new ArrayList<>();
        try (var source = Sources.of(stream)) {
            while (source.receiveNext()) {
                items.add(source.next());
            }
        }

        assertThat(items).containsExactly("one", "two");
        assertThat(closed.get()).isTrue();
    }

    @Test
    void ofRejectsNullElementInsteadOfSilentlyTruncating() {
        Stream<String> stream = Arrays.asList("one", null, "three").stream();

        try (var source = Sources.of(stream)) {
            assertThatThrownBy(() -> {
                while (source.receiveNext()) {
                    source.next();
                }
            }).isInstanceOf(NullPointerException.class)
                    .hasMessageContaining("null");
        }
    }
}
