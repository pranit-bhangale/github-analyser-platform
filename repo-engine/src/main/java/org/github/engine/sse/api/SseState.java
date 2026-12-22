package org.github.engine.sse.api;

/**
 * Lifecycle state of an SSE streaming session.
 */
public enum SseState {
    /** Session created, {@code start()} has not been called yet. */
    READY,
    /** Session is actively reading from the source and writing SSE frames. */
    RUNNING,
    /** Session is paused; reading and writing are suspended while heartbeats continue. */
    PAUSED,
    /** Terminal stop has been requested and worker threads are shutting down. */
    STOPPED,
    /** Both worker threads have exited and all resources/permits have been released. */
    CLOSED
}
