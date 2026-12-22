package org.github.engine.sse.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Put on a controller method to log its SSE streams with a custom name and optional per-item entries.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface StreamLog {

    /**
     * Name shown in the stream logs.
     */
    String value();

    /**
     * Whether to log every produced and consumed event sequence number.
     */
    boolean items() default false;
}
