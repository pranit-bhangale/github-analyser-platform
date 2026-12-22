package org.github.engine.sse.internal.source;

import io.spring.streamsource.AbstractSource;
import io.spring.streamsource.Source;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Adapters. For anything else, extend {@link AbstractSource}: return null at end, release in handleClose.
 */
public final class Sources {

    private Sources() {
    }

    /**
     * Line-based upstreams (HTTP response body, LLM API, process output).
     * Reads UTF-8 lines directly via {@link BufferedReader#readLine()} so {@link IOException}
     * propagates cleanly without {@code UncheckedIOException} wrapping.
     */
    public static Source<String> lines(InputStream in) {
        Objects.requireNonNull(in, "InputStream must not be null");
        var reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        return new AbstractSource<>() {

            @Override
            protected String receiveItem() throws IOException {
                return reader.readLine();
            }

            @Override
            protected void handleClose(Throwable failure) throws IOException {
                reader.close();
            }
        };
    }

    /**
     * Lists, JDBC/JPA streams, Files.lines, ... Closes the Stream when done.
     * Elements must be non-null (null is rejected rather than silently truncating the stream).
     */
    public static <T> Source<T> of(Stream<T> stream) {
        Objects.requireNonNull(stream, "Stream must not be null");
        Iterator<T> it = stream.iterator();
        return new AbstractSource<>() {

            @Override
            protected T receiveItem() {
                if (!it.hasNext()) {
                    return null;
                }
                return Objects.requireNonNull(it.next(), "Stream element must not be null");
            }

            @Override
            protected void handleClose(Throwable failure) {
                stream.close();
            }
        };
    }
}
