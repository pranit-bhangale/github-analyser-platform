
package org.github.engine.shared.json;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JsonSupport {

    public static final ObjectMapper MAPPER = JsonMapper.shared();

    public static String write(final Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (final JacksonException ex) {
            throw new JsonSupportException("JSON serialization failed.", ex);
        }
    }

    public static String writePretty(final Object value) {
        try {
            return MAPPER.writerWithDefaultPrettyPrinter()
                    .writeValueAsString(value);
        } catch (final JacksonException ex) {
            throw new JsonSupportException("Pretty JSON serialization failed.", ex);
        }
    }

    public static byte[] writeBytes(final Object value) {
        try {
            return MAPPER.writeValueAsBytes(value);
        } catch (final JacksonException ex) {
            throw new JsonSupportException("JSON byte serialization failed.", ex);
        }
    }

    public static <T> T read(final String json, final Class<T> type) {
        requireJson(json);
        Objects.requireNonNull(type, "Target type must not be null.");
        try {
            return MAPPER.readValue(json, type);
        } catch (final JacksonException ex) {
            throw new JsonSupportException("JSON deserialization failed.", ex);
        }
    }

    private static void requireJson(final String json) {
        if (isEmpty(json)) {
            throw new IllegalArgumentException("JSON must not be empty.");
        }
    }

    public static boolean isEmpty(final String json) {
        return json == null || json.isBlank() || "null".equals(json.trim());
    }

    public static <T> T read(final String json, final TypeReference<T> type) {
        requireJson(json);
        Objects.requireNonNull(type, "Type reference must not be null.");
        try {
            return MAPPER.readValue(json, type);
        } catch (final JacksonException ex) {
            throw new JsonSupportException("Generic JSON deserialization failed.", ex);
        }
    }

    public static <T> T readBytes(final byte[] json, final Class<T> type) {
        requireBytes(json);
        Objects.requireNonNull(type, "Target type must not be null.");
        try {
            return MAPPER.readValue(json, type);
        } catch (final JacksonException ex) {
            throw new JsonSupportException("JSON byte deserialization failed.", ex);
        }
    }

    private static void requireBytes(final byte[] json) {
        if (json == null || json.length == 0) {
            throw new IllegalArgumentException("JSON bytes must not be empty.");
        }
    }

    public static <T> T readBytes(final byte[] json, final TypeReference<T> type) {
        requireBytes(json);
        Objects.requireNonNull(type, "Type reference must not be null.");
        try {
            return MAPPER.readValue(json, type);
        } catch (final JacksonException ex) {
            throw new JsonSupportException("Generic JSON byte deserialization failed.", ex);
        }
    }

    public static <T> T convert(final Object value, final Class<T> type) {
        Objects.requireNonNull(value, "Source value must not be null.");
        Objects.requireNonNull(type, "Target type must not be null.");
        try {
            return MAPPER.convertValue(value, type);
        } catch (final IllegalArgumentException ex) {
            throw new JsonSupportException("JSON object conversion failed.", ex);
        }
    }

    public static <T> T convert(final Object value, final TypeReference<T> type) {
        Objects.requireNonNull(value, "Source value must not be null.");
        Objects.requireNonNull(type, "Type reference must not be null.");
        try {
            return MAPPER.convertValue(value, type);
        } catch (final IllegalArgumentException ex) {
            throw new JsonSupportException("Generic JSON conversion failed.", ex);
        }
    }

    public static boolean isValid(final String json) {
        if (isEmpty(json)) return false;
        try {
            MAPPER.readTree(json);
            return true;
        } catch (final JacksonException ex) {
            return false;
        }
    }

    public static final class JsonSupportException extends RuntimeException {
        public JsonSupportException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }
}
