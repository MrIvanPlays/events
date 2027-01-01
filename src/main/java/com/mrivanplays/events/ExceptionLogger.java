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

import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Shall represent a simple logger wrapper for the needs of logging exceptions in event calls, when
 * {@link Continuation#resumeWithException(Throwable)} is called.
 */
public interface ExceptionLogger {

    /**
     * Create from a java {@link Logger}
     *
     * @param java parent logger
     * @return new instance of exception logger
     */
    @NotNull
    static ExceptionLogger from(@NotNull Logger java) {
        Objects.requireNonNull(java, "logger");
        return new ExceptionLogger() {
            @Override
            public void log(@NotNull Throwable e) {
                Objects.requireNonNull(e, "exception");
                java.log(Level.SEVERE, "Exception occurred during event handling", e);
            }

            @Override
            public void log(@NotNull Throwable e, @NotNull Event event, @Nullable EventListener<?> listener) {
                Objects.requireNonNull(e, "exception");
                java.log(
                        Level.SEVERE,
                        e,
                        () -> "Exception occurred during handling of event "
                                + event.getClass().getName());
            }
        };
    }

    /**
     * Creates a logger that logs to {@code System.out}
     *
     * <p><b>WARNING:</b> {@code System.out} shall not be a proper logging mechanism in your application,
     * please use a proper logger implementation.
     *
     * @return new instance of exception logging
     */
    @NotNull
    static ExceptionLogger printStackTrace() {
        return e -> {
            Objects.requireNonNull(e, "exception");
            e.printStackTrace(System.out);
        };
    }

    /**
     * Logs an exception.
     *
     * @param e exception to log
     */
    void log(@NotNull Throwable e);

    /**
     * Logs an exception which occurred while an event was fired. This is the method called by the
     * event bus. Override it to make use of the event and the listener; by default it calls {@link
     * #log(Throwable)}.
     *
     * @param e exception to log
     * @param event the event which was being fired
     * @param listener the listener which failed, or null if the event fire itself failed, e.g. because
     *     the bus's executor rejected it
     */
    default void log(@NotNull Throwable e, @NotNull Event event, @Nullable EventListener<?> listener) {
        this.log(e);
    }
}
