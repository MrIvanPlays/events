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

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import org.jetbrains.annotations.ApiStatus;

/**
 * Drives a sequential event fire. Listeners which resume before returning are called in a loop
 * (not recursively), so the stack depth does not grow with the amount of listeners. When a
 * listener returns without resuming, the loop stops and its resume continues it on the bus's executor.
 */
@ApiStatus.Internal
@SuppressWarnings({"rawtypes", "unchecked"}) // it's fine
final class SequentialEventFire<T extends Event> implements Runnable {

    private final CompletableFuture<T> future;
    private final T event;
    private final Executor executor;
    private final ExceptionLogger logger;
    private final long timeoutNanos;
    private final List<RegisteredEventListener> listeners;

    // Only ever accessed by one thread at a time. Hand-offs between threads happen through the
    // atomic state of SequentialContinuationImpl and the executor, which establish happens-before.
    private int next;

    SequentialEventFire(
            CompletableFuture<T> future,
            T event,
            Executor executor,
            ExceptionLogger logger,
            long timeoutNanos,
            List<RegisteredEventListener> listeners) {
        this.future = future;
        this.event = event;
        this.executor = executor;
        this.logger = logger;
        this.timeoutNanos = timeoutNanos;
        this.listeners = listeners;
    }

    T event() {
        return event;
    }

    ExceptionLogger logger() {
        return logger;
    }

    /** Timeout of suspended continuations, 0 if there is none. */
    long timeoutNanos() {
        return timeoutNanos;
    }

    /**
     * Continues the loop after a suspended listener resumed or timed out. The resuming thread may belong to anyone
     * (e.g. a database driver), so the remaining listeners are handed back to the executor.
     */
    void continueAfterSuspend() {
        if (next == listeners.size()) {
            future.complete(event); // nothing left to call
            return;
        }
        try {
            executor.execute(this);
        } catch (Throwable e) {
            future.completeExceptionally(e);
        }
    }

    @Override
    public void run() {
        while (next < listeners.size()) {
            RegisteredEventListener listener = listeners.get(next++);
            SequentialContinuationImpl continuation = new SequentialContinuationImpl(this, listener);
            try {
                listener.listener().onEventFired(event, continuation);
            } catch (Throwable e) {
                continuation.threw(e);
            }
            if (continuation.trySuspend()) {
                continuation.startTimeout();
                return; // listener went asynchronous, its resume will continue this loop
            }
        }
        future.complete(event);
    }
}
