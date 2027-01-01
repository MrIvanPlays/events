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

package com.mrivanplays.events.reflection;

import com.mrivanplays.events.Continuation;
import com.mrivanplays.events.Event;
import com.mrivanplays.events.EventListener;
import com.mrivanplays.events.ListenerIdentifier;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Objects;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

@ApiStatus.Internal
@SuppressWarnings("rawtypes") // its fine
public class SubscribedEventListener implements EventListener {

    private static final MethodType EVENT_ONLY = MethodType.methodType(void.class, Event.class);
    private static final MethodType WITH_CONTINUATION =
            MethodType.methodType(void.class, Event.class, Continuation.class);

    private final SubscriptionEventListener listener;
    private final boolean withContinuation;
    private final short priority;
    private final MethodHandle handle;

    /**
     * Creates a new listener, wrapping the specified method.
     *
     * @param listener the instance to call the method on
     * @param priority listener priority
     * @param m the method, which must be accessible (see {@link Method#trySetAccessible()})
     * @param withContinuation whether the method takes a {@link Continuation} as 2nd parameter
     * @throws IllegalArgumentException if the method cannot be accessed or bound to the listener
     */
    @ApiStatus.Internal
    public SubscribedEventListener(
            @NotNull SubscriptionEventListener listener, short priority, @NotNull Method m, boolean withContinuation) {
        this.listener = Objects.requireNonNull(listener, "listener");
        Objects.requireNonNull(m, "method");
        this.priority = priority;
        this.withContinuation = withContinuation;
        try {
            this.handle = MethodHandles.lookup()
                    .unreflect(m)
                    .bindTo(listener)
                    .asType(withContinuation ? WITH_CONTINUATION : EVENT_ONLY);
        } catch (IllegalAccessException e) {
            throw new IllegalArgumentException("Cannot access method " + m, e);
        }
    }

    @Override
    public short priority() {
        return priority;
    }

    @Override
    public @NotNull ListenerIdentifier identifier() {
        return listener;
    }

    @Override
    public void onEventFired(@NotNull Event event, @NotNull Continuation continuation) {
        if (withContinuation) {
            // The method is responsible for resuming. If it throws, the exception is propagated to the
            // event bus, which knows whether the continuation has already been resumed.
            try {
                handle.invokeExact(event, continuation);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
            return;
        }
        try {
            handle.invokeExact(event);
        } catch (Throwable e) {
            continuation.resumeWithException(e);
            return;
        }
        continuation.resume();
    }
}
