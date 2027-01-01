/*
 * Copyright (c) 2027 Ivan Pekov and Contributors
 *
 * This file is part of events.
 *
 * Licensed under the MIT License.
 * See the LICENSE file in the project root for details.
 *
 * SPDX-License-Identifier: MIT
 */

package com.mrivanplays.events;

import java.time.Duration;
import java.util.concurrent.TimeoutException;
import org.jetbrains.annotations.ApiStatus;

/**
 * A listener registered to an event bus.
 *
 * @param listener the listener
 * @param priority priority of the listener at the time it was registered
 * @param <T> event type
 */
@ApiStatus.Internal
public record RegisteredEventListener<T extends Event>(EventListener<T> listener, short priority) {

    /**
     * Wraps a failure of this listener into an exception describing which listener failed.
     *
     * @param cause failure cause
     * @return wrapped exception
     */
    RuntimeException failure(Throwable cause) {
        return new RuntimeException(
                "Exception during continuation of listener for identifier '" + listener.identifier() + "'", cause);
    }

    /**
     * Creates the exception logged when a continuation of this listener is resumed more than once.
     *
     * @param cause the failure passed to the extra resume, may be null
     * @return exception to log
     */
    IllegalStateException resumedTwice(Throwable cause) {
        return new IllegalStateException(
                "Continuation of listener for identifier '" + listener.identifier() + "' was resumed more than once",
                cause);
    }

    /**
     * Creates the exception logged when this listener does not resume its continuation in time.
     *
     * @param event the fired event
     * @param timeoutNanos the exceeded timeout
     * @return exception to log
     */
    TimeoutException timedOut(Event event, long timeoutNanos) {
        return new TimeoutException("Listener for identifier '" + listener.identifier()
                + "' did not resume its continuation of event "
                + event.getClass().getName() + " within " + Duration.ofNanos(timeoutNanos)
                + ", continuing without it");
    }

    /**
     * Creates the exception logged when this listener resumes its continuation after it timed out.
     *
     * @param cause the failure passed to the late resume, may be null
     * @return exception to log
     */
    IllegalStateException resumedLate(Throwable cause) {
        return new IllegalStateException(
                "Continuation of listener for identifier '" + listener.identifier()
                        + "' was resumed after it timed out",
                cause);
    }

    /**
     * Logs the passed exception, making sure a failing logger can never break an event fire.
     *
     * @param logger logger to log to
     * @param e exception to log
     * @param event the fired event
     * @param listener the failed listener, may be null
     */
    static void log(ExceptionLogger logger, Throwable e, Event event, RegisteredEventListener<?> listener) {
        try {
            logger.log(e, event, listener == null ? null : listener.listener());
        } catch (Throwable loggerFailure) {
            loggerFailure.addSuppressed(e);
            loggerFailure.printStackTrace();
        }
    }
}
