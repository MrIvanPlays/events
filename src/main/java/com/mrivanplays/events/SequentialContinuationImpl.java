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
 * Continuation handed to a single listener during a sequential event fire. Each listener receives
 * its own instance, so resuming twice can be detected and is ignored (and logged).
 */
@ApiStatus.Internal
final class SequentialContinuationImpl implements Continuation {

    /** The listener is executing and has not resumed yet. */
    private static final int RUNNING = 0;

    /** The listener resumed before returning; the fire loop continues on its own. */
    private static final int RESUMED_WHILE_RUNNING = 1;

    /** The listener returned without resuming; its resume continues the fire loop. */
    private static final int SUSPENDED = 2;

    /** The listener resumed after it returned. */
    private static final int RESUMED_AFTER_SUSPEND = 3;

    /** The listener did not resume in time; the fire loop continued without it. */
    private static final int TIMED_OUT = 4;

    private final SequentialEventFire<?> fire;
    private final RegisteredEventListener<?> listener;
    private final AtomicInteger state = new AtomicInteger(RUNNING);
    private volatile Future<?> timeout;

    SequentialContinuationImpl(SequentialEventFire<?> fire, RegisteredEventListener<?> listener) {
        this.fire = fire;
        this.listener = listener;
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
        return false;
    }

    private void complete(Throwable failure) {
        while (true) {
            int current = state.get();
            if (current == RUNNING) {
                if (state.compareAndSet(RUNNING, RESUMED_WHILE_RUNNING)) {
                    logFailure(failure);
                    return; // the fire loop is still on the stack and will continue
                }
            } else if (current == SUSPENDED) {
                if (state.compareAndSet(SUSPENDED, RESUMED_AFTER_SUSPEND)) {
                    cancelTimeout();
                    logFailure(failure);
                    fire.continueAfterSuspend();
                    return;
                }
            } else {
                log(current == TIMED_OUT ? listener.resumedLate(failure) : listener.resumedTwice(failure));
                return;
            }
        }
    }

    private void logFailure(Throwable failure) {
        if (failure != null) {
            log(listener.failure(failure));
        }
    }

    private void log(Throwable e) {
        RegisteredEventListener.log(fire.logger(), e, fire.event(), listener);
    }

    /** Called by the fire loop after the continuation was suspended. */
    void startTimeout() {
        if (fire.timeoutNanos() == 0) {
            return;
        }
        timeout = ForkJoinPool.commonPool().schedule(this::timeOut, fire.timeoutNanos(), TimeUnit.NANOSECONDS);
        if (state.get() != SUSPENDED) {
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
        if (state.compareAndSet(SUSPENDED, TIMED_OUT)) {
            log(listener.timedOut(fire.event(), fire.timeoutNanos()));
            fire.continueAfterSuspend();
        }
    }

    /**
     * Called by the fire loop when the listener threw an exception out of its handle. Counts as a
     * resume with that exception, unless the listener has already resumed, in which case the
     * exception is only logged.
     */
    void threw(Throwable e) {
        state.compareAndSet(RUNNING, RESUMED_WHILE_RUNNING);
        log(listener.failure(e));
    }

    /**
     * Called by the fire loop after the listener's handle returned.
     *
     * @return true if the listener has not resumed yet, meaning the fire loop must stop and the
     *     listener's later resume will continue it; false if the fire loop shall continue
     */
    boolean trySuspend() {
        return state.compareAndSet(RUNNING, SUSPENDED);
    }
}
