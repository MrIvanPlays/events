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

import java.util.concurrent.atomic.AtomicBoolean;
import org.jetbrains.annotations.ApiStatus;

/**
 * Continuation handed to a single listener during a parallel event fire. Only the first resume
 * counts; further resumes are ignored (and logged).
 */
@ApiStatus.Internal
final class ParallelContinuationImpl implements Continuation {

    private final RegisteredEventListener<?> listener;
    private final ExceptionLogger logger;
    private final Runnable onDone;
    private final AtomicBoolean resumed = new AtomicBoolean();

    ParallelContinuationImpl(RegisteredEventListener<?> listener, ExceptionLogger logger, Runnable onDone) {
        this.listener = listener;
        this.logger = logger;
        this.onDone = onDone;
    }

    @Override
    public void resume() {
        this.complete(null);
    }

    @Override
    public void resumeWithException(Throwable e) {
        this.complete(e == null ? new NullPointerException("resumeWithException called with a null exception") : e);
    }

    @Override
    public boolean isParallel() {
        return true;
    }

    private void complete(Throwable failure) {
        if (!resumed.compareAndSet(false, true)) {
            RegisteredEventListener.log(logger, listener.resumedTwice(failure));
            return;
        }
        if (failure != null) {
            RegisteredEventListener.log(logger, listener.failure(failure));
        }
        onDone.run();
    }

    /**
     * Called when the listener threw an exception out of its handle, or could not be scheduled.
     * Counts as a resume with that exception, unless the listener has already resumed, in which case
     * the exception is only logged.
     */
    void threw(Throwable e) {
        boolean first = resumed.compareAndSet(false, true);
        RegisteredEventListener.log(logger, listener.failure(e));
        if (first) {
            onDone.run();
        }
    }
}
