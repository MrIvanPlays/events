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

import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public record RegisteredEventListener<T extends Event>(EventListener<T> listener, long registrationSequence) {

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
     * Logs the passed exception, making sure a failing logger can never break an event fire.
     *
     * @param logger logger to log to
     * @param e exception to log
     */
    static void log(ExceptionLogger logger, Throwable e) {
        try {
            logger.log(e);
        } catch (Throwable loggerFailure) {
            loggerFailure.addSuppressed(e);
            loggerFailure.printStackTrace();
        }
    }
}
