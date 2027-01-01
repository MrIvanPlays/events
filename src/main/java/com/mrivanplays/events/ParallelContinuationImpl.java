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

import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.jetbrains.annotations.ApiStatus;

/**
 * Continuation handed to a single listener during a parallel event fire. Only the first resume
 * counts; further resumes are ignored (and logged).
 */
@ApiStatus.Internal
final class ParallelContinuationImpl implements Continuation {

    /** The listener has not resumed yet. */
    private static final int PENDING = 0;

    /** The listener resumed, or failed. */
    private static final int RESUMED = 1;

    /** The listener did not resume in time and is treated as finished. */
    private static final int TIMED_OUT = 2;

    private final RegisteredEventListener<?> listener;
    private final Event event;
    private final ExceptionLogger logger;
    private final long timeoutNanos;
    private final Runnable onDone;
    private final AtomicInteger state = new AtomicInteger(PENDING);
    private volatile Future<?> timeout;

    ParallelContinuationImpl(
            RegisteredEventListener<?> listener,
            Event event,
            ExceptionLogger logger,
            long timeoutNanos,
            Runnable onDone) {
        this.listener = listener;
        this.event = event;
        this.logger = logger;
        this.timeoutNanos = timeoutNanos;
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
        int previous = state.compareAndExchange(PENDING, RESUMED);
        if (previous != PENDING) {
            log(previous == TIMED_OUT ? listener.resumedLate(failure) : listener.resumedTwice(failure));
            return;
        }
        cancelTimeout();
        if (failure != null) {
            log(listener.failure(failure));
        }
        onDone.run();
    }

    private void log(Throwable e) {
        RegisteredEventListener.log(logger, e, event, listener);
    }

    /** Called after the listener's handle returned. Does nothing if the listener already resumed. */
    void startTimeout() {
        if (timeoutNanos == 0 || state.get() != PENDING) {
            return;
        }
        timeout = ForkJoinPool.commonPool().schedule(this::timeOut, timeoutNanos, TimeUnit.NANOSECONDS);
        if (state.get() != PENDING) {
            cancelTimeout(); // resumed before the timeout was stored
        }
    }

    private void cancelTimeout() {
        Future<?> timeout = this.timeout;
        if (timeout != null) {
            timeout.cancel(false);
        }
    }

    private void timeOut() {
        if (state.compareAndSet(PENDING, TIMED_OUT)) {
            log(listener.timedOut(event, timeoutNanos));
            onDone.run();
        }
    }

    /**
     * Called when the listener threw an exception out of its handle, or could not be scheduled.
     * Counts as a resume with that exception, unless the listener has already resumed, in which case
     * the exception is only logged.
     */
    void threw(Throwable e) {
        boolean first = state.compareAndSet(PENDING, RESUMED);
        log(listener.failure(e));
        if (first) {
            onDone.run();
        }
    }
}
