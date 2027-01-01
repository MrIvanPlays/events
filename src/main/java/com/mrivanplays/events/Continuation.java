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

/**
 * Represents a continuation of an event fire. {@link #resume()} shall always be called in order to
 * call the next listener in queue. If not called, the event fire hangs, unless the
 * {@link EventBus} was created with a continuation timeout.
 */
public sealed interface Continuation permits SequentialContinuationImpl, ParallelContinuationImpl {

    /** Resumes the continuation */
    void resume();

    /** Resumes the continuation after the executed task failed */
    void resumeWithException(Throwable e);

    /**
     * Returns whether the continuation is a parallel one.
     *
     * @return true if parallel, false otherwise
     */
    boolean isParallel();
}
